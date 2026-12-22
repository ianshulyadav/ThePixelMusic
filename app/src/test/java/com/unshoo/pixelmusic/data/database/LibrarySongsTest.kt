package com.unshoo.pixelmusic.data.database

import com.google.common.truth.Truth.assertThat
import com.unshoo.pixelmusic.data.database.youtube.YOUTUBE_LIBRARY_TRACKS_QUERY
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.sql.DriverManager

/** Run the production Room predicates against SQLite, including the separate YouTube catalog. */
class LibrarySongsTest {
    private val db = DriverManager.getConnection("jdbc:sqlite::memory:")

    private fun execute(sql: String) {
        db.createStatement().use { it.execute(sql) }
    }

    @BeforeEach
    fun createLibrary() {
        execute("""CREATE TABLE songs(
            id INTEGER PRIMARY KEY, title TEXT, content_uri_string TEXT, source_type INTEGER DEFAULT 7,
            file_path TEXT DEFAULT '', parent_directory_path TEXT, is_disliked INTEGER DEFAULT 0,
            is_favorite INTEGER DEFAULT 0, artist_id INTEGER, album_browse_id TEXT,
            artist_name TEXT, album_name TEXT, track_number INTEGER, date_added INTEGER, duration INTEGER)""")
        execute("CREATE TABLE favorites(songId INTEGER PRIMARY KEY, isFavorite INTEGER)")
        execute("CREATE TABLE playlists(id TEXT PRIMARY KEY, source TEXT, is_ai_generated INTEGER)")
        execute("CREATE TABLE playlist_songs(playlist_id TEXT, song_id TEXT)")
        execute("CREATE TABLE offline_tracks(source_uri TEXT, local_path TEXT, state TEXT)")
        execute("CREATE TABLE youtube_library_tracks(uri TEXT PRIMARY KEY, downloaded INTEGER, download_path TEXT)")
        execute("CREATE TABLE library_membership(song_key TEXT PRIMARY KEY)")
        execute("""INSERT INTO songs(id, title, content_uri_string, source_type, album_browse_id) VALUES
            (1, 'Device', 'content://music/1', 0, NULL),
            (-2, 'Played', 'youtube://played', 7, 'saved'),
            (-3, 'Autoplay', 'youtube://radio', 7, NULL),
            (-4, 'Search', 'youtube://found', 7, NULL)""")
        execute("INSERT INTO library_membership VALUES ('-2'), ('youtube://played'), ('saved_album_saved')")
    }

    @AfterEach
    fun close() = db.close()

