package com.unshoo.pixelmusic.data.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TelegramAudioFetcherTest {
    private val chatId = -1001234567890L

    private fun file(id: Int, path: String = "", completed: Boolean = false) = TdApi.File().apply {
        this.id = id
        size = 1024L
        local = TdApi.LocalFile().apply {
            this.path = path
            isDownloadingCompleted = completed
        }
    }

    private fun audioMessage(
        id: Long,
        date: Int,
        title: String,
        performer: String,
        fileName: String,
        mimeType: String,
        durationSec: Int = 180,
        fileId: Int = id.toInt()
    ) = TdApi.Message().apply {
        this.id = id
        this.chatId = this@TelegramAudioFetcherTest.chatId
        this.date = date
        content = TdApi.MessageAudio(
            TdApi.Audio().apply {
                this.title = title
                this.performer = performer
                this.fileName = fileName
                this.mimeType = mimeType
                this.duration = durationSec
                audio = file(fileId)
            },
            TdApi.FormattedText("", emptyArray())
        )
    }

    private fun documentMessage(
        id: Long,
        date: Int,
        fileName: String,
        mimeType: String,
        fileId: Int = id.toInt(),
        thumbnail: TdApi.Thumbnail? = null
    ) = TdApi.Message().apply {
        this.id = id
        this.chatId = this@TelegramAudioFetcherTest.chatId
        this.date = date
        content = TdApi.MessageDocument(
            TdApi.Document().apply {
                this.fileName = fileName
                this.mimeType = mimeType
                this.thumbnail = thumbnail
                document = file(fileId)
            },
            TdApi.FormattedText("", emptyArray())
        )
    }

    private fun videoMessage(
        id: Long,
        date: Int,
        fileName: String,
        mimeType: String,
        durationSec: Int = 210,
        fileId: Int = id.toInt()
    ) = TdApi.Message().apply {
        this.id = id
        this.chatId = this@TelegramAudioFetcherTest.chatId
        this.date = date
        content = TdApi.MessageVideo().apply {
            video = TdApi.Video().apply {
                this.fileName = fileName
                this.mimeType = mimeType
                this.duration = durationSec
                video = file(fileId)
            }
        }
    }

    @Test
    fun fetchesDolbyAc3M4aAcrossAudioDocumentAndVideoFiltersWithPagination() = runBlocking {
        val requests = mutableListOf<TdApi.SearchChatMessages>()
        val cachedThumbs = mutableListOf<Pair<Int, String>>()
        val thumb = TdApi.Thumbnail().apply {
            file = file(id = 999, path = "/cache/thumb.jpg", completed = true)
        }
        val topic = TdApi.MessageTopicForum(42)

        val fetcher = TelegramAudioFetcher(
            send = { request ->
                val search = request as TdApi.SearchChatMessages
                requests += search
                when (search.filter) {
                    is TdApi.SearchMessagesFilterAudio -> TdApi.FoundChatMessages().apply {
                        messages = arrayOf(
                            audioMessage(
                                id = 10L,
                                date = 100,
                                title = "Atmos Track",
                                performer = "Artist A",
                                fileName = "Atmos Track.m4a",
                                mimeType = "audio/eac3-joc"
                            )
                        )
                        nextFromMessageId = 0L
                    }
                    is TdApi.SearchMessagesFilterDocument -> when (search.fromMessageId) {
                        0L -> TdApi.FoundChatMessages().apply {
                            messages = arrayOf(
                                documentMessage(
                                    id = 20L,
                                    date = 200,
                                    fileName = "Dolby AC3 Song.M4A",
                                    mimeType = "application/octet-stream",
                                    thumbnail = thumb
                                ),
                                documentMessage(
                                    id = 21L,
                                    date = 190,
                                    fileName = "Cover Booklet.pdf",
                                    mimeType = "application/pdf"
                                ),
                                documentMessage(
                                    id = 22L,
                                    date = 185,
                                    fileName = "ac3",
                                    mimeType = "application/octet-stream"
                                )
                            )
                            nextFromMessageId = 20L
                        }
                        20L -> TdApi.FoundChatMessages().apply {
                            messages = arrayOf(
                                documentMessage(
                                    id = 23L,
                                    date = 150,
                                    fileName = "Surround.eac3",
                                    mimeType = ""
                                ),
                                documentMessage(
                                    id = 24L,
                                    date = 140,
                                    fileName = "Classic.ac3",
                                    mimeType = "audio/ac3"
                                ),
                                documentMessage(
                                    id = 25L,
                                    date = 130,
                                    fileName = "NextGen.ac4",
                                    mimeType = "application/octet-stream"
                                ),
                                // Duplicate message id of audioMessage 10L should keep richer MessageAudio metadata.
                                documentMessage(
                                    id = 10L,
                                    date = 100,
                                    fileName = "Fallback Name.m4a",
                                    mimeType = "audio/mp4"
                                )
                            )
                            nextFromMessageId = 0L
                        }
                        else -> error("Unexpected offset ${search.fromMessageId}")
                    }
                    is TdApi.SearchMessagesFilterVideo -> TdApi.FoundChatMessages().apply {
                        messages = arrayOf(
                            videoMessage(
                                id = 30L,
                                date = 250,
                                fileName = "Wrapped Dolby.m4a",
                                mimeType = "video/mp4",
                                durationSec = 245
                            ),
                            videoMessage(
                                id = 31L,
                                date = 240,
                                fileName = "Music Video.mp4",
                                mimeType = "video/mp4",
                                durationSec = 245
                            )
                        )
                        nextFromMessageId = 0L
                    }
                    else -> error("Unexpected filter ${search.filter}")
                }
            },
            onThumbnailCached = { id, path -> cachedThumbs += id to path }
        )

        val songs = fetcher.fetch(chatId, topic)

        assertEquals(listOf(30L, 20L, 23L, 24L, 25L, 10L).map { "${chatId}_$it" }, songs.map { it.id })
        assertTrue(requests.all { it.chatId == chatId && it.topicId === topic })
        assertEquals(4, requests.size)
        assertEquals(listOf(999 to "/cache/thumb.jpg"), cachedThumbs)

        val byId = songs.associateBy { it.id }
        assertEquals("Wrapped Dolby", byId["${chatId}_30"]?.title)
        assertEquals("audio/mp4", byId["${chatId}_30"]?.mimeType)
        assertEquals(245_000L, byId["${chatId}_30"]?.duration)

        assertEquals("Dolby AC3 Song", byId["${chatId}_20"]?.title)
        assertEquals("audio/mp4", byId["${chatId}_20"]?.mimeType)

        assertEquals("Surround", byId["${chatId}_23"]?.title)
        assertEquals("audio/eac3", byId["${chatId}_23"]?.mimeType)

        assertEquals("Classic", byId["${chatId}_24"]?.title)
        assertEquals("audio/ac3", byId["${chatId}_24"]?.mimeType)

        assertEquals("NextGen", byId["${chatId}_25"]?.title)
        assertEquals("audio/ac-4", byId["${chatId}_25"]?.mimeType)

        assertEquals("Atmos Track", byId["${chatId}_10"]?.title)
        assertEquals("Artist A", byId["${chatId}_10"]?.artist)
        assertEquals("audio/eac3-joc", byId["${chatId}_10"]?.mimeType)
    }

    @Test
    fun normalizesAudioMessageFallbackMimeAndPropagatesFilterErrors() = runBlocking {
        val mappingFetcher = TelegramAudioFetcher(send = { error("unused") })
        val mapped = mappingFetcher.mapMessageToSong(
            audioMessage(
                id = 1L,
                date = 10,
                title = "",
                performer = "",
                fileName = "01. Dolby Track.m4a",
                mimeType = "video/mp4"
            )
        )!!
        assertEquals("01. Dolby Track", mapped.title)
        assertEquals("Unknown Artist", mapped.artist)
        assertEquals("audio/mp4", mapped.mimeType)

        val failingFetcher = TelegramAudioFetcher(
            send = { request ->
                val search = request as TdApi.SearchChatMessages
                if (search.filter is TdApi.SearchMessagesFilterDocument) {
                    throw TdlibRequestException(500, "Temporary failure")
                }
                TdApi.FoundChatMessages().apply {
                    messages = emptyArray()
                    nextFromMessageId = 0L
                }
            }
        )
        assertThrows(TdlibRequestException::class.java) {
            runBlocking { failingFetcher.fetch(chatId, null) }
        }
    }

    @Test
    fun rejectsRepeatedNextFromMessageId() {
        val repeatedFetcher = TelegramAudioFetcher(
            send = { request ->
                val search = request as TdApi.SearchChatMessages
                if (search.filter is TdApi.SearchMessagesFilterDocument) {
                    TdApi.FoundChatMessages().apply {
                        messages = emptyArray()
                        nextFromMessageId = 55L
                    }
                } else {
                    TdApi.FoundChatMessages().apply {
                        messages = emptyArray()
                        nextFromMessageId = 0L
                    }
                }
            }
        )
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repeatedFetcher.fetch(chatId, null) }
        }
    }

    @Test
    fun parsesArtistAndTitleFromFilenamesAndUntaggedAudio() {
        val fetcher = TelegramAudioFetcher(send = { error("unused") })

        val doc = fetcher.mapMessageToSong(
            documentMessage(1L, 10, "Aditya Rikhari - Rehle.m4a", "audio/mp4")
        )!!
        assertEquals("Aditya Rikhari", doc.artist)
        assertEquals("Rehle", doc.title)

        val numberedDot = fetcher.mapMessageToSong(
            documentMessage(2L, 10, "01. Aditya Rikhari - Rehle.m4a", "audio/mp4")
        )!!
        assertEquals("Aditya Rikhari", numberedDot.artist)
        assertEquals("Rehle", numberedDot.title)

        val numberedDash = fetcher.mapMessageToSong(
            documentMessage(3L, 10, "01 - Aditya Rikhari - Rehle.m4a", "audio/mp4")
        )!!
        assertEquals("Aditya Rikhari", numberedDash.artist)
        assertEquals("Rehle", numberedDash.title)

        val hyphenatedArtist = fetcher.mapMessageToSong(
            videoMessage(4L, 10, "Jay-Z - Empire State of Mind.m4a", "video/mp4")
        )!!
        assertEquals("Jay-Z", hyphenatedArtist.artist)
        assertEquals("Empire State of Mind", hyphenatedArtist.title)

        val numericBand = fetcher.mapMessageToSong(
            documentMessage(5L, 10, "50 Cent - In Da Club.m4a", "audio/mp4")
        )!!
        assertEquals("50 Cent", numericBand.artist)
        assertEquals("In Da Club", numericBand.title)

        val multiDash = fetcher.mapMessageToSong(
            documentMessage(6L, 10, "Aditya Rikhari - Aaja - Acoustic.m4a", "audio/mp4")
        )!!
        assertEquals("Aditya Rikhari", multiDash.artist)
        assertEquals("Aaja - Acoustic", multiDash.title)

        val trackNumberOnly = fetcher.mapMessageToSong(
            documentMessage(7L, 10, "01 - Rehle.m4a", "audio/mp4")
        )!!
        assertEquals("Telegram Audio", trackNumberOnly.artist)
        assertEquals("01 - Rehle", trackNumberOnly.title)

        val untaggedAudio = fetcher.mapMessageToSong(
            audioMessage(8L, 10, "", "", "Aditya Rikhari - Rehle.m4a", "audio/mp4")
        )!!
        assertEquals("Aditya Rikhari", untaggedAudio.artist)
        assertEquals("Rehle", untaggedAudio.title)

        val taggedAudio = fetcher.mapMessageToSong(
            audioMessage(9L, 10, "Part I - Intro", "Real Artist", "ignored.m4a", "audio/mp4")
        )!!
        assertEquals("Real Artist", taggedAudio.artist)
        assertEquals("Part I - Intro", taggedAudio.title)
    }
}
