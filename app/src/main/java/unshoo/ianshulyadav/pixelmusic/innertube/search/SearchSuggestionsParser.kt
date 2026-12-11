/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import kotlinx.serialization.json.JsonObject
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchSuggestions
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem

/**
 * Parser for `music/get_search_suggestions`.
 *
 * The response carries two kinds of sections: plain query strings
 * (`searchSuggestionsSectionRenderer.contents[].searchSuggestionRenderer`) and playable
 * recommendations (`...contents[].musicResponsiveListItemRenderer`). Both are read from raw JSON
 * so a new section type cannot make the whole suggestion list disappear.
 */
internal object SearchSuggestionsParser {

    fun fromResponse(response: JsonObject): SearchSuggestions {
        val queries = mutableListOf<String>()
        val items = mutableListOf<YTItem>()

        response["contents"].objects().forEach { section ->
            val renderer = section.singleObject("searchSuggestionsSectionRenderer") ?: return@forEach
            renderer["contents"].objects().forEach { entry ->
                entry.singleObject("searchSuggestionRenderer")?.let { suggestion ->
                    val query = suggestion["suggestion"].runsText()
                        ?: suggestion["query"].runsText()
                        ?: suggestion["navigationEndpoint"]
                            ?.asObject()
                            ?.singleObject("searchEndpoint")
                            ?.string("query")
                    query?.trim()?.takeIf { it.isNotBlank() }?.let(queries::add)
                    return@forEach
                }
                entry.singleObject("musicResponsiveListItemRenderer")?.let { row ->
                    SearchResponseParser.parseRow(row)?.let(items::add)
                }
            }
        }

        return SearchSuggestions(
            queries = queries.distinct(),
            recommendedItems = items.distinctBy { "${it::class.simpleName}:${it.id}" },
        )
    }
}
