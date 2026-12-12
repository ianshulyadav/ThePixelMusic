package unshoo.ianshulyadav.pixelmusic.innertube.search

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem

class SearchResponseParserTest {
    @Test
    fun nestedSongsInheritOnlyMissingArtistCredits() {
        fun track(id: String, metadata: String) = """
            {"musicResponsiveListItemRenderer":{
                "playlistItemData":{"videoId":"$id"},
                "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Track $id"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$metadata"}]}}}
                ]
            }}
        """
        val contents = Json.parseToJsonElement("""
            {"sectionListRenderer":{"contents":[{"musicCardShelfRenderer":{
                "title":{"runs":[{"text":"Kazinama"}]},
                "onTap":{"browseEndpoint":{"browseId":"UC123"}},
                "contents":[${track("one", "Song")},${track("two", "Guest")}]
            }}]}}
        """)

        val songs = SearchResponseParser.parseFirstPage(contents).items.filterIsInstance<SongItem>()
        assertEquals(listOf(Artist("Kazinama", "UC123")), songs[0].artists)
        assertEquals("Guest", songs[1].artists.single().name)
    }
}
