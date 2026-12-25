package com.unshoo.pixelmusic.data.remote.youtube

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.naman14.androidlame.AndroidLame
import com.naman14.androidlame.LameBuilder
import com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality
import timber.log.Timber
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Transcodes downloaded audio files (M4A/AAC, Ogg/Opus, WebM/Opus, FLAC, WAV, etc.)
 * into CBR MP3 files using Android's MediaCodec decoder and native libmp3lame.
 */
internal object Mp3Transcoder {

    private val lameLock = Any()

    private val validMpegSampleRates = intArrayOf(
        8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000
    )

    internal fun bitrateFor(quality: DownloadAudioQuality): Int = when (quality) {
        DownloadAudioQuality.MAX, DownloadAudioQuality.HIGH -> 320
        DownloadAudioQuality.MEDIUM -> 160
        DownloadAudioQuality.LOW -> 128
    }

    internal fun resolveOutSampleRate(inSampleRate: Int): Int {
        if (inSampleRate in validMpegSampleRates) return inSampleRate
        if (inSampleRate <= 0) return 44100
        return if (inSampleRate % 16000 == 0 || inSampleRate % 48000 == 0) 48000 else 44100
    }

    /**
     * Decodes [source] to PCM via [MediaCodec] and encodes to MP3 at [output].
     *
     * Calls to native `libmp3lame` are serialized via [lameLock] because `TAndroidLame`
     * keeps global native encoder state.
     *
     * @return true when [output] contains a non-empty MP3 stream; false on error or cancellation.
     */
    fun transcodeToMp3(
        source: File,
        output: File,
        bitrateKbps: Int = 320,
        isCancelled: () -> Boolean = { false },
    ): Boolean = synchronized(lameLock) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var codecStarted = false
        var lame: AndroidLame? = null
        var outStream: BufferedOutputStream? = null
        var mp3Buf = ByteArray(16 * 1024)
        var leftBuf = ShortArray(0)
        var rightBuf = ShortArray(0)
        val bufferInfo = MediaCodec.BufferInfo()

        var sampleRate = 44100
        var channels = 2
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        fun readFormat(format: MediaFormat) {
            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            }
            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            }
            pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
        }

        fun ensureLameInitialized(): AndroidLame {
            lame?.let { return it }
            val outChannels = if (channels == 1) 1 else 2
            val outRate = resolveOutSampleRate(sampleRate)
            val safeBitrate = bitrateKbps.coerceIn(64, 320)
            val mode = if (outChannels == 1) LameBuilder.Mode.MONO else LameBuilder.Mode.JSTEREO
            return LameBuilder()
                .setInSampleRate(sampleRate)
                .setOutSampleRate(outRate)
                .setOutChannels(outChannels)
                .setOutBitrate(safeBitrate)
                .setQuality(2)
                .setMode(mode)
                .build()
                .also { lame = it }
        }

        fun ensureScratchBuffers(frames: Int) {
            if (leftBuf.size < frames) leftBuf = ShortArray(frames)
            if (rightBuf.size < frames) rightBuf = ShortArray(frames)
            val neededMp3 = (1.25 * frames + 7200).toInt()
            if (mp3Buf.size < neededMp3) mp3Buf = ByteArray(neededMp3)
        }

        try {
            if (isCancelled() || !source.exists() || source.length() <= 0L) return@synchronized false

            extractor.setDataSource(source.absolutePath)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    trackFormat = format
                    break
                }
            }
            if (trackIndex < 0 || trackFormat == null) {
                Timber.w("Mp3Transcoder: no audio track in %s", source.name)
                return@synchronized false
            }

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return@synchronized false
            readFormat(trackFormat)
            extractor.selectTrack(trackIndex)

            if (output.exists()) output.delete()
            outStream = BufferedOutputStream(FileOutputStream(output), 64 * 1024)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()
            codecStarted = true

            var sawInputEos = false
            var sawOutputEos = false
            val timeoutUs = 10_000L

            while (!sawOutputEos) {
                if (isCancelled()) {
                    runCatching { output.delete() }
                    return@synchronized false
                }

                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            inputBuffer.clear()
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(
                                    inputIndex, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        readFormat(codec.outputFormat)
                    }
                    outputIndex >= 0 -> {
                        val decoded = codec.getOutputBuffer(outputIndex)
                        if (decoded != null && bufferInfo.size > 0) {
                            decoded.position(bufferInfo.offset)
                            decoded.limit(bufferInfo.offset + bufferInfo.size)
                            decoded.order(ByteOrder.LITTLE_ENDIAN)

                            val ch = channels.coerceAtLeast(1)
                            val frames = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                bufferInfo.size / (4 * ch)
                            } else {
                                bufferInfo.size / (2 * ch)
                            }

                            if (frames > 0) {
                                val encoder = ensureLameInitialized()
                                ensureScratchBuffers(frames)

                                if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                    val floatBuf = decoded.asFloatBuffer()
                                    for (i in 0 until frames) {
                                        val base = i * ch
                                        val l = (floatBuf.get(base).coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                                        val r = if (ch == 1) l else (floatBuf.get(base + 1).coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                                        leftBuf[i] = l
                                        rightBuf[i] = r
                                    }
                                } else {
                                    val shortBuf = decoded.asShortBuffer()
                                    if (ch == 1) {
                                        for (i in 0 until frames) {
                                            val sample = shortBuf.get(i)
                                            leftBuf[i] = sample
                                            rightBuf[i] = sample
                                        }
                                    } else {
                                        for (i in 0 until frames) {
                                            val base = i * ch
                                            leftBuf[i] = shortBuf.get(base)
                                            rightBuf[i] = shortBuf.get(base + 1)
                                        }
                                    }
                                }

                                val encodedBytes = encoder.encode(leftBuf, rightBuf, frames, mp3Buf)
                                if (encodedBytes < 0) {
                                    Timber.w("Mp3Transcoder: LAME encode error %d for %s", encodedBytes, source.name)
                                    runCatching { output.delete() }
                                    return@synchronized false
                                }
                                if (encodedBytes > 0) {
                                    outStream.write(mp3Buf, 0, encodedBytes)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            val encoder = lame
            if (encoder != null) {
                val flushed = encoder.flush(mp3Buf)
                if (flushed > 0) {
                    outStream.write(mp3Buf, 0, flushed)
                }
            }
            outStream.flush()
            outStream.close()
            outStream = null

            val ok = output.exists() && output.length() > 0L
            if (!ok) runCatching { output.delete() }
            ok
        } catch (e: Exception) {
            Timber.w(e, "Mp3Transcoder: failed to transcode %s to MP3", source.name)
            runCatching { output.delete() }
            false
        } finally {
            runCatching { lame?.close() }
            runCatching { outStream?.close() }
            runCatching { if (codecStarted) codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
