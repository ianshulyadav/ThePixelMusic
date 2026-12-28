package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import android.net.Uri
import com.unshoo.pixelmusic.data.lossless.cache.LosslessFileCache
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.storage.AutoSongCache
import com.unshoo.pixelmusic.data.storage.StreamCacheManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import com.unshoo.pixelmusic.data.model.SortOption
import com.unshoo.pixelmusic.data.model.StorageFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryStateHolder: LibraryStateHolder,
    private val streamCacheManager: StreamCacheManager,
    private val musicRepository: MusicRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val songsPagingFlow = libraryStateHolder.songsPagingFlow.cachedIn(viewModelScope)

    val albumsPagingFlow = libraryStateHolder.albumsPagingFlow.cachedIn(viewModelScope)

    val artistsPagingFlow = libraryStateHolder.artistsPagingFlow.cachedIn(viewModelScope)

    val favoritesPagingFlow = libraryStateHolder.favoritesPagingFlow.cachedIn(viewModelScope)

    fun sourceFavorites(source: String, sort: SortOption, spotifyIds: List<String>): Flow<List<Song>> {
        if (source == "SPOTIFY") {
            return musicRepository.getSongsByIds(spotifyIds).map { songs ->
                when (sort) {
                    SortOption.LikedSongTitleAZ -> songs.sortedBy { it.title.lowercase() }
                    SortOption.LikedSongTitleZA -> songs.sortedByDescending { it.title.lowercase() }
                    SortOption.LikedSongArtist -> songs.sortedBy { it.artist.lowercase() }
                    SortOption.LikedSongArtistDesc -> songs.sortedByDescending { it.artist.lowercase() }
                    SortOption.LikedSongAlbum -> songs.sortedBy { it.album.lowercase() }
                    SortOption.LikedSongAlbumDesc -> songs.sortedByDescending { it.album.lowercase() }
                    SortOption.LikedSongDateLikedAsc -> songs.reversed()
                    else -> songs
                }
            }.flowOn(Dispatchers.Default)
        }
        val filter = if (source == "YOUTUBE") StorageFilter.YOUTUBE else StorageFilter.LOCAL
        return musicRepository.getFavoriteSongCountFlow(filter).map {
            musicRepository.getFavoriteSongsPage(Int.MAX_VALUE, 0, sort, filter)
                .filter { if (source == "YOUTUBE") it.isYouTube else it.isLocal }
        }.flowOn(Dispatchers.IO)
    }

    val favoriteSongCountFlow = libraryStateHolder.favoriteSongCountFlow

    val isLoadingLibrary = libraryStateHolder.isLoadingLibrary
    val showAlbumsForYou = libraryStateHolder.showAlbumsForYou
    val isYouTubeAlbumSessionActive = libraryStateHolder.isYouTubeAlbumSessionActive
    val recommendedAlbums = libraryStateHolder.recommendedAlbums

    suspend fun loadCachedSongs(): List<Song> = withContext(Dispatchers.IO) {
        val cachedFiles = (AutoSongCache.completeFiles(AutoSongCache.directory(context)) +
            LosslessFileCache.listCompleteFiles(context))
            .sortedByDescending { it.lastModified() }
            .distinctBy { it.nameWithoutExtension }
            .associateBy { it.nameWithoutExtension }
        val trackKeys = (cachedFiles.keys + streamCacheManager.getCachedTrackKeys()).distinct()
        val songIds = trackKeys.mapNotNull { key ->
            when {
                key.length == 11 && key.all { it.isLetterOrDigit() || it == '-' || it == '_' } ->
                    "youtube_$key"
                key.toLongOrNull() != null -> key
                else -> null
            }
        }
        musicRepository.getSongsByIdsOnce(songIds).distinctBy { it.id }.map { song ->
            val file = cachedFiles[song.youtubeId ?: LosslessFileCache.cleanKey(song.id)]
            if (file == null) song else song.copy(
                path = file.absolutePath,
                contentUriString = Uri.fromFile(file).toString()
            )
        }
    }

    fun refreshAlbumRecommendations() = libraryStateHolder.refreshAlbumRecommendations()

    fun setShowAlbumsForYou(enabled: Boolean) {
        viewModelScope.launch { libraryStateHolder.setShowAlbumsForYou(enabled) }
    }
}
