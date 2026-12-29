package com.unshoo.pixelmusic.data.database

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private class MemoryPlaylistDao : LocalPlaylistDao {
    var row: PlaylistEntity? = null
    val rows = mutableListOf<PlaylistSongEntity>()
    override suspend fun getPlaylistById(playlistId: String) = row
    override suspend fun getSongIdsForPlaylist(playlistId: String) = rows.sortedBy { it.sortOrder }.map { it.songId }
    override suspend fun upsertPlaylist(entity: PlaylistEntity) { row = entity }
    override suspend fun updatePlaylist(entity: PlaylistEntity) { row = entity }
    override suspend fun upsertPlaylistSongs(entities: List<PlaylistSongEntity>) { rows.addAll(entities) }
    override suspend fun nextPlaylistPosition(id: String) = (rows.maxOfOrNull { it.sortOrder } ?: -1) + 1
    override suspend fun insertMissingPlaylistSongs(entities: List<PlaylistSongEntity>) {
        for (item in entities) if (rows.none { it.songId == item.songId }) rows.add(item)
    }
    override suspend fun clearPlaylistSongs(playlistId: String) { rows.clear() }
    override fun observePlaylistsWithSongs() = error("unexpected")
    override fun observePlaylistWithSongs(playlistId: String) = error("unexpected")
    override fun observePlaylistSongs(playlistId: String) = error("unexpected")
    override suspend fun getPlaylistCount() = error("unexpected")
    override suspend fun deletePlaylist(playlistId: String) = error("unexpected")
    override suspend fun clearAllPlaylistSongs() = error("unexpected")
    override suspend fun clearAllPlaylists() = error("unexpected")
}

class SpotifyImportSaveTest {
    private val src = PlaylistEntity("spotify_x", "My cover", coverImageUri = "file:///photo", source = "SPOTIFY")
    private val songs = (1..40).map(Int::toString)

    @Test
    fun preservesOrderAndMetadata() = runBlocking {
        val dao = MemoryPlaylistDao()
        dao.saveSpotifyImport(src, songs.take(20), 20)
        assertEquals(songs.take(20), dao.getSongIdsForPlaylist(src.id))
        dao.saveSpotifyImport(src.copy(name = "New", coverImageUri = null, lastModified = 99), songs.reversed(), 0)
        assertEquals(src.copy(lastModified = 99), dao.row)
        assertEquals(songs.reversed(), dao.getSongIdsForPlaylist(src.id))
    }

    @Test
    fun smallerOrPartialRetryDoesNotReplacePlaylist() = runBlocking {
        val dao = MemoryPlaylistDao()
        dao.saveSpotifyImport(src, songs, 0)
        for ((incoming, missed) in listOf(songs.take(20) to 0, songs.take(20) to 20, songs.reversed() to 1)) {
            assertThrows(IllegalStateException::class.java) {
                runBlocking { dao.saveSpotifyImport(src.copy(name = "retry"), incoming, missed) }
            }
            assertEquals(src, dao.row)
            assertEquals(songs, dao.getSongIdsForPlaylist(src.id))
        }
    }

    @Test
    fun libraryShowsEmptyPlaylistsAndOnlyShrinksOnCompleteSync() = runBlocking {
        val dao = MemoryPlaylistDao()
        dao.addMissingSpotifyPlaylists(listOf(src))
        assertEquals(src, dao.row)
        dao.saveSpotifyImport(src, songs, 0)
        dao.addMissingSpotifyPlaylists(listOf(src.copy(name = "Incoming")))
        assertEquals(src, dao.row)
        assertThrows(IllegalStateException::class.java) {
            runBlocking { dao.saveSpotifyImport(src, songs.take(2), 1, librarySync = true) }
        }
        assertEquals(songs, dao.getSongIdsForPlaylist(src.id))
        dao.saveSpotifyImport(src, songs.take(2), 0, librarySync = true)
        assertEquals(songs.take(2), dao.getSongIdsForPlaylist(src.id))
        dao.saveSpotifyImport(src, emptyList(), 0, librarySync = true)
        assertEquals(emptyList<String>(), dao.getSongIdsForPlaylist(src.id))
    }

    @Test
    fun checkpointsAppendInOrderAndNeverTruncateExistingTracks() = runBlocking {
        val dao = MemoryPlaylistDao()
        dao.addMissingSpotifyPlaylists(listOf(src))
        dao.extendSpotifyImport(src.id, songs.take(5))
        dao.extendSpotifyImport(src.id, songs.take(25))
        dao.extendSpotifyImport(src.id, songs.reversed())
        dao.extendSpotifyImport(src.id, songs.take(5))
        assertEquals(songs.take(25), dao.getSongIdsForPlaylist(src.id))
        dao.saveSpotifyImport(src, songs, 1, librarySync = true)
        assertEquals(songs, dao.getSongIdsForPlaylist(src.id))
    }

    @Test
    fun accountResyncAddsOnlyNewMembershipAndKeepsLocalOrder() = runBlocking {
        val dao = MemoryPlaylistDao()
        dao.addMissingSpotifyPlaylists(listOf(src))
        dao.appendSpotifySongs(src.id, listOf("2", "1", "2"))
        dao.appendSpotifySongs(src.id, listOf("1", "3", "2", "3"))
        dao.appendSpotifySongs(src.id, listOf("3", "1"))
        assertEquals(listOf("2", "1", "3"), dao.getSongIdsForPlaylist(src.id))
        assertEquals(src, dao.row)
    }
}
