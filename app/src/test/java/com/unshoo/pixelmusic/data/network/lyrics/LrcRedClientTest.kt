package com.unshoo.pixelmusic.data.network.lyrics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LrcRedClientTest {

    private val takkneJson = """
        {
          "hits": [
            {
              "isrc": "QT6672603052",
              "title": "Takkne",
              "artist": "Sarrb, Starboy X, Agaazz",
              "album": "Takkne - Single",
              "year": 2026,
              "duration": 232.34,
              "cover": "https://lrc.red/s/QT6672603052.webp"
            }
          ],
          "next": null
        }
    """.trimIndent()

    private val multiHitsJson = """
        {
          "hits": [
            { "isrc": "USAAA0000001", "title": "Song (Live)", "artist": "Artist", "duration": 200.0 },
            { "isrc": "USAAA0000002", "title": "Song", "artist": "Other Person", "duration": 200.0 },
            { "isrc": "USAAA0000003", "title": "Song", "artist": "Artist", "duration": 201.5 },
            { "isrc": "USAAA0000004", "title": "Song", "artist": "Artist", "duration": 250.0 }
          ]
        }
    """.trimIndent()

    @Test
    fun validatesDocumentUrlStrictly() {
        assertEquals("https://lrc.red/s/QT6672603052.ttml", LrcRedClient.documentUrl(" qt6672603052 "))
        assertNull(LrcRedClient.documentUrl("../search.json?q=x"))
        assertNull(LrcRedClient.documentUrl("SHORT"))
        assertNull(LrcRedClient.documentUrl(""))
    }

    @Test
    fun selectsMatchingStudioHitByTitleArtistAndDuration() {
        val takkneHits = LrcRedClient.parseSearchHits(takkneJson)
        val matched = LrcRedClient.selectBestHit(takkneHits, "Takkne", "SARRB, Starboy X", 232_000L)
        assertEquals("QT6672603052", matched?.isrc)
        assertNull(LrcRedClient.selectBestHit(takkneHits, "Takkne", "Unrelated Artist", 232_000L))
        assertNull(LrcRedClient.selectBestHit(takkneHits, "Takkne", "SARRB", 180_000L))

        val multiHits = LrcRedClient.parseSearchHits(multiHitsJson)
        assertEquals("USAAA0000003", LrcRedClient.selectBestHit(multiHits, "Song", "Artist", 200_000L)?.isrc)
        assertEquals("USAAA0000001", LrcRedClient.selectBestHit(multiHits, "Song (Live)", "Artist", 200_000L)?.isrc)
    }

    @Test
    fun timingNoneTtmlReturnsPlainLyricsOnly() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" lrc:timing="None">
              <body>
                <div>
                  <p>Tenu takkne to dass kive roka</p>
                  <p>.</p>
                  <p>Tere bin kuch naaa</p>
                  <p>Sohniyee</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = LrcRedClient.parseTtmlLyrics(ttml)
        assertNull(parsed.syncedLrc)
        assertEquals("Tenu takkne to dass kive roka\nTere bin kuch naaa\nSohniyee", parsed.plainText)
    }

    @Test
    fun wordSyncedTtmlConvertsToEnhancedLrcAndDropsRomanization() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Word">
              <body>
                <div>
                  <p begin="27.395" end="28.960"><span begin="27.395" end="27.549">I</span> <span begin="27.549" end="27.740">been</span> <span ttm:role="x-roman">ignored</span></p>
                  <p begin="00:30.189" end="00:32.529"><span begin="00:30.189" end="00:30.396">Here</span> &amp; <span begin="00:31.000" end="00:32.529">now</span></p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = LrcRedClient.parseTtmlLyrics(ttml)
        assertNotNull(parsed.syncedLrc)
        val lines = parsed.syncedLrc!!.lines()
        assertEquals("[00:27.39]<00:27.39>I <00:27.54>been", lines[0])
        assertEquals("[00:30.18]<00:30.18>Here & <00:31.00>now", lines[1])
        assertTrue(parsed.plainText!!.contains("I been"))
        assertTrue(!parsed.plainText.contains("ignored"))
    }

    @Test
    fun allZeroTimestampDocumentDemotesToPlainLyrics() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body>
                <p begin="00:00.00">Line one</p>
                <p begin="0.000">Line two</p>
              </body>
            </tt>
        """.trimIndent()

        val parsed = LrcRedClient.parseTtmlLyrics(ttml)
        assertNull(parsed.syncedLrc)
        assertEquals("Line one\nLine two", parsed.plainText)
    }

    @Test
    fun toRecordUsesNegativeDeterministicId() {
        val hit = LrcRedClient.parseSearchHits(takkneJson).single()
        val first = LrcRedClient.toRecord(hit, null, "lyrics")
        val second = LrcRedClient.toRecord(hit, null, "lyrics")
        assertTrue(first.id < 0)
        assertEquals(first.id, second.id)
        assertEquals("Takkne", first.name)
    }
}
