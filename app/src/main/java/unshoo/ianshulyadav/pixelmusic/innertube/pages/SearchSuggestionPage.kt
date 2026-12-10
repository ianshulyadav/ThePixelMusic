/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */





package unshoo.ianshulyadav.pixelmusic.innertube.pages

import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchSuggestions
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.GetSearchSuggestionsResponse

object SearchSuggestionPage {
    fun fromResponse(response: GetSearchSuggestionsResponse): SearchSuggestions {
        val entries = response.contents.orEmpty().flatMap { it.searchSuggestionsSectionRenderer?.contents.orEmpty() }
        return SearchSuggestions(
            queries = entries.mapNotNull { entry ->
                val suggestion = entry.searchSuggestionRenderer ?: return@mapNotNull null
                suggestion.navigationEndpoint.searchEndpoint?.query?.trim()?.takeIf { it.isNotEmpty() }
                    ?: suggestion.suggestion.runs?.joinToString(separator = "") { it.text }
                        ?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct(),
            recommendedItems = entries.mapNotNull { entry ->
                entry.musicResponsiveListItemRenderer?.let { SearchPage.toYTItem(it) }
            }.distinctBy { it.id },
        )
    }
}
