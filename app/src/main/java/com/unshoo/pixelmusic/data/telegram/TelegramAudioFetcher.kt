package com.unshoo.pixelmusic.data.telegram

import com.unshoo.pixelmusic.data.model.Song
import java.util.Locale
import org.drinkless.tdlib.TdApi

private val LEADING_TRACK_PREFIX_REGEX = Regex("^\\d{1,3}\\s*[-.)]\\s*(?=.+\\s+[-–—]\\s+)")
private val ARTIST_TITLE_SEPARATOR_REGEX = Regex("\\s+[-–—]\\s+")

/**
 * Splits filenames formatted as "{artist} - {title}" (optionally prefixed by a track number
 * like "01. " or "01 - "). Leaves text untouched when there is no separator or the left side
 * is blank or purely numeric.
 */
internal fun parseTelegramArtistAndTitle(
    rawTitle: String,
    fallbackArtist: String,
): Pair<String, String> {
    val trimmed = rawTitle.trim()
    if (trimmed.isEmpty()) return fallbackArtist to trimmed
    val withoutTrackPrefix = trimmed.replace(LEADING_TRACK_PREFIX_REGEX, "")
    val parts = withoutTrackPrefix.split(ARTIST_TITLE_SEPARATOR_REGEX, limit = 2)
    if (parts.size == 2) {
        val artist = parts[0].trim()
        val title = parts[1].trim()
        if (artist.isNotEmpty() && title.isNotEmpty() && !artist.all(Char::isDigit)) {
            return artist to title
        }
    }
    return fallbackArtist to trimmed
}

internal fun isPlaceholderTelegramArtist(artist: String?): Boolean {
    val normalized = artist?.trim().orEmpty()
    return normalized.isEmpty() ||
        normalized.equals("Telegram Audio", ignoreCase = true) ||
        normalized.equals("Unknown Artist", ignoreCase = true)
}

/**
 * Fetches audio tracks from a Telegram chat or forum topic across audio, document,
 * and video message filters so formats Telegram does not index as MessageAudio
 * (such as Dolby AC-3 / E-AC-3 / Atmos .m4a files sent as files or containers)
 * are discovered, normalized, and deduplicated by message id.
 */
