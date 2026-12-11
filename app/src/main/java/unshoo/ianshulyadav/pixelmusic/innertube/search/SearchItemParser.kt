/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import unshoo.ianshulyadav.pixelmusic.innertube.models.Album
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumReleaseType
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.oddElements
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicShelfRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.Run
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.splitBySeparator
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PageHelper
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseTime

/**
 * Type labels YouTube Music writes as the first run of the second flex column:
 * "Song", "Video", "Album", "Single", "EP", "Artist", "Playlist", "Profile", "Episode", "Podcast".
 *
 * Rows must be classified from this label — **not** from the presence/absence of a
 * `navigationEndpoint`. Song rows have `navigationEndpoint == null` while profile/podcast rows
 * have a browse endpoint, so the old check (`navigationEndpoint == null -> isSong`) turned
 * unrelated rows into bogus songs and dropped real ones.
 */
internal object SearchRowType {
    const val SONG = "song"
    const val VIDEO = "video"
    const val ALBUM = "album"
    const val SINGLE = "single"
    const val EP = "ep"
    const val ARTIST = "artist"
    const val PROFILE = "profile"
    const val PLAYLIST = "playlist"
    const val EPISODE = "episode"
    const val PODCAST = "podcast"
    const val CHART = "chart"
    const val UNKNOWN = ""

    private val albumFamily = setOf(ALBUM, SINGLE, EP)
    private val known = setOf(
        SONG, "songs", VIDEO, "videos",
        ALBUM, "albums", SINGLE, "singles", EP, "eps",
        ARTIST, "artists", PROFILE, "profiles",
        PLAYLIST, "playlists", EPISODE, "episodes",
        PODCAST, "podcasts", CHART, "charts",
    )

    fun isAlbumLike(type: String): Boolean = type in albumFamily
    fun isSongLike(type: String): Boolean = type == SONG || type == VIDEO

    /** Normalised label, or [UNKNOWN] when the row carries no recognisable type. */
    fun of(rawLabel: String?): String {
        val label = rawLabel?.trim()?.lowercase(java.util.Locale.ROOT) ?: return UNKNOWN
        if (label !in known) return UNKNOWN
        return when (label) {
            "songs" -> SONG
            "videos" -> VIDEO
            "albums" -> ALBUM
            "singles" -> SINGLE
            "eps" -> EP
            "artists" -> ARTIST
            "profiles" -> PROFILE
            "playlists" -> PLAYLIST
            "episodes" -> EPISODE
            "podcasts" -> PODCAST
            "charts" -> CHART
            else -> label
        }
    }
}

internal object SearchItemParser {

