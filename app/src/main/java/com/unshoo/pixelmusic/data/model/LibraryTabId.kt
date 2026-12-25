package com.unshoo.pixelmusic.data.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.unshoo.pixelmusic.R

@Immutable
enum class LibraryTabId(
    val storageKey: String,
    val title: String,
    val defaultSort: SortOption,
    @StringRes val titleRes: Int
) {
    SONGS("SONGS", "SONGS", SortOption.SongTitleAZ, R.string.tab_songs),
    ALBUMS("ALBUMS", "ALBUMS", SortOption.AlbumTitleAZ, R.string.tab_albums),
    ARTISTS("ARTIST", "ARTIST", SortOption.ArtistNameAZ, R.string.tab_artists),
    PLAYLISTS("PLAYLISTS", "PLAYLISTS", SortOption.PlaylistNameAZ, R.string.tab_playlists),
    FOLDERS("FOLDERS", "FOLDERS", SortOption.FolderNameAZ, R.string.tab_folders),
    LIKED("LIKED", "LIKED", SortOption.LikedSongDateLiked, R.string.tab_liked),
    CACHED("CACHED", "CACHED", SortOption.SongDefaultOrder, R.string.library_tab_cached),
    DOWNLOADS("DOWNLOADS", "DOWNLOADS", SortOption.SongDefaultOrder, R.string.cloud_downloads_title);

    companion object {
        val defaultKeys: List<String> = entries.map { it.storageKey }

        fun fromStorageKey(key: String): LibraryTabId =
            entries.firstOrNull { it.storageKey == key } ?: SONGS
    }
}

fun String.toLibraryTabIdOrNull(): LibraryTabId? =
    LibraryTabId.entries.firstOrNull { it.storageKey == this }