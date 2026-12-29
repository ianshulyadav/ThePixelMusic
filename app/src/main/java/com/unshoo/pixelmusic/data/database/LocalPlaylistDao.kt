package com.unshoo.pixelmusic.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalPlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY last_modified DESC")
    fun observePlaylistsWithSongs(): Flow<List<PlaylistWithSongsEntity>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistWithSongs(playlistId: String): Flow<PlaylistWithSongsEntity?>

    @Query("SELECT * FROM playlist_songs WHERE playlist_id = :playlistId ORDER BY sort_order ASC")
    fun observePlaylistSongs(playlistId: String): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): PlaylistEntity?

    @Query("SELECT song_id FROM playlist_songs WHERE playlist_id = :playlistId ORDER BY sort_order ASC")
    suspend fun getSongIdsForPlaylist(playlistId: String): List<String>

    @Query("SELECT COUNT(*) FROM playlists")
    suspend fun getPlaylistCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: PlaylistEntity)

    @Update
    suspend fun updatePlaylist(entity: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistSongs(entities: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId")
    suspend fun clearPlaylistSongs(playlistId: String)

    @Query("DELETE FROM playlist_songs")
    suspend fun clearAllPlaylistSongs()

    @Query("DELETE FROM playlists")
    suspend fun clearAllPlaylists()

    @Transaction
    suspend fun replacePlaylistSongs(playlistId: String, songIds: List<String>) {
        clearPlaylistSongs(playlistId)
        if (songIds.isEmpty()) return
        val rows = songIds.mapIndexed { index, songId ->
            PlaylistSongEntity(
                playlistId = playlistId,
                songId = songId,
                sortOrder = index
            )
        }
        upsertPlaylistSongs(rows)
    }

    @Transaction
    suspend fun addMissingSpotifyPlaylists(playlists: List<PlaylistEntity>) {
        for (playlist in playlists) {
            if (getPlaylistById(playlist.id) == null) upsertPlaylist(playlist)
        }
    }

    // Only extend a matching prefix. A partial refresh must never truncate a saved playlist.
    @Transaction
    suspend fun extendSpotifyImport(id: String, ids: List<String>) {
        if (getPlaylistById(id)?.source != "SPOTIFY") return
        val previous = getSongIdsForPlaylist(id)
        if (ids.size <= previous.size || ids.take(previous.size) != previous) return
        upsertPlaylistSongs(ids.drop(previous.size).mapIndexed { index, songId ->
            PlaylistSongEntity(playlistId = id, songId = songId, sortOrder = previous.size + index)
        })
    }

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM playlist_songs WHERE playlist_id = :id")
    suspend fun nextPlaylistPosition(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissingPlaylistSongs(entities: List<PlaylistSongEntity>)

    /** Account sync is additive. Keep existing edits, ordering and covers even on partial reads. */
    @Transaction
    suspend fun appendSpotifySongs(id: String, ids: List<String>) {
        if (ids.isEmpty() || getPlaylistById(id)?.source != "SPOTIFY") return
        val start = nextPlaylistPosition(id)
        insertMissingPlaylistSongs(ids.distinct().mapIndexed { index, songId ->
            PlaylistSongEntity(playlistId = id, songId = songId, sortOrder = start + index)
        })
    }

    @Transaction
    suspend fun saveSpotifyImport(
        entity: PlaylistEntity, songIds: List<String>, unmatched: Int, librarySync: Boolean = false
    ) {
        require(songIds.isNotEmpty() || (librarySync && unmatched == 0))
        val existing = getPlaylistById(entity.id)
        if (existing == null) {
            upsertPlaylist(entity)
        } else {
            val previous = getSongIdsForPlaylist(entity.id)
            check(previous.isEmpty() || (unmatched == 0 && (librarySync || songIds.size >= previous.size)) ||
                (librarySync && songIds.take(previous.size) == previous)) {
                "Matched ${songIds.size} unique songs. Existing playlist kept because this import was incomplete or smaller."
            }
            updatePlaylist(existing.copy(lastModified = entity.lastModified))
        }
        replacePlaylistSongs(entity.id, songIds)
    }

    @Transaction
    suspend fun replaceAllPlaylistsTransactional(playlists: List<Pair<PlaylistEntity, List<String>>>) {
        clearAllPlaylistSongs()
        clearAllPlaylists()
        playlists.forEach { (entity, songIds) ->
            upsertPlaylist(entity)
            replacePlaylistSongs(entity.id, songIds)
        }
    }
}
