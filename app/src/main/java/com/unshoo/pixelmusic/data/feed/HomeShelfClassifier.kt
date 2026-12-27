package com.unshoo.pixelmusic.data.feed

import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage

/**
 * Classifies YouTube Music `FEmusic_home` shelves by what the backend actually sends, not by
 * their English titles.
 *
 * InnerTube requests carry `hl` = the user's app language, so shelf titles come back localized
 * ("Selección rápida", "Schnellauswahl", "クイック ピック", ...). The previous `title.contains("quick
 * pick")` matching silently failed for every non-English user: quick picks fell back to "every song
 * on the page", new releases and albums-for-you were empty, and music-video shelves leaked into
 * audio shelves. Structural signals are locale-independent:
 *
 *  - Quick picks is the list-style carousel (musicResponsiveListItemRenderer items) of songs.
 *  - New releases links its "more" button to the `FEmusic_new_releases*` browse page.
 *  - Listen again carries the user's avatar/name as the header strapline.
 *  - Video shelves are made of songs whose musicVideoType is not ATV (audio track).
 *  - Mix shelves are auto-generated `RD…` radio playlists.
 *
 * English keywords remain only as a last-resort tie breaker.
 */
object HomeShelfClassifier {

    enum class Kind {
        QUICK_PICKS,
        SPEED_DIAL,
        LISTEN_AGAIN,
        NEW_RELEASES,
        ALBUMS,
        MIXES,
        MUSIC_VIDEOS,
        ARTISTS,
        DAILY_DISCOVER,
        TRENDING,
        OTHER,
    }

    private const val MAJORITY = 0.6

    private fun isNonArtistDiscoveryShelf(title: String, label: String): Boolean {
        val combined = "$title $label"
        return combined.contains("recap") ||
            combined.contains("daily discover") ||
            combined.contains("from your library") ||
            combined.contains("your library") ||
            combined.contains("listen again") ||
            combined.contains("mixed for you") ||
            combined.contains("mixes for you") ||
            combined.contains("speed dial") ||
            combined.contains("quick pick") ||
            combined.contains("new release") ||
            combined.contains("community") ||
            combined.contains("music video") ||
            combined.contains("trending") ||
            combined.contains("chart")
    }

    /** True for YouTube Music "Similar to {artist}" / artist-discovery shelves (never Recap/personal shelves). */
    fun isSimilarToShelf(section: HomePage.Section): Boolean {
        val title = section.title.lowercase()
        val label = section.label?.lowercase().orEmpty()
        if (isNonArtistDiscoveryShelf(title, label)) return false
        return title.startsWith("similar to") ||
            label.contains("similar to") ||
            label.contains("more like") ||
            title.contains("fans also like") ||
            title.contains("fans might also like") ||
            label.contains("fans also like")
    }

    /**
     * True for YouTube Music "You might like {artist}" / artist-spotlight shelves (e.g. "Bayaan",
     * "tav", "Arjan Dhillon") that carry an artist's songs together with their albums/playlists,
     * or 2-6 songs all by the artist named in [HomePage.Section.title].
     */
    fun isArtistSpotlightShelf(section: HomePage.Section): Boolean {
        val items = section.items
        if (items.isEmpty() || section.isListShelf) return false
        val title = section.title.trim().lowercase()
        val label = section.label?.trim()?.lowercase().orEmpty()
        if (isNonArtistDiscoveryShelf(title, label) || isSimilarToShelf(section)) return false
        if (items.any { it is ArtistItem }) return false

        val hasUcHeader = section.endpoint?.browseId?.startsWith("UC") == true
        if (hasUcHeader) return true

        val songs = items.filterIsInstance<SongItem>()
        val hasAlbumsOrPlaylists = items.any { it is AlbumItem || it is PlaylistItem }
        val isMixedReleases = songs.isNotEmpty() && hasAlbumsOrPlaylists && label.isEmpty()
        if (isMixedReleases) return true

        if (songs.size in 1..6 && songs.size == items.size) {
            val allByHeaderArtist = songs.all { song ->
                song.artists.any { it.name.trim().equals(title, ignoreCase = true) }
            }
            if (allByHeaderArtist) return true
        }

        return false
    }

