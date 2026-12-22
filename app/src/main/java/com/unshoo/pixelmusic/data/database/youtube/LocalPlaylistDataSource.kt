package com.unshoo.pixelmusic.data.database.youtube

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.unshoo.pixelmusic.data.database.YouTubeLibraryTrack
import com.unshoo.pixelmusic.data.model.youtube.Playlist
import com.unshoo.pixelmusic.data.model.youtube.PlaylistInfo
import com.unshoo.pixelmusic.data.model.youtube.PlaylistSongCrossRef
import com.unshoo.pixelmusic.data.model.youtube.Song
import kotlinx.coroutines.flow.Flow

data class PlaylistSongCountRow(
    val playlistId: String,
    @ColumnInfo(name = "songCount") val songCount: Int
)

// The download pseudo-playlist can contain pending jobs. Radio, mixes, albums
// and liked shelves aren't regular playlists even when their songs are stored.
internal const val YOUTUBE_LIBRARY_TRACKS_QUERY = """
        SELECT 'youtube://' || videoId AS uri, MAX(isDownload) AS downloaded, MAX(location) AS download_path
        FROM (
            SELECT r.songId AS videoId, 0 AS isDownload, NULL AS location
            FROM PlaylistSongCrossRef r
            INNER JOIN (
                SELECT id, CASE WHEN id GLOB 'VL*' THEN substr(id, 3) ELSE id END AS cleanId
                FROM playlists
            ) p ON p.id = r.playlistId
            WHERE p.cleanId NOT IN ('', '_downloaded_', 'mixed_for_you_all', 'LM', 'liked_songs')
              AND p.cleanId NOT GLOB 'RD*'
              AND p.cleanId NOT GLOB 'OLAK*'
              AND p.cleanId NOT GLOB 'SE*'
            UNION ALL
            SELECT youtubeId AS videoId, 1 AS isDownload, audioFilePath AS location FROM songs
            WHERE audioFilePath NOT LIKE '%/cache/%'
              AND (audioFilePath LIKE '/%' OR audioFilePath LIKE 'file://%' OR audioFilePath LIKE 'content://%')
        )
        WHERE videoId != ''
        GROUP BY videoId
"""

@Dao
interface LocalPlaylistDataSource {
    @Query(YOUTUBE_LIBRARY_TRACKS_QUERY)
    fun observeLibraryTracks(): Flow<List<YouTubeLibraryTrack>>

    @Transaction
    @Query("SELECT * FROM playlists")
    suspend fun getAll(): List<Playlist>

    /**
     * Playlist rows only. [getAll] is a @Transaction + @Relation junction that hydrates every song of
     * every playlist; use this when only the playlist metadata is needed.
     */
    @Query("SELECT * FROM playlists")
    suspend fun getAllInfo(): List<PlaylistInfo>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistInfo(playlistId: String): PlaylistInfo?

    @Query("UPDATE playlists SET coverPath = :path WHERE id = :playlistId")
    suspend fun updateDownloadCover(playlistId: String, path: String)

