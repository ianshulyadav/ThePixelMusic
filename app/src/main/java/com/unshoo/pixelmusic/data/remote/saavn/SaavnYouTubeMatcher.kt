package com.unshoo.pixelmusic.data.remote.saavn

import com.unshoo.pixelmusic.data.lossless.audiosource.TitleMatch
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import java.util.concurrent.ConcurrentHashMap

/**
 * Maps a JioSaavn search result ("saavn_<id>") to the same song on YouTube Music, so it gets a
 * real catalog id and every feature that needs one works: download, like, add to playlist,
 * radio/auto-queue, lyrics sync, history. Playback still prefers JioSaavn's 320 kbps stream for
 * YouTube songs when the Saavn source is enabled, so quality is not lost by switching ids.
 *
 * A match must agree on title, artist and length (within 3 s); otherwise the Saavn song is kept.
 */
object SaavnYouTubeMatcher {
    private const val TAG = "SaavnYtMatcher"
    private val cache = ConcurrentHashMap<String, Song>()
    private val misses = ConcurrentHashMap.newKeySet<String>()

    fun isSaavnSong(song: Song): Boolean = song.id.startsWith("saavn_")

    /** Returns the YouTube Music equivalent of [song], or null when no confident match exists. */
    suspend fun match(song: Song): Song? {
        if (!isSaavnSong(song)) return null
        cache[song.id]?.let { return it }
        if (song.id in misses) return null
        val result = withContext(Dispatchers.IO) {
            withTimeoutOrNull(6_000L) {
                val primaryArtist = song.artist.substringBefore(',').trim()
                val query = "${song.title} $primaryArtist".trim()
                val items = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
                    ?.filterNot { it.isVideo }
                    .orEmpty()
                    .take(8)
                pickBest(song, items)
            }
        }
        if (result != null) {
            cache[song.id] = result
            Timber.tag(TAG).d("Matched \"%s\" -> %s", song.title, result.id)
        } else {
            misses += song.id
            Timber.tag(TAG).d("No confident YouTube Music match for \"%s\"", song.title)
        }
        return result
    }

    private fun pickBest(song: Song, items: List<SongItem>): Song? {
        val wantedArtists = song.artist.split(",", "&").map { it.trim() }.filter { it.isNotBlank() }
        var best: Pair<Double, SongItem>? = null
        for (item in items) {
            val candDurMs = item.duration?.takeIf { it > 0 }?.times(1000L)
            val match = TitleMatch.recording(
                song.title, wantedArtists, song.album, song.duration,
                item.title, item.artists.firstOrNull()?.name, item.album?.name, candDurMs, saavn = true,
            )
            if (match.accepted && match.score > (best?.first ?: 0.0)) best = match.score to item
        }
        val chosen = best?.second ?: return null
        // Keep JioSaavn's sharper artwork when YouTube only has a video thumbnail.
        return chosen.toNativeSong().let { yt ->
            if (yt.albumArtUriString.isNullOrBlank()) yt.copy(albumArtUriString = song.albumArtUriString) else yt
        }
    }
}