    fun classify(section: HomePage.Section): Kind {
        val items = section.items
        if (items.isEmpty()) return Kind.OTHER
        val title = section.title.lowercase()
        val label = section.label?.lowercase().orEmpty()
        val moreBrowseId = section.endpoint?.browseId.orEmpty()

        // 1. Explicit backend destinations (locale independent).
        if (moreBrowseId.startsWith("FEmusic_new_releases")) return Kind.NEW_RELEASES
        if (moreBrowseId.startsWith("FEmusic_charts") || moreBrowseId.startsWith("FEmusic_trending")) {
            return Kind.TRENDING
        }

        val total = items.size.toDouble()
        val songs = items.filterIsInstance<SongItem>()
        val videoShare = songs.count { it.isMusicVideo } / total
        val songShare = songs.size / total
        val albumShare = items.count { it is AlbumItem } / total
        val playlistItems = items.filterIsInstance<PlaylistItem>()
        val mixShare = playlistItems.count { isRadioMixId(it.id) } / total
        val artistShare = items.count { it is ArtistItem } / total

        // 2. Title/strapline keywords checked before structural heuristics where structure overlaps.
        if (hasSpeedDialKeyword(title) || hasSpeedDialKeyword(label)) return Kind.SPEED_DIAL
        if (title.contains("daily discover")) return Kind.DAILY_DISCOVER
        if (hasNewReleaseKeyword(title) && videoShare < MAJORITY) return Kind.NEW_RELEASES

        // 3. Structural classification.
        if (videoShare >= MAJORITY) return Kind.MUSIC_VIDEOS
        if (section.isListShelf && songShare >= MAJORITY) {
            return if (title.contains("trending") || title.contains("top ") || title.contains("chart")) {
                Kind.TRENDING
            } else {
                Kind.QUICK_PICKS
            }
        }
        // Mixed discovery shelves like "Similar to {artist}" put "Similar to" in the strapline
        // (section.label) and may carry playlists/albums alongside or without ArtistItems; keep
        // them as OTHER so they are never swallowed into ALBUMS (hidden by otherSections) or
        // forced into a single-type rail.
        if (isSimilarToShelf(section) || isArtistSpotlightShelf(section) || (artistShare > 0.0 && artistShare < 1.0 && (albumShare > 0.0 || playlistItems.isNotEmpty()))) {
            return Kind.OTHER
        }
        // "Listen again" puts the signed-in user's avatar + name in the header strapline.
        if (section.thumbnail != null && section.label != null && !section.isListShelf) return Kind.LISTEN_AGAIN
        if (mixShare >= MAJORITY) return Kind.MIXES
        if (albumShare >= MAJORITY) return Kind.ALBUMS
        if (artistShare >= MAJORITY) return Kind.ARTISTS

        // 4. English fallbacks for responses that lack the structural markers above.
        return when {
            title.contains("quick pick") -> Kind.QUICK_PICKS
            title.contains("listen again") -> Kind.LISTEN_AGAIN
            title.contains("video") -> Kind.MUSIC_VIDEOS
            title.contains("mix") -> Kind.MIXES
            title.contains("album") -> Kind.ALBUMS
            title.contains("trending") -> Kind.TRENDING
            else -> Kind.OTHER
        }
    }

    /** Pairs every section with its kind in one pass so callers do not re-classify. */
    fun classifyAll(sections: List<HomePage.Section>): List<Pair<HomePage.Section, Kind>> {
        val classified = sections.map { it to classify(it) }
        // Only the FIRST list-style song shelf is Quick picks; later ones are ordinary song shelves.
        var seenQuickPicks = false
        return classified.map { (section, kind) ->
            if (kind == Kind.QUICK_PICKS) {
                if (seenQuickPicks) section to Kind.OTHER else {
                    seenQuickPicks = true
                    section to kind
                }
            } else section to kind
        }
    }

    fun isRadioMixId(id: String): Boolean =
        id.startsWith("RDTMAK") || id.startsWith("RDAMPL") || id.startsWith("RDCLAK") ||
            id.startsWith("RDAT") || id.startsWith("RDEM") || id.startsWith("RDMM")

    private fun hasSpeedDialKeyword(text: String): Boolean =
        text.contains("speed dial") || text.contains("speeddial") ||
            text.contains("marcación rápida") || text.contains("kurzwahl") ||
            text.contains("numérotation rapide") || text.contains("discagem rápida") ||
            text.contains("スピード ダイヤル")

    private fun hasNewReleaseKeyword(title: String): Boolean =
        title.contains("new release") || title.contains("new album") || title.contains("latest release") ||
            title.contains("recent release") || title.contains("release radar") || title.contains("released") ||
            title.contains("new for you") || title.contains("novedades") || title.contains("nouveautés") ||
            title.contains("veröffentlichungen") || title.contains("lançamentos")
}