    @Transaction
    @Query("SELECT * FROM playlists")
    fun observeAll(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists")
    fun observeAllPlaylistInfo(): Flow<List<PlaylistInfo>>

    @Query("SELECT COUNT(*) FROM PlaylistSongCrossRef WHERE playlistId = :playlistId")
    suspend fun getPlaylistSongCount(playlistId: String): Int

    @Query("SELECT playlistId, COUNT(songId) AS songCount FROM PlaylistSongCrossRef GROUP BY playlistId")
    fun observePlaylistSongCounts(): Flow<List<PlaylistSongCountRow>>

    @Query("SELECT * FROM PlaylistSongCrossRef ORDER BY playlistId, position ASC")
    fun observeAllPlaylistSongCrossRefs(): Flow<List<PlaylistSongCrossRef>>

    @Query("SELECT * FROM PlaylistSongCrossRef WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getCrossRefsForPlaylist(playlistId: String): List<PlaylistSongCrossRef>

    @Query("""
        SELECT ref.songId FROM PlaylistSongCrossRef AS ref
        INNER JOIN songs ON songs.youtubeId = ref.songId
        WHERE ref.playlistId = :playlistId ORDER BY ref.position
    """)
    suspend fun getOrderedSongIds(playlistId: String): List<String>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: String): Playlist?

    @Query(
        """
    SELECT DISTINCT songId
    FROM PlaylistSongCrossRef
    WHERE songId IN (:songIds)
"""
    )
    suspend fun getSongIdsWithPlaylist(songIds: List<String>): List<String>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylistById(playlistId: String): Flow<Playlist?>

    @Query("SELECT EXISTS(SELECT 1 FROM PlaylistSongCrossRef WHERE playlistId = :playlistId AND songId = :songId)")
    suspend fun isSongInPlaylist(playlistId: String, songId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM PlaylistSongCrossRef WHERE playlistId = :playlistId AND songId = :songId)")
    fun observeIsSongInPlaylist(playlistId: String, songId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRef(ref: PlaylistSongCrossRef)

    @Query("""
        INSERT INTO PlaylistSongCrossRef (playlistId, songId, position)
        SELECT :playlistId, :songId, COALESCE(
            (SELECT MAX(position) FROM PlaylistSongCrossRef WHERE playlistId = :playlistId), -1
        ) + 1
        WHERE NOT EXISTS (
            SELECT 1 FROM PlaylistSongCrossRef WHERE playlistId = :playlistId AND songId = :songId
        )
    """)
    suspend fun appendSongIfMissing(playlistId: String, songId: String)

    @Query("DELETE FROM PlaylistSongCrossRef WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun deleteCrossRef(playlistId: String, songId: String)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlistInfo: PlaylistInfo)

    // Playlist imports can carry catalog-only rows. Keep any existing offline file links.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNewSongs(songs: List<Song>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRefs(refs: List<PlaylistSongCrossRef>)

    @Transaction
    suspend fun insertPlaylistWithSongs(
        playlist: Playlist,
    ) {
        if (playlist.info.id == "_downloaded_") {
            insertPlaylist(playlist.info)
            val songs = playlist.songs
            insertNewSongs(songs)
            val refs = songs.mapIndexed { index, song -> PlaylistSongCrossRef(playlist.info.id, song.youtubeId, index) }
            insertCrossRefs(refs)
        } else {
            deleteCrossRefsByPlaylistId(playlist.info.id)
            insertPlaylist(playlist.info)
            val songs = playlist.songs
            insertNewSongs(songs)
            val refs = songs.mapIndexed { index, song -> PlaylistSongCrossRef(playlist.info.id, song.youtubeId, index) }
            insertCrossRefs(refs)
        }
    }

    @Transaction
    suspend fun insertPlaylistWithSongsPreserving(
        playlist: Playlist,
        songDataSource: LocalSongDataSource,
    ) {
        val songs = playlist.songs
        val updatedInfo = playlist.info.copy(
            lastSyncSongCount = songs.size,
            lastSyncTimestamp = System.currentTimeMillis()
        )
        insertPlaylist(updatedInfo)

        val allSongIds = songs.map { it.youtubeId }
        val existingIds = songDataSource.getExistingSongIds(allSongIds).toSet()
        val newSongs = songs.filter { it.youtubeId !in existingIds }

        if (newSongs.isNotEmpty()) {
            newSongs.chunked(YOUTUBE_DB_BATCH_SIZE).forEach { chunk ->
                insertNewSongs(chunk)
            }
        }

        deleteCrossRefsByPlaylistId(playlist.info.id)
        songs
            .asSequence()
            .mapIndexed { index, song -> PlaylistSongCrossRef(playlist.info.id, song.youtubeId, index) }
            .chunked(YOUTUBE_DB_BATCH_SIZE)
            .forEach { chunk -> insertCrossRefs(chunk) }
    }

    @Query("DELETE FROM playlists")
    suspend fun deleteAll()

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: String)

    @Query("DELETE FROM PlaylistSongCrossRef WHERE playlistId = :playlistId")
    suspend fun deleteCrossRefsByPlaylistId(playlistId: String)

    companion object {
        private const val YOUTUBE_DB_BATCH_SIZE = 500
    }

    @Transaction
    suspend fun deleteFullPlaylist(playlistId: String) {
        deleteCrossRefsByPlaylistId(playlistId)
        deletePlaylistById(playlistId)
    }
}
