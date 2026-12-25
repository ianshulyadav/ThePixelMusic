package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.lossless.cache.LosslessFileCache
import com.unshoo.pixelmusic.data.storage.AutoSongCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository

object DownloadHelper {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DownloadHelperEntryPoint {
        fun userPreferencesRepository(): UserPreferencesRepository
    }

    private val client = YoutubeHelper.client.newBuilder()
        .addInterceptor(com.unshoo.pixelmusic.data.addons.MonochromeSessions.shared.interceptor(forDownload = true))
        .callTimeout(0, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val artworkClient = YoutubeHelper.client.newBuilder()
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun downloadImage(context: Context, imageUrl: String, id: String): File? =
        withContext(Dispatchers.IO) {
            var pending: File? = null
            try {
                val dir = PixelMusicHelper.getDownloadDirectory(context, Constants.Downloads.THUMBNAILS_FOLDER)
                val image = File(dir, "$id.jpg")
                if (image.length() > 0) return@withContext image
                if (imageUrl.isBlank()) return@withContext null
                val request = Request.Builder().url(imageUrl).build()
                val temp = File.createTempFile("cover-", ".tmp", dir)
                pending = temp
                artworkClient.newCall(request).useForDownload { response ->
                    if (!response.isSuccessful || response.body.contentType()?.type == "text") {
                        throw IOException("Invalid cover response (HTTP ${response.code})")
                    }
                    temp.outputStream().use { response.body.byteStream().copyTo(it) }
                }
                ensureActive()
                if (temp.length() > 0 && temp.renameTo(image)) image else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PixelMusicHelper.printd("Cover unavailable for $id: ${e.message}")
                null
            } finally {
                pending?.delete()
            }
        }

    /** 128 KB copy buffer: ~16x fewer read/write syscalls than the 8 KB default. */
    private const val IO_BUFFER = 128 * 1024

    private val downloadLocks = List(64) { Mutex() }

    /**
     * CPU/disk-heavy post-processing (container remux, tag writing) runs one file at a time on a
     * background-priority thread, so a playlist download never has several of them hammering
     * the CPU in parallel (the main cause of the phone heating up while downloading).
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val postProcessDispatcher = Dispatchers.IO.limitedParallelism(1)

    suspend fun <T> withLowPriorityPostProcessing(block: () -> T): T = withContext(postProcessDispatcher) {
        val tid = android.os.Process.myTid()
        val previous = runCatching { android.os.Process.getThreadPriority(tid) }
            .getOrDefault(android.os.Process.THREAD_PRIORITY_DEFAULT)
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
        try {
            block()
        } finally {
            runCatching { android.os.Process.setThreadPriority(previous) }
        }
    }

    /**
     * @param connections parallel HTTP range requests for one file. Kept low (4) by default;
     *   playlist downloads pass 2 because several songs already download side by side.
     * @param onFileReady called with the finished local file BEFORE it is copied to the user's
     *   download folder, so tags/artwork are written once on fast app storage instead of
     *   rewriting the file again through the Storage Access Framework afterwards.
     */
    internal suspend fun downloadAudio(
        context: Context,
        song: Song,
        connections: Int = 4,
        folder: DownloadFolderIndex,
        cacheOnly: Boolean = false,
        meter: DownloadMeter? = null,
        onFileReady: (suspend (File) -> Unit)? = null,
    ): String? {
        val lockIndex = (song.youtubeId.hashCode() and Int.MAX_VALUE) % downloadLocks.size
        return downloadLocks[lockIndex].withLock {
            downloadAudioToStorage(context, song, connections, folder, cacheOnly, meter, onFileReady)
        }
    }

    private suspend fun downloadAudioToStorage(
        context: Context,
        song: Song,
        connections: Int,
        folder: DownloadFolderIndex,
        cacheOnly: Boolean,
        meter: DownloadMeter?,
        onFileReady: (suspend (File) -> Unit)?,
    ): String? = withContext(Dispatchers.IO) {

        val userPreferencesRepository = try {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                DownloadHelperEntryPoint::class.java
            ).userPreferencesRepository()
        } catch (_: Exception) {
            null
        }
        val downloadQuality = userPreferencesRepository?.downloadAudioQualityFlow?.first()
            ?: DownloadAudioQuality.HIGH
        val allowLossless = (downloadQuality == DownloadAudioQuality.MAX)
        val mp3Only = if (cacheOnly) {
            false
        } else {
            userPreferencesRepository?.downloadMp3OnlyFlow?.first() ?: false
        }
        val mp3BitrateKbps = Mp3Transcoder.bitrateFor(downloadQuality)

        val customPath = if (cacheOnly) "" else DatastoreRepository(context).customDownloadPath.first()
        val safeTitle = song.title.replace(Regex("[\\\\/:*?\"\\<>|]"), "_")
        val safeArtist = song.artist.replace(Regex("[\\\\/:*?\"\\<>|]"), "_")

        if (customPath.isNotBlank()) {
            try {
                val treeUri = Uri.parse(customPath)
                val documentDir = DocumentFile.fromTreeUri(context, treeUri)
                val baseName = "$safeTitle - $safeArtist"
                val extensions = if (mp3Only) {
                    listOf("mp3")
                } else {
                    buildList {
                        if (allowLossless) add("flac")
                        addAll(listOf("m4a", "opus", "ogg", "webm", "mp3"))
                    }
                }
                for (ext in extensions) {
                    val existing = documentDir?.let { folder.find(context, it, "$baseName.$ext") }
                    if (existing != null && existing.isCompleteFile()) {
                        return@withContext existing.uri.toString()
                    }
                }
            } catch (e: Exception) {
                PixelMusicHelper.printe("Error checking custom download path exists: ${e.message}")
            }
        }

        val audioDir = if (cacheOnly) AutoSongCache.directory(context).apply { mkdirs() }
            else PixelMusicHelper.getDownloadDirectory(context, Constants.Downloads.AUDIO_FILES_FOLDER)
        val cacheFile = if (cacheOnly) {
            val target = AutoSongCache.file(audioDir, song.youtubeId) ?: return@withContext null
            if (target.length() > 0L) return@withContext target.absolutePath
            target
        } else null
        val flacFile = File(audioDir, "${song.youtubeId}.flac")
        val m4aFile = File(audioDir, "${song.youtubeId}.m4a")
        val webmFile = File(audioDir, "${song.youtubeId}.webm")
        val opusFile = File(audioDir, "${song.youtubeId}.opus")
        val mp3File = File(audioDir, "${song.youtubeId}.mp3")

        if (mp3Only) {
            if (mp3File.exists() && mp3File.length() > 0) {
                return@withContext mp3File.absolutePath
            }
        } else {
            if (allowLossless && flacFile.exists() && flacFile.length() > 0) {
                return@withContext flacFile.absolutePath
            }
            if (m4aFile.exists() && m4aFile.length() > 0) {
                return@withContext m4aFile.absolutePath
            }
            if (opusFile.exists() && opusFile.length() > 0) {
                return@withContext opusFile.absolutePath
            }
            for (extension in listOf("mp3", "ogg")) {
                val existing = File(audioDir, "${song.youtubeId}.$extension")
                if (existing.length() > 0) return@withContext existing.absolutePath
            }
            if (webmFile.exists() && webmFile.length() > 0) {
                // Older builds saved AAC data under ".webm"; rename it to its real container so the
                // library, MediaStore and tag writers recognise it.
                val sniffed = sniffAudioContainer(webmFile)
                if (sniffed != null && sniffed.first != "webm") {
                    val fixed = File(audioDir, "${song.youtubeId}.${sniffed.first}")
                    if (webmFile.renameTo(fixed)) return@withContext fixed.absolutePath
                }
                // Real WebM/Opus from an older build: rewrap to Ogg so it is visible as music.
                if (AudioContainerRemuxer.remuxWebmToOgg(webmFile, opusFile)) {
                    runCatching { webmFile.delete() }
                    return@withContext opusFile.absolutePath
                }
                return@withContext webmFile.absolutePath
            }
        }

        val tempFile = File(audioDir, "${song.youtubeId}.tmp")

        val remuxTemp = File(audioDir, "${song.youtubeId}.remux.tmp")
        val mp3Temp = File(audioDir, "${song.youtubeId}.mp3.tmp")
        val currentJob = coroutineContext[Job]
        fun cleanupTempFile() {
            tempFile.delete()
        }
        suspend fun convertTempToMp3IfNeeded(sourceExt: String): String {
            if (cacheOnly || !mp3Only || sourceExt == "mp3") return sourceExt
            ensureActive()
            val converted = withLowPriorityPostProcessing {
                Mp3Transcoder.transcodeToMp3(
                    source = tempFile,
                    output = mp3Temp,
                    bitrateKbps = mp3BitrateKbps,
                    isCancelled = { currentJob?.isActive == false }
                )
            }
            ensureActive()
            if (!converted || !mp3Temp.exists() || mp3Temp.length() <= 0L) {
                runCatching { mp3Temp.delete() }
                throw IOException("MP3 conversion failed for ${song.youtubeId} ($sourceExt)")
            }
            cleanupTempFile()
            if (!mp3Temp.renameTo(tempFile)) {
                mp3Temp.copyTo(tempFile, overwrite = true)
                runCatching { mp3Temp.delete() }
            }
            return "mp3"
        }

        val isSaavnEnabled = userPreferencesRepository?.enableSaavnStreamingFlow?.first() ?: true
        val maxRetries = 3
        var bypassLossless = !allowLossless
        var bypassSaavn = (downloadQuality == DownloadAudioQuality.LOW) || !isSaavnEnabled

        for (attempt in 1..maxRetries) {
            try {
                ensureActive()
                meter?.awaitRunning()
                meter?.reset()
                val url = YoutubeHelper.getSongPlayerUrlWithQuality(
                    context = context,
                    song = song,
                    maxBitrateKbps = 0,
                    forDownload = true,
                    bypassLossless = bypassLossless,
                    bypassSaavn = bypassSaavn,
                    requestedDownloadQuality = downloadQuality,
                )
                if (url.isBlank()) {
                    throw IOException("Empty stream URL for song ${song.youtubeId}")
                }

                val isLossless = url.contains(".flac", ignoreCase = true) ||
                    url.contains("flac", ignoreCase = true) ||
                    com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.isLosslessUri(url)

                if (!allowLossless && isLossless) {
                    PixelMusicHelper.printd("Stream URL for ${song.youtubeId} resolved to lossless but download quality is $downloadQuality. Bypassing lossless and retrying...")
                    bypassLossless = true
                    throw IOException("Bypassing unwanted lossless stream for quality $downloadQuality")
                }

                // Resolution can already have fallen through to a lower provider. On transfer
                // failure, skip providers that have already returned no match for this attempt.
                val isSaavn = url.contains("saavncdn.com") || url.contains("jiosaavn.com")
                if (!isLossless) {
                    bypassLossless = true
                    if (!isSaavn) bypassSaavn = true
                }
                val addonHeaders = com.unshoo.pixelmusic.data.addons.AddonStreamRegistry.headersFor(url)
                val isSegmentedManifest = com.unshoo.pixelmusic.data.addons.ManifestSegmentAssembler.isSegmentedStream(url) ||
                    com.unshoo.pixelmusic.data.addons.AddonStreamRegistry.metaFor(url)?.transport?.let {
                        it == com.unshoo.pixelmusic.data.addons.AddonTransport.HLS ||
                            it == com.unshoo.pixelmusic.data.addons.AddonTransport.DASH
                    } == true

                if (isSegmentedManifest) {
                    val assembled = com.unshoo.pixelmusic.data.addons.ManifestSegmentAssembler.assembleToFile(
                        httpClient = client,
                        streamUri = url,
                        outputFile = tempFile,
                        extraHeaders = addonHeaders,
                        connections = connections,
                        meter = meter,
                    )
                    val segExt = if (cacheFile != null) {
                        assembled.extension
                    } else {
                        convertTempToMp3IfNeeded(assembled.extension)
                    }
                    val segDynamicName = "$safeTitle - $safeArtist.$segExt"
                    val segOutputFile = File(audioDir, "${song.youtubeId}.$segExt")

                    if (!tempFile.exists() || tempFile.length() <= 0) {
                        throw IOException("Assembled manifest file is zero bytes")
                    }
                    if (cacheFile != null) {
                        if (!tempFile.renameTo(cacheFile)) throw IOException("Could not commit cached audio")
                        return@withContext cacheFile.absolutePath
                    }
                    if (onFileReady != null) {
                        runCatching { onFileReady(tempFile) }
                            .onFailure { if (it is CancellationException) throw it }
                    }
                    if (customPath.isNotBlank()) {
                        val documentDir = DocumentFile.fromTreeUri(context, Uri.parse(customPath))
                        val outputUri = documentDir?.let { writeToDocumentTree(context, folder, it, segDynamicName, tempFile) }
                        if (outputUri != null) {
                            cleanupTempFile()
                            return@withContext outputUri.toString()
                        }
                    }
                    if (!tempFile.renameTo(segOutputFile)) {
                        tempFile.copyTo(segOutputFile, overwrite = true)
                        cleanupTempFile()
                    }
                    return@withContext segOutputFile.absolutePath
                }

                val resolvedLosslessMeta = com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.resultFor(song.youtubeId)
                val isM4a = isSaavn || url.contains(".mp4") || url.contains(".m4a") ||
                    resolvedLosslessMeta?.mimeType?.contains("mp4", true) == true
                val ext = when {
                    isLossless && !isM4a -> "flac"
                    isM4a -> "m4a"
                    else -> "webm"
                }
                val outputFile = File(audioDir, "${song.youtubeId}.$ext")

                val userAgent = addonHeaders["User-Agent"] ?: if (isSaavn) {
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                } else {
                    Constants.YoutubeApi.USER_AGENT
                }

                val request = Request.Builder()
                    .tag(com.unshoo.pixelmusic.data.addons.DownloadSessionHint::class.java,
                        com.unshoo.pixelmusic.data.addons.DownloadSessionHint())
                    .url(url)
                    .header("User-Agent", userAgent)
                    .apply {
                        addonHeaders.forEach { (k, v) -> header(k, v) }
                        if (isSaavn) {
                            header("Accept-Language", "en-IN,en;q=0.9")
                            header("Cookie", "explicit_content=1")
                        }
                    }
                    .header("Accept", "*/*")
                    .header("Accept-Encoding", "identity")
                    .build()
                // A complete playback capture can be reused only after resolving this download's
                // quality and provider, and only for the exact same URL and recording.
                val cached = if (allowLossless && isLossless) {
                    LosslessFileCache.openMatchingCapture(context, song.youtubeId, url)
                } else null
                if (cached != null) {
                    cached.use { input ->
                        tempFile.outputStream().buffered(IO_BUFFER).use { output ->
                            val buffer = ByteArray(IO_BUFFER)
                            while (true) {
                                ensureActive()
                                meter?.awaitRunning()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                meter?.bytes?.addAndGet(read.toLong())
                            }
                        }
                    }
                    ensureActive()
                } else {
                    AudioDownloadTransfer.download(client, request, tempFile, connections, meter)
                }

                meter?.awaitRunning()
                if (!tempFile.exists() || tempFile.length() <= 0) {
                    throw IOException("Downloaded file is zero bytes")
                }
                if (cacheFile != null) {
                    if (!tempFile.renameTo(cacheFile)) throw IOException("Could not commit cached audio")
                    return@withContext cacheFile.absolutePath
                }

                // BUGFIX: the container was guessed from the URL, but googlevideo URLs never contain
                // ".mp4"/".m4a" (the format is only in the `mime=` query), so every YouTube AAC
                // download was saved as ".webm" with mime audio/webm. Android then indexed it as a
                // *video*, the library/Files app did not list it as music, and TagLib could not
                // write tags. Name the file after its real container bytes instead.
                var finalExt = sniffAudioContainer(tempFile)?.first ?: ext

                // WebM is indexed by Android as video, so it never appears in the music library or
                // folder scans. Rewrap the Opus stream into Ogg (no re-encode, no quality loss) unless
                // MP3-only conversion will transcode it directly.
                if (finalExt == "webm" && !mp3Only) {
                    val oggTemp = remuxTemp
                    if (withLowPriorityPostProcessing { AudioContainerRemuxer.remuxWebmToOgg(tempFile, oggTemp) }) {
                        cleanupTempFile()
                        if (!oggTemp.renameTo(tempFile)) {
                            oggTemp.copyTo(tempFile, overwrite = true)
                            runCatching { oggTemp.delete() }
                        }
                        finalExt = "opus"
                    }
                }
                remuxTemp.delete()
                finalExt = convertTempToMp3IfNeeded(finalExt)
                mp3Temp.delete()
                val finalFileName = "$safeTitle - $safeArtist.$finalExt"
                val finalOutputFile = File(audioDir, "${song.youtubeId}.$finalExt")

                // Tag the file while it is still on app storage (one cheap local rewrite).
                if (onFileReady != null) {
                    runCatching { onFileReady(tempFile) }
                        .onFailure { if (it is CancellationException) throw it }
                }

                // Copy to custom path if set
                if (customPath.isNotBlank()) {
                    val documentDir = DocumentFile.fromTreeUri(context, Uri.parse(customPath))
                    val outputUri = documentDir?.let { writeToDocumentTree(context, folder, it, finalFileName, tempFile) }
                    if (outputUri != null) {
                        cleanupTempFile()
                        return@withContext outputUri.toString()
                    }
                }

                // Finished downloading audio file successfully
                if (!tempFile.renameTo(finalOutputFile)) {
                    tempFile.copyTo(finalOutputFile, overwrite = true)
                    cleanupTempFile()
                }
                if (finalOutputFile != outputFile) {
                    // A stale mis-named copy from an older build would shadow the correct file.
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                }

                return@withContext finalOutputFile.absolutePath

            } catch (e: CancellationException) {
                remuxTemp.delete()
                mp3Temp.delete()
                cleanupTempFile()
                throw e
            } catch (e: Exception) {
                remuxTemp.delete()
                mp3Temp.delete()
                cleanupTempFile()
                PixelMusicHelper.printe("Download attempt $attempt/$maxRetries failed for ${song.title}: ${e.message}")
                ensureActive()
                if (!bypassLossless) {
                    bypassLossless = true
                    PixelMusicHelper.printd("Lossless stream failed for ${song.title}, falling back to JioSaavn/Standard stream")
                } else if (!bypassSaavn) {
                    bypassSaavn = true
                    PixelMusicHelper.printd("High-quality stream failed for ${song.title}, falling back to YouTube audio stream")
                } else if (attempt < maxRetries) {
                    // Only back off when retrying the same provider. A different source can start now.
                    YoutubeHelper.invalidateDownloadCandidate(song.youtubeId)
                    kotlinx.coroutines.delay(attempt * 600L)
                }
            }
        }

        PixelMusicHelper.printe("All $maxRetries download attempts failed for ${song.title}")
        return@withContext null
    }

