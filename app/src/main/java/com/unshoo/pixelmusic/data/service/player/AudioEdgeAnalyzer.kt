package com.unshoo.pixelmusic.data.service.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Lightweight PCM edge scanner for [TransitionMode.AUTO].
 *
 * Scans only local or already-cached files (`file://` / `content://`) — never opens a second
 * network connection for HTTP streams — and decodes at most the first ~8s (head) or last ~10s
 * (tail) into 50ms RMS windows with strict timeouts and bounded LRU caching.
 */
@Singleton
class AudioEdgeAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private data class EdgeKey(val uri: String, val isTail: Boolean, val stamp: Long)
    private data class TailResult(val trailingSilenceMs: Long, val abruptEnd: Boolean)

    private val headCache = LruCache<EdgeKey, Long>(CACHE_MAX_ENTRIES)
    private val tailCache = LruCache<EdgeKey, TailResult>(CACHE_MAX_ENTRIES)

    suspend fun analyzePair(
        outgoingUri: Uri?,
        outgoingDurationMs: Long,
        incomingUri: Uri?,
    ): TailHeadAnalysis? = withContext(Dispatchers.IO) {
        val tail = outgoingUri?.takeIf(::isLocalUri)?.let { uri ->
            withTimeoutOrNull(SCAN_TIMEOUT_MS) { scanTail(uri, outgoingDurationMs) }
        }
        val headSilenceMs = incomingUri?.takeIf(::isLocalUri)?.let { uri ->
            withTimeoutOrNull(SCAN_TIMEOUT_MS) { scanHeadSilence(uri) }
        }
        if (tail == null && headSilenceMs == null) {
            null
        } else {
            TailHeadAnalysis(
                outgoingTrailingSilenceMs = tail?.trailingSilenceMs ?: 0L,
                outgoingAbruptEnd = tail?.abruptEnd ?: false,
                incomingLeadingSilenceMs = headSilenceMs ?: 0L,
            )
        }
    }

    private suspend fun scanHeadSilence(uri: Uri): Long? {
        val key = EdgeKey(uri.toString(), isTail = false, stamp = fileStamp(uri))
        headCache.get(key)?.let { return it }
        val windows = runCatching {
            decodeEdgeRmsWindows(uri, startUs = 0L, maxDurationUs = HEAD_SCAN_MS * 1_000L, stopOnSound = true)
        }.onFailure {
            Timber.tag("TransitionDebug").d(it, "Head silence scan skipped for %s", uri.lastPathSegment)
        }.getOrNull() ?: return null
        val silenceMs = AutoCrossfadePlanner.computeLeadingSilenceMs(windows)
        headCache.put(key, silenceMs)
        return silenceMs
    }

    private suspend fun scanTail(uri: Uri, durationMs: Long): TailResult? {
        if (durationMs <= 0L) return null
        val key = EdgeKey(uri.toString(), isTail = true, stamp = fileStamp(uri))
        tailCache.get(key)?.let { return it }
        val startMs = (durationMs - TAIL_SCAN_MS).coerceAtLeast(0L)
        val windows = runCatching {
            decodeEdgeRmsWindows(
                uri = uri,
                startUs = startMs * 1_000L,
                maxDurationUs = (TAIL_SCAN_MS + 1_000L) * 1_000L,
                stopOnSound = false,
            )
        }.onFailure {
            Timber.tag("TransitionDebug").d(it, "Tail silence scan skipped for %s", uri.lastPathSegment)
        }.getOrNull() ?: return null
        if (windows.isEmpty()) return null
        val result = TailResult(
            trailingSilenceMs = AutoCrossfadePlanner.computeTrailingSilenceMs(windows),
            abruptEnd = AutoCrossfadePlanner.isAbruptEnding(windows),
        )
        tailCache.put(key, result)
        return result
    }

    private suspend fun decodeEdgeRmsWindows(
        uri: Uri,
        startUs: Long,
        maxDurationUs: Long,
        stopOnSound: Boolean,
    ): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (uri.scheme == "file" && uri.path != null) {
                extractor.setDataSource(uri.path!!)
            } else {
                extractor.setDataSource(context, uri, null)
            }
            val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return FloatArray(0)

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return FloatArray(0)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var pcm16SamplesPerWindow = (sampleRate * AutoCrossfadePlanner.RMS_WINDOW_MS / 1_000L).toInt().coerceAtLeast(64)
            var sumSq = 0.0
            var framesInWindow = 0
            val windows = ArrayList<Float>(256)
            var consecutiveActive = 0
            var firstDecodedUs = -1L

            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        if (inBuffer == null) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, 0)
                        } else {
                            val size = extractor.readSampleData(inBuffer, 0)
                            val sampleTimeUs = extractor.sampleTime
                            if (size < 0 || (firstDecodedUs >= 0L && sampleTimeUs - firstDecodedUs > maxDurationUs)) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, sampleTimeUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        pcm16SamplesPerWindow = (sampleRate * AutoCrossfadePlanner.RMS_WINDOW_MS / 1_000L).toInt().coerceAtLeast(64)
                    }
                    outIndex >= 0 -> {
                        if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (firstDecodedUs < 0L) firstDecodedUs = info.presentationTimeUs
                            if (info.presentationTimeUs >= startUs) {
                                val outBuffer = codec.getOutputBuffer(outIndex)
                                if (outBuffer != null) {
                                    outBuffer.position(info.offset)
                                    outBuffer.limit(info.offset + info.size)
                                    val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
                                    val ordered = outBuffer.order(ByteOrder.LITTLE_ENDIAN)
                                    val floatBuf = if (isFloat) ordered.asFloatBuffer() else null
                                    val shortBuf = if (isFloat) null else ordered.asShortBuffer()
                                    val totalSamples = floatBuf?.remaining() ?: shortBuf!!.remaining()
                                    val frameCount = totalSamples / channelCount
                                    var frame = 0
                                    while (frame < frameCount) {
                                        var mono = 0.0
                                        val base = frame * channelCount
                                        for (ch in 0 until channelCount) {
                                            mono += if (floatBuf != null) {
                                                floatBuf.get(base + ch).toDouble()
                                            } else {
                                                shortBuf!!.get(base + ch) / 32768.0
                                            }
                                        }
                                        mono /= channelCount
                                        sumSq += mono * mono
                                        framesInWindow++
                                        if (framesInWindow >= pcm16SamplesPerWindow) {
                                            val rms = sqrt(sumSq / framesInWindow).toFloat()
                                            windows.add(rms)
                                            sumSq = 0.0
                                            framesInWindow = 0
                                            if (stopOnSound) {
                                                if (rms >= AutoCrossfadePlanner.SILENCE_RMS_THRESHOLD) {
                                                    consecutiveActive++
                                                    if (consecutiveActive >= 2) {
                                                        outputDone = true
                                                        break
                                                    }
                                                } else {
                                                    consecutiveActive = 0
                                                }
                                            }
                                        }
                                        frame++
                                    }
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (!stopOnSound && framesInWindow >= pcm16SamplesPerWindow / 2) {
                windows.add(sqrt(sumSq / framesInWindow).toFloat())
            }
            return windows.toFloatArray()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun isLocalUri(uri: Uri): Boolean =
        uri.scheme == "file" || uri.scheme == "content"

    private fun fileStamp(uri: Uri): Long =
        if (uri.scheme == "file" && uri.path != null) {
            runCatching { File(uri.path!!).let { it.lastModified() xor it.length() } }.getOrDefault(0L)
        } else {
            0L
        }

    private companion object {
        const val CACHE_MAX_ENTRIES = 64
        const val HEAD_SCAN_MS = 8_000L
        const val TAIL_SCAN_MS = 10_000L
        const val SCAN_TIMEOUT_MS = 2_000L
        const val DEQUEUE_TIMEOUT_US = 10_000L
    }
}
