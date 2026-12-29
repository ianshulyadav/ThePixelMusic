package com.unshoo.pixelmusic.utils

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.unshoo.pixelmusic.data.provider.SharedArtworkContentProvider
import com.unshoo.pixelmusic.data.model.Song
import java.io.File

object MediaItemBuilder {
    private const val EXTRA_UNSHUFFLED_INDEX = "com.unshoo.pixelmusic.UNSHUFFLED_INDEX"
    private const val EXTRA_MANUAL_QUEUE_ITEM = "com.unshoo.pixelmusic.MANUAL_QUEUE_ITEM"

    internal fun unshuffledIndex(item: MediaItem): Int? =
        item.mediaMetadata.extras?.getInt(EXTRA_UNSHUFFLED_INDEX, -1)?.takeIf { it >= 0 }

    internal fun withUnshuffledIndex(item: MediaItem, index: Int): MediaItem =
        withQueueMetadata(item) { putInt(EXTRA_UNSHUFFLED_INDEX, index) }

    internal fun isManuallyQueued(item: MediaItem): Boolean =
        item.mediaMetadata.extras?.getBoolean(EXTRA_MANUAL_QUEUE_ITEM) == true

    internal fun asManuallyQueued(item: MediaItem): MediaItem =
        withQueueMetadata(item) { putBoolean(EXTRA_MANUAL_QUEUE_ITEM, true) }

    private const val EXTRA_SPOTIFY_RECOMMENDATION = "com.unshoo.pixelmusic.SPOTIFY_RECOMMENDATION"

    internal fun isSpotifyRecommendation(item: MediaItem): Boolean =
        item.mediaMetadata.extras?.getBoolean(EXTRA_SPOTIFY_RECOMMENDATION) == true

    internal fun asSpotifyRecommendation(item: MediaItem): MediaItem =
        withQueueMetadata(item) { putBoolean(EXTRA_SPOTIFY_RECOMMENDATION, true) }

    internal fun spotifyRecommendation(song: Song): MediaItem = asSpotifyRecommendation(build(song))