    private const val SEPARATOR = "\u2022"
    private val FEATURING_REGEX = Regex(
        "[(\\[]\\s*(?:featuring|feat\\.?|ft\\.?|with|prod\\.?)\\s+([^)\\]]+)[)\\]]",
        RegexOption.IGNORE_CASE,
    )
    private val FEATURING_SPLIT = Regex("\\s*(?:,|&|/|x|×|and)\\s*", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- shelf level

    fun sectionTitle(shelf: MusicShelfRenderer): String? =
        shelf.title?.runs?.joinToString(separator = "") { it.text }?.trim()?.takeIf { it.isNotBlank() }

    fun continuationTokens(shelf: MusicShelfRenderer): List<String> =
        shelf.continuations.orEmpty()
            .mapNotNull { it.nextContinuationData?.continuation?.takeIf(String::isNotBlank) }

    fun shelfItems(shelf: MusicShelfRenderer): List<YTItem> =
        shelf.contents.orEmpty()
            .mapNotNull { it.musicResponsiveListItemRenderer }
            .mapNotNull { toYTItem(it) }
            .distinctBy { "${it::class.simpleName}:${it.id}" }

    // ---------------------------------------------------------------- row level

    /**
     * Parses one `musicResponsiveListItemRenderer`. Returns `null` when the row has no usable id
     * or is a non-music row (podcast / episode / profile / chart), which are intentionally dropped.
     *
     * Row kind is decided by the **type label** YouTube puts in the metadata ("Song", "Video",
     * "Album", "Single", "EP", "Artist", "Playlist"), not by the presence of an endpoint. Rows on
     * the ranked All tab carry no `navigationEndpoint` at all, which is why the old
     * `renderer.isSong` heuristic classified everything as a song.
     */
    fun toYTItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        val title = titleOf(renderer) ?: return null
        val thumbnail = renderer.thumbnail?.getThumbnailUrl()

        // Raw metadata groups, separator runs kept, e.g. ["Song"], ["Arijit Singh"], ["3:56"].
        val groups = renderer.flexColumns
            .drop(1)
            .flatMap { it.musicResponsiveListItemFlexColumnRenderer.text?.runs?.splitBySeparator().orEmpty() }

        val rowType = SearchRowType.of(PageHelper.searchRowTypeLabel(renderer))
        val watch = watchEndpoint(renderer)
        val browseId = renderer.navigationEndpoint?.browseEndpoint?.browseId?.takeIf { it.isNotBlank() }
        val videoId = renderer.playlistItemData?.videoId?.takeIf { it.isNotBlank() }
            ?: watch?.videoId?.takeIf { it.isNotBlank() }
        val isVideoRow = rowType == SearchRowType.VIDEO ||
            isMusicVideoType(watch) ||
            com.unshoo.pixelmusic.utils.ContentFilterUtils.isVideoTitle(title)

        return when (rowType) {
            SearchRowType.SONG, SearchRowType.VIDEO -> {
                if (videoId == null) null else SongItem(
                    id = videoId,
                    title = title,
                    artists = artists(renderer, groups, title),
                    album = PageHelper.extractAlbum(renderer) ?: albumFromGroups(groups),
                    duration = durationOf(groups),
                    thumbnail = thumbnail.orEmpty(),
                    explicit = renderer.isExplicit,
                    endpoint = watch ?: WatchEndpoint(videoId = videoId),
                    isVideo = isVideoRow,
                )
            }

            SearchRowType.ARTIST -> {
                if (browseId == null) null else ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnail,
                    channelId = browseId,
                    playEndpoint = watch,
                    shuffleEndpoint = menuEndpoint(renderer, "MUSIC_SHUFFLE"),
                    radioEndpoint = menuEndpoint(renderer, "MIX"),
                    subscriberCountText = groups.joinToString(" ") { group ->
                        group.joinToString(separator = "") { it.text }
                    }.trim().takeIf { it.isNotBlank() },
                )
            }

            SearchRowType.ALBUM, SearchRowType.SINGLE, SearchRowType.EP -> {
                if (browseId == null) null else AlbumItem(
                    browseId = browseId,
                    playlistId = watch?.playlistId?.takeIf { it.isNotBlank() } ?: browseId,
                    title = title,
                    artists = artistsOrNull(groups),
                    year = yearOf(groups),
                    thumbnail = thumbnail.orEmpty(),
                    explicit = renderer.isExplicit,
                    releaseType = AlbumReleaseType.fromLabel(rowType),
                )
            }

            SearchRowType.PLAYLIST -> {
                val playlistId = (browseId ?: watch?.playlistId)
                    ?.removePrefix("VL")
                    ?.takeIf { it.isNotBlank() }
                if (playlistId == null) null else PlaylistItem(
                    id = playlistId,
                    title = title,
                    author = authorOf(groups),
                    songCountText = PageHelper.extractPlaylistSongCountTextFromGroups(groups),
                    thumbnail = thumbnail,
                    playEndpoint = watch,
                    shuffleEndpoint = menuEndpoint(renderer, "MUSIC_SHUFFLE"),
                    radioEndpoint = menuEndpoint(renderer, "MIX"),
                )
            }

            // Type label missing: fall back to the ids, never to "no navigationEndpoint".
            SearchRowType.UNKNOWN -> when {
                videoId != null -> SongItem(
                    id = videoId,
                    title = title,
                    artists = artists(renderer, groups, title),
                    album = PageHelper.extractAlbum(renderer) ?: albumFromGroups(groups),
                    duration = durationOf(groups),
                    thumbnail = thumbnail.orEmpty(),
                    explicit = renderer.isExplicit,
                    endpoint = watch ?: WatchEndpoint(videoId = videoId),
                    isVideo = isVideoRow,
                )
                browseId == null -> null
                browseId.startsWith("UC") -> ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnail,
                    channelId = browseId,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
                browseId.startsWith("MPRE") -> AlbumItem(
                    browseId = browseId,
                    playlistId = watch?.playlistId ?: browseId,
                    title = title,
                    artists = artistsOrNull(groups),
                    year = yearOf(groups),
                    thumbnail = thumbnail.orEmpty(),
                    explicit = renderer.isExplicit,
                )
                else -> PlaylistItem(
                    id = browseId.removePrefix("VL"),
                    title = title,
                    author = authorOf(groups),
                    songCountText = PageHelper.extractPlaylistSongCountTextFromGroups(groups),
                    thumbnail = thumbnail,
                    playEndpoint = watch,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
            }

            // Podcasts, episodes, profiles, charts: not music, dropped on purpose.
            else -> null
        }
    }

    // ---------------------------------------------------------------- helpers

    /** A music video type other than "audio track" means the row is a video. */
    private fun isMusicVideoType(watch: WatchEndpoint?): Boolean {
        val type = watch?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
            ?: return false
        return type.isNotBlank() &&
            type != WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.MUSIC_VIDEO_TYPE_ATV
    }