    /**
     * Copies [source] into the user's download folder as exactly [fileName], atomically.
     *
     * BUGFIX ("Song.webm (1)" files): this used to `createFile(mime, fileName)` straight into
     * the folder on every attempt. When a copy died midway (network drop, worker stopped) the
     * half-written document stayed behind, and the retry's createFile got an auto-renamed
     * duplicate. For MIME types Android has no extension for (audio/webm) the counter lands
     * AFTER the extension ("…webm (1)"), so no player could open it. Partial files were also
     * mistaken for finished downloads by the "already exists" check.
     *
     * Now the data is written to "<name>.partial" first, and only a complete copy is renamed to
     * the final name (replacing any stale file of that name). On failure the partial is removed.
     */
    private suspend fun writeToDocumentTree(
        context: Context,
        folder: DownloadFolderIndex,
        documentDir: DocumentFile,
        fileName: String,
        source: File,
    ): Uri? {
        val partialName = "$fileName.partial"
        folder.find(context, documentDir, partialName)?.takeIf { it.isFile }?.delete()
        val partial = documentDir.createFile("application/octet-stream", partialName) ?: return null
        try {
            val out = context.contentResolver.openOutputStream(partial.uri, "wt")
                ?: throw IOException("Cannot open ${partial.uri}")
            out.use { stream ->
                source.inputStream().use { input ->
                    val bytes = ByteArray(IO_BUFFER)
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val count = input.read(bytes)
                        if (count < 0) break
                        stream.write(bytes, 0, count)
                    }
                }
            }
            if (partial.length() != source.length()) {
                throw IOException("Incomplete copy (${partial.length()}/${source.length()} bytes)")
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            folder.find(context, documentDir, fileName)?.let { stale ->
                if (stale.isFile && stale.uri != partial.uri) {
                    if (stale.length() > 0) {
                        partial.delete()
                        return stale.uri
                    }
                    stale.delete()
                }
            }
            if (!partial.renameTo(fileName)) throw IOException("Rename to $fileName failed")
            folder.record(documentDir.uri, fileName, partial.uri)
            return partial.uri
        } catch (e: Exception) {
            runCatching { partial.delete() }
            if (e is CancellationException) throw e
            PixelMusicHelper.printe("Failed to write $fileName to download folder: ${e.message}")
            return null
        }
    }

