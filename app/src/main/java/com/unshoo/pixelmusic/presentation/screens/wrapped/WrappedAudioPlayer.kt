package com.unshoo.pixelmusic.presentation.screens.wrapped

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper
import com.unshoo.pixelmusic.data.service.player.ChunkedDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * A small player that belongs to the Wrapped screen only. Wrapped's music plays here, so the
 * app's real player, its queue and the mini player are never touched.
 */
@OptIn(UnstableApi::class)
class WrappedAudioPlayer(private val context: Context) {

    private val player: ExoPlayer = run {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        // YouTube throttles large range requests; ask for the stream in chunks like the main player.
        val dataSource = DefaultDataSource.Factory(context, ChunkedDataSource.Factory(http))
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ false,
            )
            .build()
            .apply { repeatMode = Player.REPEAT_MODE_ONE }
    }

    /** The song Wrapped is playing, or null. */
    var currentSong by mutableStateOf<Song?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set

    private var failed = false

    /** Stream addresses already looked up, by song id. */
    private val resolved = java.util.concurrent.ConcurrentHashMap<String, Uri>()

    /** Set when a new song starts, so it can jump to its chorus once its length is known. */
    private var seekToHighlight = false

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && seekToHighlight) {
                    seekToHighlight = false
                    val length = player.duration
                    // Start near the chorus, like a preview, rather than at the intro.
                    if (length != C.TIME_UNSET && length > 90_000L) {
                        player.seekTo((length * 0.3).toLong().coerceAtMost(75_000L))
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                isPlaying = false
            }
        })
    }

    /** Plays the first of [candidates] that can be streamed. Returns the song that plays. */
    suspend fun play(candidates: List<Song>): Song? {
        for (song in candidates) {
            if (song.id == currentSong?.id && !failed) {
                resume()
                return song
            }
            val uri = resolved[song.id] ?: resolve(song)?.also { resolved[song.id] = it } ?: continue
            failed = false
            currentSong = song
            seekToHighlight = true
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.play()
            return song
        }
        return null
    }

    /** Looks up the first playable stream of [candidates] ahead of time. */
    suspend fun prefetch(candidates: List<Song>) {
        for (song in candidates) {
            if (resolved.containsKey(song.id)) return
            resolve(song)?.let {
                resolved[song.id] = it
                return
            }
        }
    }

    fun pause() = player.pause()

    fun resume() {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun release() {
        player.release()
        currentSong = null
        isPlaying = false
    }

    private suspend fun resolve(song: Song): Uri? = withContext(Dispatchers.IO) {
        when {
            song.isYouTube -> {
                val videoId = song.youtubeId ?: song.contentUriString.removePrefix("youtube://")
                val ytSong = com.unshoo.pixelmusic.data.model.youtube.Song(
                    youtubeId = videoId,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                )
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    runCatching {
                        YoutubeHelper.getHighestQualityStreamUrl(context, ytSong)
                    }.recoverCatching {
                        YoutubeHelper.getLowestQualityStreamUrl(context, ytSong)
                    }.getOrNull()
                }?.takeIf { it.isNotBlank() && (it.startsWith("http") || it.startsWith("/") || it.startsWith("file:")) }
                    ?.let(::toUri)
            }

            song.contentUriString.startsWith("content://") || song.contentUriString.startsWith("file://") ->
                Uri.parse(song.contentUriString)

            song.path.isNotBlank() && File(song.path).exists() -> Uri.fromFile(File(song.path))

            // Telegram, Drive and other remote sources need the main player's pipeline.
            else -> null
        }
    }

    private fun toUri(value: String): Uri =
        if (value.startsWith("/")) Uri.fromFile(File(value)) else Uri.parse(value)

    private companion object {
        const val RESOLVE_TIMEOUT_MS = 12_000L
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    }
}

@Composable
fun rememberWrappedAudioPlayer(): WrappedAudioPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember { WrappedAudioPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}