    private fun withQueueMetadata(item: MediaItem, editExtras: Bundle.() -> Unit): MediaItem {
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle.EMPTY).apply(editExtras)
        return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }
    private var applicationPackageName: String? = null

    fun initialize(context: Context) {
        applicationPackageName = context.applicationContext.packageName
    }

    private const val EXTERNAL_MEDIA_ID_PREFIX = "external:"
    private const val EXTERNAL_EXTRA_PREFIX = "com.unshoo.pixelmusic.external."
    private val DIRECT_FILE_URI_MIME_TYPES = setOf(
        "audio/mp4",
        "audio/m4a",
        "audio/x-m4a",
        "audio/mp4a-latm",
        "audio/aac",
        "audio/x-aac",
        "audio/3gp",
        "audio/3gpp",
        "audio/3gpp2",
        "audio/amr",
        "audio/amr-wb",
        "audio/evrc",
        "audio/qcelp",
        "audio/x-ima-adpcm",
        "audio/x-ms-wma",
        "audio/x-aiff",
        "audio/ac3",
        "audio/vnd.dts",
    )
    private val DIRECT_FILE_URI_EXTENSIONS = setOf(
        "m4a",
        "m4b",
        "m4p",
        "mp4",
        "aac",
        "3ga",
        "3gp",
        "3gpp",
        "alac",
        "amr",
        "awb",
        "evrc",
        "qcp",
        "ima",
        "wma",
        "aif",
        "aiff",
        "ac3",
        "dts",
    )
    private val EXTRACTOR_FIRST_MIME_TYPES = setOf(
        "audio/mp4",
        "audio/m4a",
        "audio/x-m4a",
        "audio/mp4a-latm",
        "audio/alac",
        "audio/x-alac",
        "audio/x-aiff",
    )
    private val SUPPORTED_INTERNAL_ARTWORK_SCHEMES = setOf(
        LocalArtworkUri.SCHEME,
        // Telegram covers are resolved in-process by TelegramCoilFetcher; the session's
        // BitmapLoader (Coil) can load them for the notification and lock screen.
        "telegram_art",
        "content",
        "file",
        "android.resource",
        "http",
        "https",
    )
    private val SUPPORTED_EXTERNAL_ARTWORK_SCHEMES = setOf(
        "content",
        "file",
        "android.resource",
        "http",
        "https",
    )
    const val EXTERNAL_EXTRA_FLAG = EXTERNAL_EXTRA_PREFIX + "FLAG"
    const val EXTERNAL_EXTRA_ALBUM = EXTERNAL_EXTRA_PREFIX + "ALBUM"
    const val EXTERNAL_EXTRA_DURATION = EXTERNAL_EXTRA_PREFIX + "DURATION"
    const val EXTERNAL_EXTRA_CONTENT_URI = EXTERNAL_EXTRA_PREFIX + "CONTENT_URI"
    const val EXTERNAL_EXTRA_ALBUM_ART = EXTERNAL_EXTRA_PREFIX + "ALBUM_ART"
    const val EXTERNAL_EXTRA_GENRE = EXTERNAL_EXTRA_PREFIX + "GENRE"
    const val EXTERNAL_EXTRA_TRACK = EXTERNAL_EXTRA_PREFIX + "TRACK"
    const val EXTERNAL_EXTRA_YEAR = EXTERNAL_EXTRA_PREFIX + "YEAR"
    const val EXTERNAL_EXTRA_DATE_ADDED = EXTERNAL_EXTRA_PREFIX + "DATE_ADDED"
    const val EXTERNAL_EXTRA_MIME_TYPE = EXTERNAL_EXTRA_PREFIX + "MIME_TYPE"
    const val EXTERNAL_EXTRA_BITRATE = EXTERNAL_EXTRA_PREFIX + "BITRATE"
    const val EXTERNAL_EXTRA_SAMPLE_RATE = EXTERNAL_EXTRA_PREFIX + "SAMPLE_RATE"
    const val EXTERNAL_EXTRA_FILE_PATH = EXTERNAL_EXTRA_PREFIX + "FILE_PATH"
    const val EXTERNAL_EXTRA_YOUTUBE_ID = EXTERNAL_EXTRA_PREFIX + "YOUTUBE_ID"

    fun build(song: Song): MediaItem {
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(playbackUri(song))
            .setMimeType(playbackMimeType(song))
            .setMediaMetadata(buildMediaMetadataForSong(song))
            .build()
    }

    fun buildForExternalController(context: Context, song: Song): MediaItem {
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(playbackUri(song))
            .setMimeType(playbackMimeType(song))
            .setMediaMetadata(
                buildMediaMetadataForSong(
                    song = song,
                    exposedArtworkUri = externalControllerArtworkUri(context, song.albumArtUriString)
                        ?: externalControllerArtworkUri(context, resolveArtworkUri(null, song.id, song.youtubeId))
                )
            )
            .build()
    }

    fun playbackUri(song: Song): Uri = playbackUri(
        contentUriString = song.contentUriString,
        filePath = song.path,
        mimeType = song.mimeType
    )

    internal fun playbackMimeType(song: Song): String? = playbackMimeType(
        contentUriString = song.contentUriString,
        filePath = song.path,
        mimeType = song.mimeType
    )

    fun playbackUri(
        contentUriString: String,
        filePath: String? = null,
        mimeType: String? = null
    ): Uri {
        directLocalFileUri(contentUriString, filePath, mimeType)?.let { return it }
        val uri = runCatching { Uri.parse(contentUriString) }.getOrNull()
            ?: return Uri.fromFile(File(contentUriString))
        // Telegram downloaded files can be stored as absolute paths (without file://).
        // Normalize them so ExoPlayer always gets a canonical local-file URI.
        return if (uri.scheme.isNullOrBlank() && contentUriString.startsWith("/")) {
            Uri.fromFile(File(contentUriString))
        } else {
            uri
        }
    }

    internal fun playbackMimeType(
        contentUriString: String,
        filePath: String?,
        mimeType: String?
    ): String? {
        if (contentUriString.startsWith("monochrome://") || contentUriString.contains("monochrome.st/track/")) {
            return androidx.media3.common.MimeTypes.AUDIO_FLAC
        }

        val normalizedMimeType = mimeType?.trim()?.lowercase()
        if (normalizedMimeType.isNullOrBlank()) {
            return null
        }

        val isLikelyLocalMedia = LocalArtworkUri.isLikelyLocalMedia(contentUriString) ||
            filePath?.startsWith("/") == true
        if (!isLikelyLocalMedia) {
            if (contentUriString.startsWith("youtube://")) {
                val videoId = contentUriString.removePrefix("youtube://")
                val cachedMime = com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.streamMimeTypeLruCache.let { cache ->
                    cache.get("${videoId}_high")
                        ?: cache.get("${videoId}_low")
                        ?: cache.snapshot().keys.find { it.startsWith("${videoId}_") }?.let { cache.get(it) }
                }
                return cachedMime
            }
            return mimeType
        }

        val extension = filePath
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()

        return if (
            normalizedMimeType in EXTRACTOR_FIRST_MIME_TYPES ||
            extension in DIRECT_FILE_URI_EXTENSIONS
        ) {
            null
        } else {
            mimeType
        }
    }

    private fun directLocalFileUri(
        contentUriString: String,
        filePath: String?,
        mimeType: String?
    ): Uri? {
        val normalizedPath = filePath?.takeIf { it.startsWith("/") } ?: return null
        if (!shouldPreferDirectLocalFileUri(contentUriString, normalizedPath, mimeType)) {
            return null
        }

        val file = File(normalizedPath)
        if (!file.canRead()) {
            return null
        }
        return Uri.fromFile(file)
    }

    internal fun shouldPreferDirectLocalFileUri(
        contentUriString: String,
        filePath: String?,
        mimeType: String?
    ): Boolean {
        val normalizedPath = filePath?.takeIf { it.startsWith("/") } ?: return false
        if (!LocalArtworkUri.isLikelyLocalMedia(contentUriString)) {
            return false
        }

        if (!contentUriString.startsWith("content://")) {
            return false
        }

        return shouldPreferDirectFileUri(normalizedPath, mimeType)
    }

    private fun shouldPreferDirectFileUri(
        filePath: String,
        mimeType: String?
    ): Boolean {
        val normalizedMimeType = mimeType?.lowercase()
        if (normalizedMimeType != null && normalizedMimeType in DIRECT_FILE_URI_MIME_TYPES) {
            return true
        }

        val extension = filePath.substringAfterLast('.', "").lowercase()
        return extension in DIRECT_FILE_URI_EXTENSIONS
    }

    /**
     * Artwork URIs are surfaced to external controllers (Android Auto, widgets, etc.).
     * Keep only schemes that these surfaces can usually resolve, and normalize raw paths.
     */
    fun unwrapArtworkUri(rawArtworkUri: String?): String? =
        SharedArtworkContentProvider.unwrapRemoteUrl(rawArtworkUri)

    fun resolveArtworkUri(
        rawArt: String?,
        mediaId: String? = null,
        youtubeId: String? = null
    ): String? {
        val cleanArt = unwrapArtworkUri(rawArt)?.takeIf { it.isNotBlank() }
        if (cleanArt != null) return cleanArt
        val ytId = youtubeId?.takeIf { it.length == 11 }
            ?: mediaId?.takeIf { it.startsWith("youtube_") }?.removePrefix("youtube_")
            ?: mediaId?.takeIf { it.length == 11 && !it.startsWith("external:") && !it.startsWith("local:") }
        if (ytId != null && ytId.length == 11) return "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
        val localId = mediaId?.toLongOrNull()?.takeIf { it > 0L }
        if (localId != null) return LocalArtworkUri.buildSongUri(localId)
        return null
    }

    fun artworkUri(rawArtworkUri: String?): Uri? {
        val pkg = applicationPackageName
        if (pkg != null && rawArtworkUri?.startsWith("${LocalArtworkUri.SCHEME}://") == true) {
            val songId = rawArtworkUri.let(LocalArtworkUri::parseSongId) ?: return null
            return SharedArtworkContentProvider.buildSongUri(
                packageName = pkg,
                songId = songId,
                cacheBustToken = LocalArtworkUri.extractCacheBustToken(rawArtworkUri)
            )
        }
        return normalizeArtworkUri(rawArtworkUri, SUPPORTED_INTERNAL_ARTWORK_SCHEMES)
    }

    fun externalControllerArtworkUri(context: Context, rawArtworkUri: String?): Uri? {
        if (rawArtworkUri.isNullOrBlank()) return null
        val appContext = context.applicationContext
        val pkg = applicationPackageName ?: appContext.packageName

        if (rawArtworkUri.startsWith("telegram_art://")) {
            // Resolved in-process by TelegramCoilFetcher (online cover first), which the
            // session's Coil BitmapLoader uses for the notification and lock screen.
            return Uri.parse(rawArtworkUri)
        }

        if (rawArtworkUri.startsWith("content://${SharedArtworkContentProvider.authority(pkg)}")) {
            return Uri.parse(rawArtworkUri)
        }

        if (LocalArtworkUri.isLocalArtworkUri(rawArtworkUri)) {
            val songId = LocalArtworkUri.parseSongId(rawArtworkUri) ?: return null
            return SharedArtworkContentProvider.buildSongUri(
                packageName = pkg,
                songId = songId,
                cacheBustToken = LocalArtworkUri.extractCacheBustToken(rawArtworkUri)
            )
        }

        LocalArtworkUri.parseSongIdFromVolatileArtworkUri(rawArtworkUri)?.let { songId ->
            return SharedArtworkContentProvider.buildSongUri(
                packageName = pkg,
                songId = songId,
                cacheBustToken = LocalArtworkUri.extractCacheBustToken(rawArtworkUri)
            )
        }

        if (rawArtworkUri.startsWith("http://") || rawArtworkUri.startsWith("https://")) {
            return SharedArtworkContentProvider.buildRemoteUri(
                packageName = pkg,
                remoteUrl = rawArtworkUri
            )
        }

        val cleanPath = when {
            rawArtworkUri.startsWith("file://") -> rawArtworkUri.removePrefix("file://")
            rawArtworkUri.startsWith("/") -> rawArtworkUri
            else -> null
        }
        if (cleanPath != null) {
            val file = File(cleanPath)
            if (file.exists() && file.isFile && file.canRead()) {
                return SharedArtworkContentProvider.buildFileUri(packageName = pkg, file = file)
            }
        }

        val normalizedUri = normalizeArtworkUri(rawArtworkUri, SUPPORTED_EXTERNAL_ARTWORK_SCHEMES)
            ?: return null
        return when (normalizedUri.scheme?.lowercase()) {
            "http", "https" -> SharedArtworkContentProvider.buildRemoteUri(
                packageName = pkg,
                remoteUrl = rawArtworkUri
            )
            "file" -> normalizedUri.path
                ?.takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.let { file ->
                    if (file.exists() && file.isFile && file.canRead()) {
                        SharedArtworkContentProvider.buildFileUri(packageName = pkg, file = file)
                    } else {
                        providerBackedArtworkUri(context, file) ?: normalizedUri
                    }
                } ?: normalizedUri
            null -> null
            else -> normalizedUri
        }
    }

    private fun buildMediaMetadataForSong(
        song: Song,
        // No stored cover (common for streamed YouTube rows) left the notification/lock screen
        // blank: fall back to the video thumbnail or local embedded art.
        exposedArtworkUri: Uri? = artworkUri(song.albumArtUriString)
            ?: artworkUri(resolveArtworkUri(null, song.id, song.youtubeId))
    ): MediaMetadata {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.displayArtist)
            .setAlbumTitle(song.album)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)

        exposedArtworkUri?.let { artworkUri ->
            metadataBuilder.setArtworkUri(artworkUri)
        }

        val extras = Bundle().apply {
            putBoolean(EXTERNAL_EXTRA_FLAG, song.id.startsWith(EXTERNAL_MEDIA_ID_PREFIX))
            putString(EXTERNAL_EXTRA_ALBUM, song.album)
            putLong(EXTERNAL_EXTRA_DURATION, song.duration)
            putString(EXTERNAL_EXTRA_CONTENT_URI, song.contentUriString)
            song.youtubeId?.let { putString(EXTERNAL_EXTRA_YOUTUBE_ID, it) }
            (exposedArtworkUri?.toString() ?: song.albumArtUriString)?.let {
                putString(EXTERNAL_EXTRA_ALBUM_ART, it)
            }
            song.genre?.let { putString(EXTERNAL_EXTRA_GENRE, it) }
            putInt(EXTERNAL_EXTRA_TRACK, song.trackNumber)
            putInt(EXTERNAL_EXTRA_YEAR, song.year)
            putLong(EXTERNAL_EXTRA_DATE_ADDED, song.dateAdded)
            putString(EXTERNAL_EXTRA_MIME_TYPE, song.mimeType)
            putInt(EXTERNAL_EXTRA_BITRATE, song.bitrate ?: 0)
            putInt(EXTERNAL_EXTRA_SAMPLE_RATE, song.sampleRate ?: 0)
            putString(EXTERNAL_EXTRA_FILE_PATH, song.path)
        }

        metadataBuilder.setExtras(extras)
        return metadataBuilder.build()
    }

    private fun normalizeArtworkUri(
        rawArtworkUri: String?,
        supportedSchemes: Set<String>
    ): Uri? {
        if (rawArtworkUri.isNullOrBlank()) {
            return null
        }

        if (LocalArtworkUri.isLocalArtworkUri(rawArtworkUri)) {
            return if (LocalArtworkUri.SCHEME in supportedSchemes) {
                Uri.parse(rawArtworkUri)
            } else {
                null
            }
        }

        if (rawArtworkUri.startsWith("/")) {
            return Uri.fromFile(File(rawArtworkUri))
        }

        val uri = rawArtworkUri.toUri()
        val scheme = uri.scheme?.lowercase()
        return if (scheme != null && scheme in supportedSchemes) {
            uri
        } else {
            null
        }
    }

    private fun providerBackedArtworkUri(context: Context, file: File): Uri? {
        val canonicalFile = runCatching { file.canonicalFile }.getOrElse { file.absoluteFile }
        if (!isInsideAppStorage(context, canonicalFile)) {
            return null
        }

        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.provider", canonicalFile)
        }.getOrNull()
    }

    private fun isInsideAppStorage(context: Context, file: File): Boolean {
        val storageRoots = listOf(context.cacheDir, context.filesDir)
            .mapNotNull { root -> runCatching { root.canonicalFile }.getOrNull() }

        return storageRoots.any { root ->
            file.path == root.path || file.path.startsWith(root.path + File.separator)
        }
    }
}
