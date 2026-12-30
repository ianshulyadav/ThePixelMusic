package com.unshoo.pixelmusic.presentation.navigation

import androidx.compose.runtime.Immutable


@Immutable
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Explore : Screen("explore")
    object Settings : Screen("settings")
    object Accounts : Screen("settings_accounts")
    object SettingsCategory : Screen("settings_category/{categoryId}?highlight={highlight}") {
        fun createRoute(categoryId: String, highlight: String? = null): String =
            if (highlight.isNullOrBlank()) "settings_category/$categoryId"
            else "settings_category/$categoryId?highlight=${android.net.Uri.encode(highlight)}"
    }
    object PlayerLayoutStyle : Screen("player_layout_settings")
    object NavBarStyle : Screen("nav_bar_style_settings")
    object PaletteStyle : Screen("palette_style_settings")
    object Experimental : Screen("experimental_settings")
    object NavBarCrRad : Screen("nav_bar_corner_radius")
    object PlaylistDetail : Screen("playlist_detail/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist_detail/$playlistId"
    }
    object FeedPlaylistDetail : Screen("feed_playlist_detail/{playlistId}?browseId={browseId}&browseParams={browseParams}") {
        fun createRoute(playlistId: String, browseId: String? = null, browseParams: String? = null): String {
            val path = "feed_playlist_detail/${java.net.URLEncoder.encode(playlistId, "UTF-8")}"
            val query = listOfNotNull(
                browseId?.let { "browseId=${android.net.Uri.encode(it)}" },
                browseParams?.let { "browseParams=${android.net.Uri.encode(it)}" }
            ).joinToString("&")
            return if (query.isEmpty()) path else "$path?$query"
        }
    }

    object PodcastHome : Screen("podcast_home")
    object PodcastSearch : Screen("podcast_search?query={query}") {
        fun createRoute(query: String? = null) =
            if (query.isNullOrBlank()) "podcast_search" else "podcast_search?query=${android.net.Uri.encode(query)}"
    }
    object PodcastCategory : Screen("podcast_category/{title}") {
        fun createRoute(title: String) = "podcast_category/${android.net.Uri.encode(title)}"
    }
    object PodcastShow : Screen("podcast_show/{browseId}") {
        fun createRoute(browseId: String) = "podcast_show/${android.net.Uri.encode(browseId)}"
    }

    object SmartMix : Screen("smart_mix")

    object  DailyMixScreen : Screen("daily_mix")
    object RecentlyPlayed : Screen("recently_played")
    object QuickPicksAll : Screen("quick_picks_all")
    object Stats : Screen("stats")
    object ListeningInsights : Screen("listening_insights")
    object MostListened : Screen("most_listened?kind={kind}&range={range}") {
        fun createRoute(kind: Int, range: String) = "most_listened?kind=$kind&range=$range"
    }
    /** An album or artist from Most listened, showing only the songs played from it. */
    object ListenedCollection : Screen("listened_collection?artist={artist}&title={title}&subtitle={subtitle}&image={image}&avatar={avatar}&ids={ids}") {
        fun createRoute(
            isArtist: Boolean,
            title: String,
            subtitle: String?,
            image: String?,
            avatar: String?,
            songIds: List<String>
        ): String {
            fun enc(value: String?) = android.net.Uri.encode(value.orEmpty())
            return "listened_collection?artist=$isArtist&title=${enc(title)}&subtitle=${enc(subtitle)}" +
                "&image=${enc(image)}&avatar=${enc(avatar)}&ids=${enc(songIds.joinToString(","))}"
        }
    }
    object Wrapped : Screen("wrapped")
    object WrappedHub : Screen("wrapped_hub")
    object DJSpace : Screen("dj_space")
    // La ruta base es "album_detail". La ruta completa con el argumento se define en AppNavigation.
    object AlbumDetail : Screen("album_detail/{albumId}?editions={editions}") {
        fun createRoute(id: Long, editions: String) =
            if (editions.isEmpty()) createRoute(id) else "album_detail/$id?editions=${android.net.Uri.encode(editions)}"
        fun createRoute(albumId: Long) = "album_detail/$albumId"
        fun createRoute(albumId: String) = "album_detail/$albumId"
    }

    object ArtistDetail : Screen("artist_detail/{artistId}") {
        fun createRoute(artistId: Long) = "artist_detail/$artistId"
        fun createRoute(artistId: String) = "artist_detail/$artistId"
    }

    object ArtistAlbumsAll : Screen("artist_albums_all/{artistId}/{type}") {
        fun createRoute(artistId: String, type: String) = "artist_albums_all/$artistId/$type"
    }
    
    object ArtistSongsAll : Screen("artist_songs_all/{artistId}") {
        fun createRoute(artistId: String) = "artist_songs_all/$artistId"
    }

    object EditTransition : Screen("edit_transition?playlistId={playlistId}") {
        fun createRoute(playlistId: String?) =
            if (playlistId != null) "edit_transition?playlistId=$playlistId" else "edit_transition"
    }

    object About : Screen("about")
    object Licenses : Screen("licenses")
    object EasterEgg : Screen("easter_egg")
    object BlurSettings : Screen("blur_settings")
    object CustomizeHome : Screen("customize_home")
    object WidgetStudio : Screen("widget_studio")
    object WidgetEditor : Screen("widget_editor?widgetStyle={widgetStyle}") {
        fun createRoute(widgetStyle: String = "Deck"): String =
            "widget_editor?widgetStyle=${android.net.Uri.encode(widgetStyle)}"
    }
    object ArtistSettings : Screen("artist_settings")
    object DelimiterConfig : Screen("delimiter_config")
    object WordDelimiterConfig : Screen("word_delimiter_config")
    object FilterKeywordsConfig : Screen("filter_keywords_config")
    object Equalizer : Screen("equalizer")
    object DeviceCapabilities : Screen("device_capabilities")
    object YoutubeAuth : Screen("youtube_auth")
    object SpotifyAuth : Screen("spotify_auth")

    // Lossless sources (ArchiveTune port) — provider sign-in WebViews
    object TidalLogin : Screen("lossless_tidal_login")
    object DeezerLogin : Screen("lossless_deezer_login")
    object QobuzLogin : Screen("lossless_qobuz_login")
    object CloudDownloads : Screen("cloud_downloads")
    object SmartStorage : Screen("smart_storage")

}
