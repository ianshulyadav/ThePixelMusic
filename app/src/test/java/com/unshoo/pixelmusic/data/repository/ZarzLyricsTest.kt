package com.unshoo.pixelmusic.data.repository

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ZarzLyricsTest {
    @Test fun syllablesRetainTimingAndSpacing() {
        val input = """{"type":"syllable","content":[{"timestamp":1250,"text":[
            {"timestamp":1250,"text":"Tes","part":true},{"timestamp":1300,"text":"ting"},
            {"timestamp":2000,"text":"one"}]}]}"""
        assertEquals("[00:01.250]<00:01.250>Tes<00:01.300>ting <00:02.000>one", ZarzLyrics.parse(JSONObject(input)))
    }

    @Test fun linesAndPlainText() {
        assertEquals("[01:01.010]Test", ZarzLyrics.parse(JSONObject("""{"type":"line","content":[{"timestamp":61010,"text":[{"text":"Test"}]}]}""")))
        assertEquals("Test", ZarzLyrics.parse(JSONObject("""{"type":"unsynced","plain":"Test"}""")))
    }

    @Test fun invalidResponsesFallThrough() {
        for (body in listOf("{}", """{"error":"missing"}""", """{"type":"line","content":[{"text":[]}]}""")) {
            assertNull(ZarzLyrics.parse(JSONObject(body)))
        }
    }
}