    /** One two-column query per worker and folder. DocumentFile.findFile otherwise lists
     * all children and queries a separate display name for every file on every lookup. */
    internal class DownloadFolderIndex {
        private var directory: Uri? = null
        private var files: MutableMap<String, Uri>? = null

        @Synchronized
        fun find(context: Context, dir: DocumentFile, name: String): DocumentFile? {
            if (directory != dir.uri) {
                directory = dir.uri
                files = try {
                    val tree = dir.uri
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                        tree, DocumentsContract.getDocumentId(tree)
                    )
                    val columns = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    )
                    context.contentResolver.query(children, columns, null, null, null)?.use { rows ->
                        val result = HashMap<String, Uri>()
                        while (rows.moveToNext()) {
                            val id = rows.getString(0) ?: continue
                            val title = rows.getString(1) ?: continue
                            result[title] = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        }
                        result
                    }
                } catch (_: Exception) {
                    null
                }
            }
            val index = files ?: return dir.findFile(name)
            return index[name]?.let { DocumentFile.fromSingleUri(context, it) }
        }

        @Synchronized
        fun record(dir: Uri, name: String, file: Uri) {
            if (dir == directory) files?.put(name, file)
        }
    }

    /** A finished file in the download folder (not a leftover partial / empty document). */
    private fun DocumentFile.isCompleteFile(): Boolean = exists() && isFile && length() > 0

    /**
     * Detects the audio container from its magic bytes: (extension, mime) or null if unknown.
     * MP4/M4A: "ftyp" at offset 4; Matroska/WebM: 1A 45 DF A3; FLAC: "fLaC"; Ogg: "OggS"; MP3: ID3/frame sync.
     */
    internal fun sniffAudioContainer(file: File): Pair<String, String>? = runCatching {
        val head = ByteArray(12)
        val read = file.inputStream().use { it.read(head) }
        if (read < 4) return@runCatching null
        fun ascii(from: Int, len: Int) = String(head, from, len, Charsets.US_ASCII)
        when {
            read >= 8 && ascii(4, 4) == "ftyp" -> "m4a" to "audio/mp4"
            head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() ->
                "webm" to "audio/webm"
            ascii(0, 4) == "fLaC" -> "flac" to "audio/flac"
            ascii(0, 4) == "OggS" -> "ogg" to "audio/ogg"
            ascii(0, 3) == "ID3" || (head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0) -> "mp3" to "audio/mpeg"
            else -> null
        }
    }.getOrNull()

    suspend fun copyToPublicDownload(context: Context, sourceFilePath: String, songTitle: String, artistName: String): File? {
        try {
            val sourceFile = File(sourceFilePath)
            if (!sourceFile.exists()) return null

            val isFlac = sourceFilePath.endsWith(".flac", ignoreCase = true)
            val isM4a = sourceFilePath.endsWith(".m4a", ignoreCase = true) || sourceFilePath.endsWith(".mp4", ignoreCase = true)
            val isOgg = sourceFilePath.endsWith(".opus", ignoreCase = true) || sourceFilePath.endsWith(".ogg", ignoreCase = true)
            val isMp3 = sourceFilePath.endsWith(".mp3", ignoreCase = true)
            val ext = when {
                isFlac -> "flac"
                isM4a -> "m4a"
                isOgg -> sourceFilePath.substringAfterLast('.').lowercase()
                isMp3 -> "mp3"
                else -> "webm"
            }
            val mimeType = when {
                isFlac -> "audio/flac"
                isM4a -> "audio/mp4"
                isOgg -> "audio/ogg"
                isMp3 -> "audio/mpeg"
                else -> "audio/webm"
            }
            val safeTitle = songTitle.replace(Regex("[\\\\/:*?\"\\<>|]"), "_")
            val safeArtist = artistName.replace(Regex("[\\\\/:*?\"\\<>|]"), "_")
            val fileName = "$safeTitle - $safeArtist.$ext"

            val repo = DatastoreRepository(context)
            val customPath = repo.customDownloadPath.first()
            val publicDownloadDir = if (customPath.isNotBlank()) {
                File(customPath)
            } else {
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "PixelMusic")
            }
            if (!publicDownloadDir.exists()) {
                publicDownloadDir.mkdirs()
            }
            val destinationFile = File(publicDownloadDir, fileName)

            sourceFile.inputStream().use { input ->
                destinationFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(destinationFile.absolutePath),
                arrayOf(mimeType),
                null
            )

            return destinationFile
        } catch (e: Exception) {
            PixelMusicHelper.printe("Failed to copy to public downloads: ${e.message}", exception = e)
            return null
        }
    }
}