internal class TelegramAudioFetcher(
    private val send: suspend (TdApi.Function<*>) -> TdApi.Object,
    private val onThumbnailCached: (fileId: Int, localPath: String) -> Unit = { _, _ -> }
) {
    companion object {
        private const val PAGE_SIZE = 100
        private const val UNKNOWN_TITLE = "Unknown Title"
        private const val UNKNOWN_TRACK = "Unknown Track"
        private const val UNKNOWN_ARTIST = "Unknown Artist"
        private const val DOCUMENT_ARTIST = "Telegram Audio"
        private const val TELEGRAM_ALBUM = "Telegram Stream"

        private val EXTENSION_TO_MIME_TYPE = mapOf(
            "mp3" to "audio/mpeg",
            "flac" to "audio/flac",
            "wav" to "audio/wav",
            "m4a" to "audio/mp4",
            "m4b" to "audio/mp4",
            "m4p" to "audio/mp4",
            "ogg" to "audio/ogg",
            "opus" to "audio/opus",
            "aac" to "audio/aac",
            "ac3" to "audio/ac3",
            "ec3" to "audio/eac3",
            "eac3" to "audio/eac3",
            "ac4" to "audio/ac-4",
            "alac" to "audio/alac",
            "aiff" to "audio/aiff",
            "aif" to "audio/aiff",
            "wma" to "audio/x-ms-wma",
            "mka" to "audio/x-matroska"
        )
    }

    // Propagate any page failure before callers replace the previously synced tracks.
    suspend fun fetch(chatId: Long, topic: TdApi.MessageTopic?): List<Song> {
        val songsById = LinkedHashMap<String, Song>()
        val filters = listOf(
            TdApi.SearchMessagesFilterAudio(),
            TdApi.SearchMessagesFilterDocument(),
            TdApi.SearchMessagesFilterVideo()
        )
        filters.forEach { filter ->
            fetchByFilter(chatId, topic, filter, songsById)
        }
        return songsById.values.sortedWith(
            compareByDescending<Song> { it.dateAdded }
                .thenByDescending { it.id.substringAfterLast('_').toLongOrNull() ?: 0L }
        )
    }

    private suspend fun fetchByFilter(
        chatId: Long,
        topic: TdApi.MessageTopic?,
        filter: TdApi.SearchMessagesFilter,
        songsById: MutableMap<String, Song>
    ) {
        var offsetId = 0L
        do {
            val request = TdApi.SearchChatMessages().apply {
                this.chatId = chatId
                topicId = topic
                query = ""
                fromMessageId = offsetId
                limit = PAGE_SIZE
                this.filter = filter
            }
            val response = send(request) as TdApi.FoundChatMessages
            response.messages?.forEach { message ->
                mapMessageToSong(message)?.let { song ->
                    songsById.putIfAbsent(song.id, song)
                }
            }
            val next = response.nextFromMessageId
            check(next == 0L || next != offsetId) { "Telegram returned a repeated audio page" }
            offsetId = next
        } while (offsetId != 0L)
    }

    internal fun mapMessageToSong(message: TdApi.Message): Song? {
        return when (val content = message.content) {
            is TdApi.MessageAudio -> {
                val audio = content.audio
                val thumbnail = audio.albumCoverThumbnail
                    ?: audio.externalAlbumCovers?.maxByOrNull { it.width * it.height }
                cacheThumbnailIfDownloaded(thumbnail)

                val rawTitle = audio.title?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: titleFromFileName(audio.fileName, UNKNOWN_TITLE)
                val rawArtist = audio.performer?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: UNKNOWN_ARTIST
                val (resolvedArtist, resolvedTitle) = if (isPlaceholderTelegramArtist(rawArtist)) {
                    parseTelegramArtistAndTitle(rawTitle, rawArtist)
                } else {
                    rawArtist to rawTitle
                }

                buildSong(
                    message = message,
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    durationMs = audio.duration * 1000L,
                    fileId = audio.audio.id,
                    mimeType = resolveMimeType(audio.mimeType, audio.fileName)
                )
            }
            is TdApi.MessageDocument -> {
                val document = content.document
                val mimeType = resolveAudioMimeOrNull(document.mimeType, document.fileName)
                    ?: return null
                cacheThumbnailIfDownloaded(document.thumbnail)

                val (resolvedArtist, resolvedTitle) = parseTelegramArtistAndTitle(
                    rawTitle = titleFromFileName(document.fileName, UNKNOWN_TRACK),
                    fallbackArtist = DOCUMENT_ARTIST
                )

                buildSong(
                    message = message,
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    durationMs = 0L,
                    fileId = document.document.id,
                    mimeType = mimeType
                )
            }
            is TdApi.MessageVideo -> {
                val video = content.video
                val mimeType = resolveAudioMimeOrNull(video.mimeType, video.fileName)
                    ?: return null
                cacheThumbnailIfDownloaded(video.thumbnail)

                val (resolvedArtist, resolvedTitle) = parseTelegramArtistAndTitle(
                    rawTitle = titleFromFileName(video.fileName, UNKNOWN_TRACK),
                    fallbackArtist = DOCUMENT_ARTIST
                )

                buildSong(
                    message = message,
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    durationMs = video.duration * 1000L,
                    fileId = video.video.id,
                    mimeType = mimeType
                )
            }
            else -> null
        }
    }

    private fun buildSong(
        message: TdApi.Message,
        title: String,
        artist: String,
        durationMs: Long,
        fileId: Int,
        mimeType: String
    ): Song = Song(
        id = "${message.chatId}_${message.id}",
        title = title,
        artist = artist,
        artistId = -1,
        album = TELEGRAM_ALBUM,
        albumId = -1,
        path = "",
        contentUriString = "telegram://${message.chatId}/${message.id}",
        albumArtUriString = "telegram_art://${message.chatId}/${message.id}",
        duration = durationMs,
        telegramFileId = fileId,
        telegramChatId = message.chatId,
        mimeType = mimeType,
        bitrate = 0,
        sampleRate = 0,
        year = 0,
        trackNumber = 0,
        dateAdded = message.date.toLong(),
        isFavorite = false
    )

    private fun cacheThumbnailIfDownloaded(thumbnail: TdApi.Thumbnail?) {
        val local = thumbnail?.file?.local ?: return
        if (local.isDownloadingCompleted && !local.path.isNullOrEmpty()) {
            onThumbnailCached(thumbnail.file.id, local.path)
        }
    }

    private fun resolveAudioMimeOrNull(rawMimeType: String?, fileName: String?): String? {
        val trimmedMime = rawMimeType?.trim().orEmpty()
        if (isAudioMime(trimmedMime)) return trimmedMime
        return EXTENSION_TO_MIME_TYPE[extractExtension(fileName)]
    }

    private fun resolveMimeType(rawMimeType: String?, fileName: String?): String {
        val trimmedMime = rawMimeType?.trim().orEmpty()
        if (isAudioMime(trimmedMime)) return trimmedMime
        return EXTENSION_TO_MIME_TYPE[extractExtension(fileName)] ?: trimmedMime
    }

    private fun isAudioMime(mimeType: String): Boolean {
        val normalized = mimeType.lowercase(Locale.ROOT)
        return normalized.startsWith("audio/") ||
            normalized == "application/ogg" ||
            normalized == "application/x-ogg"
    }

    private fun extractExtension(fileName: String?): String {
        val trimmed = fileName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val dotIndex = trimmed.lastIndexOf('.')
        return if (dotIndex in 0 until trimmed.lastIndex) {
            trimmed.substring(dotIndex + 1)
        } else {
            ""
        }
    }

    private fun titleFromFileName(fileName: String?, fallback: String): String {
        val trimmed = fileName?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        val dotIndex = trimmed.lastIndexOf('.')
        val baseName = when {
            dotIndex > 0 -> trimmed.substring(0, dotIndex)
            dotIndex == 0 -> ""
            else -> trimmed
        }
        return baseName.trim().ifEmpty { fallback }
    }
}