    private fun titleOf(renderer: MusicResponsiveListItemRenderer): String? =
        renderer.flexColumns
            .firstOrNull()
            ?.musicResponsiveListItemFlexColumnRenderer
            ?.text
            ?.runs
            ?.joinToString(separator = "") { it.text }
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun artists(
        renderer: MusicResponsiveListItemRenderer,
        groups: List<List<Run>>,
        title: String,
    ): List<Artist> {
        PageHelper.extractArtists(renderer, title).takeIf { it.isNotEmpty() }?.let { return it }
        artistsOrNull(groups)?.let { return it }
        return featuredArtists(title).map { Artist(name = it, id = null) }
    }

    /** `(feat. X)`, `[ft. X]`, `(with X)` inside the title — last resort when metadata has none. */
    private fun featuredArtists(title: String): List<String> =
        FEATURING_REGEX.findAll(title)
            .flatMap { match -> match.groupValues[1].split(FEATURING_SPLIT) }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

    /** Every artist run in the metadata area, preferring groups that carry artist endpoints. */
    private fun artistsOrNull(groups: List<List<Run>>): List<Artist>? {
        val endpointGroups = groups.filter { group -> group.any { PageHelper.isArtistEndpoint(it) } }
        val sourceGroups = endpointGroups.ifEmpty { groups }
        if (endpointGroups.isEmpty()) return null
        val names = sourceGroups
            .flatMap { it.oddElements() }
            .mapNotNull { run ->
                val name = run.text.trim()
                name.takeIf {
                    it.isNotBlank() && it != SEPARATOR && it != "&" && it != "," &&
                        !PageHelper.isNonAlbumMetadata(it) && !PageHelper.isMediaTypeMarker(it)
                }?.let { Artist(name = it, id = run.navigationEndpoint?.browseEndpoint?.browseId) }
            }
            .distinctBy { it.name }
        return names.takeIf { it.isNotEmpty() }
    }

    private fun albumFromGroups(groups: List<List<Run>>): Album? {
        for (group in groups) {
            val text = group.joinToString(separator = "") { it.text }.trim()
            if (text.isBlank() || text == SEPARATOR) continue
            if (PageHelper.isNonAlbumMetadata(text) || PageHelper.isMediaTypeMarker(text)) continue
            if (text.toIntOrNull() != null) continue
            if (group.any { PageHelper.isAlbumEndpoint(it) }) {
                return Album(
                    name = text,
                    id = group.firstNotNullOfOrNull { it.navigationEndpoint?.browseEndpoint?.browseId },
                )
            }
        }
        return null
    }

    /** Playlists render "Playlist • <owner> • 50 songs": the owner is the second metadata group. */
    private fun authorOf(groups: List<List<Run>>): Artist? {
        val ownerGroup = groups.getOrNull(1) ?: return null
        val text = ownerGroup.joinToString(separator = "") { it.text }.trim()
        if (text.isBlank() || PageHelper.isNonAlbumMetadata(text) || PageHelper.isMediaTypeMarker(text)) return null
        return Artist(
            name = text,
            id = ownerGroup.firstNotNullOfOrNull { it.navigationEndpoint?.browseEndpoint?.browseId },
        )
    }

    private fun durationOf(groups: List<List<Run>>): Int? {
        for (group in groups.asReversed()) {
            for (run in group.asReversed()) {
                run.text.parseTime()?.let { return it }
            }
        }
        return null
    }

    private fun yearOf(groups: List<List<Run>>): Int? {
        for (group in groups.asReversed()) {
            for (run in group.asReversed()) {
                run.text.trim().toIntOrNull()?.takeIf { it in 1900..2100 }?.let { return it }
            }
        }
        return null
    }

    fun watchEndpoint(renderer: MusicResponsiveListItemRenderer): WatchEndpoint? =
        renderer.navigationEndpoint?.anyWatchEndpoint
            ?: renderer.overlay
                ?.musicItemThumbnailOverlayRenderer
                ?.content
                ?.musicPlayButtonRenderer
                ?.playNavigationEndpoint
                ?.anyWatchEndpoint

    private fun menuEndpoint(renderer: MusicResponsiveListItemRenderer, iconType: String): WatchEndpoint? =
        renderer.menu
            ?.menuRenderer
            ?.items
            ?.firstOrNull { it.menuNavigationItemRenderer?.icon?.iconType == iconType }
            ?.menuNavigationItemRenderer
            ?.navigationEndpoint
            ?.watchPlaylistEndpoint

    private val MusicResponsiveListItemRenderer.isExplicit: Boolean
        get() = badges?.any {
            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
        } == true
}