    private fun ids(mode: Int = 0, sort: String = "song_title_az", directory: String? = null): List<Int> =
        db.prepareStatement("SELECT id $LIBRARY_SONGS_QUERY").use { statement ->
            statement.setInt(1, if (directory == null) 0 else 1)
            statement.setString(2, directory.orEmpty())
            statement.setInt(3, mode)
            statement.setString(4, sort)
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(rows.getInt("id")) }
            }
        }

    @Test
    fun deviceRecordingWinsStreamOnlyMatchRegardlessOfSyncOrder() {
        execute("INSERT INTO youtube_library_tracks VALUES ('youtube://played',0,NULL)")
        execute("UPDATE songs SET title='Song', artist_name='Artist', duration=180000 WHERE id=-2")
        execute("UPDATE songs SET title=' SONG ', artist_name='artist', duration=181500, parent_directory_path='/Music' WHERE id=1")
        assertThat(ids()).containsExactly(1)
        assertThat(ids(mode = 3)).containsExactly(-2)
        assertThat(ids(mode = 4)).containsExactly(-2)
        assertThat(ids(directory = "/Other")).containsExactly(-2)
        execute("UPDATE songs SET is_disliked=1 WHERE id=1")
        assertThat(ids()).containsExactly(-2)
        execute("DELETE FROM songs WHERE id=1")
        assertThat(ids()).containsExactly(-2)
        execute("INSERT INTO songs(id,title,artist_name,duration,source_type,content_uri_string) VALUES (9,'Song','Artist',180000,0,'content://music/9')")
        assertThat(ids()).containsExactly(9)
    }

    @Test
    fun sameDurationOnlyHidesMatchingTitlesAndArtists() {
        execute("INSERT INTO youtube_library_tracks VALUES ('youtube://played',0,NULL), ('youtube://radio',0,NULL), ('youtube://found',0,NULL)")
        execute("UPDATE songs SET duration=180000, artist_name='Artist'")
        execute("UPDATE songs SET title=' DEVICE ' WHERE id=-2")
        execute("UPDATE songs SET title='Device', artist_name='Another' WHERE id=-3")
        assertThat(ids()).containsExactly(1, -3, -4)
        execute("UPDATE songs SET title='Search' WHERE id=1")
        assertThat(ids()).containsExactly(1, -2, -3)
        execute("DELETE FROM songs WHERE source_type=0")
        assertThat(ids()).containsExactly(-2, -3, -4)
    }

    @Test
    fun weakMatchesAndDifferentRecordingsStayVisible() {
        execute("INSERT INTO youtube_library_tracks VALUES ('youtube://played',0,NULL)")
        for (difference in listOf("duration=0", "duration=185000", "title='Song (Live)'",
            "artist_name='Other'", "artist_name='Unknown Artist'", "album_name='Live'")) {
            execute("UPDATE songs SET title='Song', artist_name='Artist', album_name='Album', duration=180000 WHERE id IN (1,-2)")
            execute("UPDATE songs SET $difference WHERE id=-2")
            assertThat(ids()).containsExactly(1, -2)
        }
    }

    @Test
    fun downloadWinsOnlyForTheSameFileAndRemovalRestoresDeviceEntry() {
        execute("UPDATE songs SET title='Device', file_path='/Music/A' WHERE id IN (1,-2)")
        execute("INSERT INTO youtube_library_tracks VALUES ('youtube://played',1,'/Music/A')")
        assertThat(ids()).containsExactly(-2)
        assertThat(ids(mode = 1)).containsExactly(-2)
        execute("UPDATE youtube_library_tracks SET download_path='/Music/B'")
        assertThat(ids()).containsExactly(1, -2)
        execute("UPDATE youtube_library_tracks SET download_path='content://music/1'")
        assertThat(ids()).containsExactly(-2)
        execute("UPDATE songs SET is_disliked=1 WHERE id=-2")
        assertThat(ids()).containsExactly(1)
        execute("DELETE FROM youtube_library_tracks")
        execute("UPDATE songs SET is_disliked=0, file_path='' WHERE id=-2")
        assertThat(ids()).containsExactly(1)
    }

    @Test
    fun missingDownloadRecordDoesNotHideLocalFile() {
        execute("INSERT INTO youtube_library_tracks VALUES ('youtube://missing',1,'content://music/1')")
        assertThat(ids()).containsExactly(1)
    }

    @Test
    fun historySearchCacheAndSavedAlbumsNeedAnIndependentReason() {
        execute("UPDATE songs SET file_path='/data/user/0/app/cache/auto_audio/played.audio' WHERE id=-2")
        assertThat(ids()).containsExactly(1)
        execute("INSERT INTO favorites VALUES (-2, 1)")
        assertThat(ids()).containsExactly(1, -2).inOrder()
        assertThat(ids(mode = 1)).containsExactly(1)
        execute("UPDATE favorites SET isFavorite=0")
        assertThat(ids()).containsExactly(1)
        db.createStatement().use {
            it.executeQuery("SELECT count(*) FROM library_membership").use { rows ->
                rows.next()
                assertThat(rows.getInt(1)).isEqualTo(3)
            }
        }
    }

    @Test
    fun onlyCurrentRegularLocalPlaylistsQualify() {
        execute("""INSERT INTO playlists VALUES
            ('mine','LOCAL',0), ('ai','LOCAL',1), ('smart','SMART',0),
            ('mix','LASTFM_MIX',0), ('mirror','YOUTUBE',0), ('mixed_for_you_all','LOCAL',0)""")
        execute("""INSERT INTO playlist_songs VALUES ('ai','-2'), ('smart','-3'), ('mix','-4'),
            ('mirror','youtube_played'), ('mixed_for_you_all','-4'), ('deleted','-3')""")
        assertThat(ids()).containsExactly(1)
        execute("INSERT INTO playlist_songs VALUES ('mine','youtube_played'), ('mine','-3')")
        assertThat(ids()).containsExactly(-3, 1, -2).inOrder()
        assertThat(ids(mode = 3, sort = "song_title_za")).containsExactly(-2, -3).inOrder()
        execute("INSERT INTO favorites VALUES (-3,1)")
        execute("DELETE FROM playlist_songs WHERE playlist_id='mine'")
        assertThat(ids()).containsExactly(-3, 1).inOrder()
        execute("DELETE FROM favorites")
        assertThat(ids()).containsExactly(1)
    }

    @Test
    fun completedAndLegacyDownloadsAppearUntilRemoved() {
        execute("UPDATE songs SET file_path='/Music/old.opus' WHERE id=-2")
        execute("INSERT INTO offline_tracks VALUES ('youtube://found','/files/song','pending')")
        assertThat(ids()).containsExactly(1, -2)
        execute("UPDATE offline_tracks SET state='complete'")
        assertThat(ids(mode = 1)).containsExactly(1, -2, -4)
        execute("DELETE FROM offline_tracks")
        execute("UPDATE songs SET file_path=''")
        assertThat(ids()).containsExactly(1)
    }

    @Test
    fun refreshingYouTubeMembershipDropsStaleRowsAndKeepsRemainingReasons() = runBlocking {
        val dao = mockk<MusicDao>(relaxUnitFun = true)
        val removed = YouTubeLibraryTrack("youtube://removed", false)
        val unchanged = YouTubeLibraryTrack("youtube://other", true)
        val both = YouTubeLibraryTrack("youtube://played", true)
        val playlistOnly = both.copy(downloaded = false)
        val added = YouTubeLibraryTrack("youtube://found", false)
        coEvery { dao.getYouTubeLibraryTracks() } returns listOf(removed, unchanged, both)
        coEvery { dao.refreshYouTubeLibraryTracks(any()) } coAnswers { callOriginal() }

        dao.refreshYouTubeLibraryTracks(listOf(unchanged, playlistOnly, added))

        coVerify(exactly = 1) { dao.putYouTubeLibraryTracks(listOf(playlistOnly, added)) }
        coVerify(exactly = 1) { dao.removeYouTubeLibraryTracks(listOf(removed.uri)) }
    }

    @Test
    fun youtubeUsesCurrentPlaylistsAndCompletedFilesOnly() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { youtube ->
            youtube.createStatement().use { statement ->
                statement.execute("CREATE TABLE playlists(id TEXT PRIMARY KEY)")
                statement.execute("CREATE TABLE PlaylistSongCrossRef(playlistId TEXT, songId TEXT)")
                statement.execute("CREATE TABLE songs(youtubeId TEXT, audioFilePath TEXT)")
                statement.execute("""INSERT INTO playlists VALUES ('VLPLuser'), ('VLRDmix'), ('RDAMVMradio'),
                    ('OLAKalbum'), ('_downloaded_'), ('LM'), ('mixed_for_you_all')""")
                statement.execute("""INSERT INTO PlaylistSongCrossRef VALUES ('VLPLuser','played'),
                    ('VLRDmix','radio'), ('RDAMVMradio','radio'), ('missing','radio'), ('OLAKalbum','radio'),
                    ('_downloaded_','radio'), ('LM','radio'), ('mixed_for_you_all','radio')""")
                statement.execute("""INSERT INTO songs VALUES ('radio','/app/cache/audio/file'),
                    ('found','content://downloads/found'), ('played','https://stream.example/audio')""")
                fun refresh() {
                    execute("DELETE FROM youtube_library_tracks")
                    statement.executeQuery(YOUTUBE_LIBRARY_TRACKS_QUERY).use { rows ->
                        while (rows.next()) {
                            execute("INSERT INTO youtube_library_tracks(uri, downloaded) VALUES ('${rows.getString(1)}', ${rows.getInt(2)})")
                        }
                    }
                }
                refresh()
                assertThat(ids()).containsExactly(1, -2, -4)
                assertThat(ids(mode = 1)).containsExactly(1, -4)
                statement.execute("DELETE FROM PlaylistSongCrossRef WHERE playlistId='VLPLuser'")
                statement.execute("UPDATE songs SET audioFilePath=NULL")
                refresh()
                assertThat(ids()).containsExactly(1)
            }
        }
    }
}
