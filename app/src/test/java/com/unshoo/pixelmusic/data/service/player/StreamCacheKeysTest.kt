package com.unshoo.pixelmusic.data.service.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class StreamCacheKeysTest {
    @Test
    fun `different formats of one song never share a cache key`() {
        val opus = StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://rr1.googlevideo.com/videoplayback?expire=1&itag=251&id=x")
        val aac = StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://rr1.googlevideo.com/videoplayback?itag=140&expire=1")
        val saavn = StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://aac.saavncdn.com/123/abc_320.mp4")
        assertEquals("dQw4w9WgX_Q#251", opus)
        assertEquals("dQw4w9WgX_Q#140", aac)
        assertEquals("dQw4w9WgX_Q#774", StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://rr1.googlevideo.com/videoplayback?itag=774"))
        assertEquals("dQw4w9WgX_Q#141", StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://rr1.googlevideo.com/videoplayback?itag=141"))
        assertEquals(saavn, StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://aac.saavncdn.com/123/abc_320.mp4?token=new"))
        assertNotEquals(saavn, StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://aac.saavncdn.com/123/other_320.mp4"))
        assertNotEquals(saavn, StreamCacheKeys.forStream("dQw4w9WgX_Q", "https://aac.saavncdn.com/123/abc_96.mp4"))
        assertNotEquals(opus, aac)
    }

    @Test
    fun `a refreshed link in the same format keeps the same key`() {
        val first = StreamCacheKeys.forStream("abc", "https://a.googlevideo.com/videoplayback?itag=251&expire=100&sig=1")
        val refreshed = StreamCacheKeys.forStream("abc", "https://b.googlevideo.com/videoplayback?expire=999&itag=251&sig=2")
        assertEquals(first, refreshed)
    }

    @Test
    fun `local files and unknown urls fall back to the video id`() {
        assertEquals("abc", StreamCacheKeys.forStream("abc", "file:///x.m4a"))
        assertEquals("abc", StreamCacheKeys.forStream("abc", null))
    }

    @Test
    fun `matchingKeys finds sibling renditions ranked highest quality first and isolates prefixes`() {
        val keys = listOf(
            "abc12345678#249",
            "abc12345678#saavn_xyz",
            "abc12345678#140",
            "abc12345678#774",
            "abc12345678#251",
            "abc12345678",
            "abc123456789#774",
            "other#251",
        )
        assertEquals(
            listOf(
                "abc12345678#774",
                "abc12345678#251",
                "abc12345678#140",
                "abc12345678#249",
                "abc12345678#saavn_xyz",
                "abc12345678",
            ),
            StreamCacheKeys.matchingKeys("abc12345678", keys),
        )
    }
}
