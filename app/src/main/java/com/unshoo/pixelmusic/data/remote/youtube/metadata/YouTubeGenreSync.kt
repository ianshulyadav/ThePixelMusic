package com.unshoo.pixelmusic.data.remote.youtube.metadata

import android.content.Context
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.youtube.LocalSongDataSource
import com.unshoo.pixelmusic.data.remote.youtube.YoutubeRequestHelper
import com.unshoo.pixelmusic.data.service.PlaybackActivityTracker
import com.unshoo.pixelmusic.data.stats.WrappedGenreResolver
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject
import timber.log.Timber

/** Library maintenance only. No audio lookups or player cache locks belong in this path. */
internal object YouTubeGenreSync {
    suspend fun fillMissing(context: Context, songs: LocalSongDataSource, library: MusicDao, allowNetwork: Boolean) {
        var requests = 0
        for (row in songs.songsMissingGenre(limit = 100)) {
            currentCoroutineContext().ensureActive()
            val id = YouTubeIdUtils.toUnifiedYoutubeSongId(row.youtubeId)
            val cached = WrappedGenreResolver.cachedGenre(context, id.toString())
                ?: WrappedGenreResolver.cachedGenre(context, "youtube_${row.youtubeId}")
                ?: WrappedGenreResolver.cachedArtistGenre(context, row.artist)
            val genre = cached?.let(WrappedGenreResolver::normalize) ?: run {
                if (!allowNetwork || requests >= 10 || PlaybackActivityTracker.isPlaybackBusy) return@run null
                if (requests > 0) delay(500)
                if (PlaybackActivityTracker.isPlaybackBusy) return@run null
                requests++
                fetchCategory(row.youtubeId)
            } ?: continue
            songs.updateGenre(row.youtubeId, genre)
            library.updateSongGenre(id, genre)
        }
    }

    private suspend fun fetchCategory(videoId: String): String? = try {
        val json = runInterruptible(Dispatchers.IO) { YoutubeRequestHelper.getPlayerInfo(videoId) }
        val category = JSONObject(json).optJSONObject("microformat")
            ?.optJSONObject("microformatDataRenderer")?.optString("category")
        category?.let(WrappedGenreResolver::normalize)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.d("Genre unavailable (%s)", e.javaClass.simpleName)
        null
    }
}
