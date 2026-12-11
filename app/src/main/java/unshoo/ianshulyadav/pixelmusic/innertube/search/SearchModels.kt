/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.utils.ContentFilterUtils

/**
 * One rendered shelf of the YouTube Music search response ("Songs", "Albums", "Top results", ...).
 *
 * Sections are kept instead of being flattened so that the UI can show what YouTube actually
 * ranked, and so that content rules can drop whole shelves without destroying the rest of the page.
 */
data class SearchSection(
    val title: String,
    val items: List<YTItem>,
) {
    /** Items as they arrive, videos and explicit tracks included. */
    val rawItems: List<YTItem>
        get() = items
}

/**
 * Flat result shape kept for call sites that only need a list plus the next token
 * (playlist matching, m3u import, quick picks, widgets, ...).
 */
data class SearchResult(
    val items: List<YTItem>,
    val continuation: String? = null,
)

/**
 * Result of a single search request (first page or a continuation page).
 *
 * [items] is the ordered, de-duplicated flattening of [sections]; [featured] is the "Top result"
 * card that YouTube renders above the shelves (can be a song, artist, album or playlist).
 */
data class SearchPage(
    /** Unfiltered shelves exactly as YouTube ranked them. */
    val sections: List<SearchSection> = emptyList(),
    /** Ordered, de-duplicated flattening of [sections] (Top result first). */
    val items: List<YTItem> = emptyList(),
    val featured: YTItem? = null,
    val featureCardType: String? = null,
    val correctedQuery: String? = null,
    val continuations: List<String> = emptyList(),
) {
    val featuredSongId: String?
        get() = (featured as? SongItem)?.id

    /** True when the page carries nothing at all (no card, no shelf, no continuation). */
    val isEmpty: Boolean
        get() = items.isEmpty() && featured == null && sections.isEmpty()

    companion object {
        val EMPTY = SearchPage(sections = emptyList(), items = emptyList())

        internal fun fromSections(
            sections: List<SearchSection>,
            featured: YTItem? = null,
            featureCardType: String? = null,
            correctedQuery: String? = null,
            continuations: List<String> = emptyList(),
        ): SearchPage {
            val ordered = buildList {
                featured?.let(::add)
                sections.forEach { addAll(it.items) }
            }.distinctBy { "${it::class.simpleName}:${it.id}" }
                .filter { it.id.isNotBlank() }
            return SearchPage(
                sections = sections,
                items = ordered,
                featured = featured,
                featureCardType = featureCardType,
                correctedQuery = correctedQuery,
                continuations = continuations,
            )
        }
    }
}

/**
 * Content rules are applied **after** the response has been parsed and ranked by YouTube.
 *
 * This is deliberate: filtering while parsing (the previous implementation) removed whole
 * categories and could leave an empty page with no continuation, which is what made "Pure YT
 * Music" look like search was broken. Here every rule only removes individual items.
 */
data class SearchContentRules(
    val hideVideos: Boolean = false,
    val hideExplicit: Boolean = false,
    val blockedWords: List<String> = emptyList(),
) {
    val isActive: Boolean
        get() = hideVideos || hideExplicit || blockedWords.isNotEmpty()

    fun blocks(item: YTItem): Boolean {
        if (blockedWords.isEmpty()) return false
        val (artist, album) = when (item) {
            is SongItem -> item.artists.joinToString(", ") { it.name } to item.album?.name
            is AlbumItem -> item.artists?.joinToString(", ") { it.name } to null
            is PlaylistItem -> item.author?.name to null
            is ArtistItem -> null to null
        }
        return ContentFilterUtils.matchesFilterKeywords(item.title, artist, album, blockedWords)
    }

    fun allows(item: YTItem): Boolean {
        if (item.id.isBlank()) return false
        if (hideExplicit && item.explicit) return false
        if (hideVideos && item is SongItem && item.isMusicVideo) return false
        if (blockedWords.isNotEmpty() && blocks(item)) return false
        return true
    }
}

/**
 * Applies [rules] to an already parsed page. Never throws and never empties [SearchPage.sections]
 * by removing something the rules only partly matched: a shelf is kept if it still has items.
 */
fun SearchPage.applyRules(
    filter: SearchFilterType,
    rules: SearchContentRules,
): SearchPage {
    // Pure YT Music / hide-videos removes videos from All/Songs/etc., while the explicit
    // Videos filter tab still displays videos.
    val effectiveRules = if (filter == SearchFilterType.VIDEOS && rules.hideVideos) {
        rules.copy(hideVideos = false)
    } else {
        rules
    }

    fun keep(item: YTItem) = effectiveRules.allows(item) && item.matchesFilter(filter)

    // Shelves that still have items survive; a shelf emptied by the rules simply disappears.
    val filteredSections = sections.mapNotNull { section ->
        val kept = section.items.filter(::keep)
        if (kept.isEmpty()) null else SearchSection(section.title, kept)
    }
    // A video "Top result" must not survive when the user hides videos, and a "Top result" of a
    // different kind (an artist card on the Songs tab) is dropped too.
    val filteredFeatured = featured?.takeIf(::keep)

    // The flat list is filtered item-by-item, so a page made only of items is never blanked.
    val ordered = buildList {
        filteredFeatured?.let(::add)
        addAll(items.filter(::keep))
        filteredSections.forEach { addAll(it.items) }
    }.distinctBy { "${it::class.simpleName}:${it.id}" }

    return copy(
        sections = filteredSections,
        items = ordered,
        featured = filteredFeatured,
    )
}

/** Which item kinds belong to a filter tab. Songs and videos are the same item type. */
internal fun YTItem.matchesFilter(filter: SearchFilterType): Boolean = when (filter) {
    SearchFilterType.ALL -> true
    SearchFilterType.SONGS, SearchFilterType.VIDEOS -> this is SongItem
    SearchFilterType.ALBUMS -> this is AlbumItem
    SearchFilterType.ARTISTS -> this is ArtistItem
    SearchFilterType.PLAYLISTS -> this is PlaylistItem
}
