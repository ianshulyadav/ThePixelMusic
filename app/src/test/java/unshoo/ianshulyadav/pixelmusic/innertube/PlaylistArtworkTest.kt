package unshoo.ianshulyadav.pixelmusic.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.ThumbnailRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.body.Action
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.BrowseResponse
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PlaylistPage

class PlaylistArtworkTest {
    private val signed = "//yt3.ggpht.com/cover=s544?sqp=token&sig=ABC"
    private val thumbnails = """{"thumbnails":[
        {"url":"$signed","width":544},{"url":"small","width":48},{"url":"","width":900}
    ]}"""

    @Test
    fun preservesSignedCoverAcrossHeaderLayouts() {
        listOf(thumbnails, """{"croppedSquareThumbnailRenderer":{"thumbnail":$thumbnails}}""",
            """{"musicThumbnailRenderer":{"thumbnail":$thumbnails}}""").forEach {
            assertEquals("https:$signed", Json.decodeFromString<ThumbnailRenderer>(it).getThumbnailUrl())
        }
    }

    @Test
    fun topLevelEditableHeaderKeepsSingleColumnSongsAndUsesMicroformatCover() {
        val json = Json { explicitNulls = false; ignoreUnknownKeys = true }
        val response = json.decodeFromString<BrowseResponse>("""
            {
                "responseContext": {},
                "header":{"musicEditablePlaylistDetailHeaderRenderer":{"header":{
                    "musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"Avatar"}]}}
                }}},
                "microformat":{"microformatDataRenderer":{"thumbnail":$thumbnails}},
                "contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{
                    "sectionListRenderer":{"contents":[{},{"musicPlaylistShelfRenderer":{"contents":[
                        {"musicResponsiveListItemRenderer":{
                            "playlistItemData":{"videoId":"track"},
                            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song"}]}}}],
                            "thumbnail":{"thumbnails":[{"url":"song-art"}]}
                        }}
                    ]}}]}
                }}}]}}
            }
        """)
        val page = PlaylistPage.fromBrowseResponse("PLtest", response)
        assertTrue(page.playlist.isEditable)
        assertEquals("https:$signed", page.playlist.thumbnail)
        assertEquals("track", page.songs.single().id)
    }

    @Test
    fun editUsesPlaylistArtworkInsteadOfTheChannelAvatar() {
        val response = """{"newHeader":{"musicEditablePlaylistDetailHeaderRenderer":{"header":{
            "musicResponsiveHeaderRenderer":{"straplineThumbnail":{"thumbnails":[{"url":"avatar","width":1200}]},
            "thumbnail":{"musicThumbnailRenderer":{"thumbnail":$thumbnails}}}
        }}}}"""
        assertEquals("https:$signed", editedPlaylistArtwork(response))
        assertNull(editedPlaylistArtwork("""{"status":"STATUS_SUCCEEDED"}"""))
        assertThrows(IllegalStateException::class.java) {
            editedPlaylistArtwork("""{"status":"STATUS_FAILED","header":{}}""")
        }
        assertThrows(IllegalStateException::class.java) { editedPlaylistArtwork("""{"error":{}}""") }
    }

    @Test
    fun setUsesUploadBlobAndRemovalOmitsIt() {
        val set = Json.encodeToJsonElement(Action.serializer(), thumbnailAction("opaque")).jsonObject
        assertEquals("ACTION_SET_CUSTOM_THUMBNAIL", set.getValue("action").jsonPrimitive.content)
        assertEquals("opaque", set.getValue("addedCustomThumbnail").jsonObject
            .getValue("playlistScottyEncryptedBlobId").jsonPrimitive.content)
        val remove = Json.encodeToJsonElement(Action.serializer(), thumbnailAction(null)).jsonObject
        assertEquals("ACTION_REMOVE_CUSTOM_THUMBNAIL", remove.getValue("action").jsonPrimitive.content)
        assertFalse("addedCustomThumbnail" in remove)
    }
}
