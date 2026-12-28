package com.unshoo.pixelmusic.data.announcement

import android.content.Context
import androidx.annotation.Keep
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.unshoo.pixelmusic.data.feed.HomeShelfClassifier
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem

private val Context.musicInboxStore by preferencesDataStore("music_inbox")
private val releasesKey = stringPreferencesKey("releases")
private val hiddenArtistsKey = stringSetPreferencesKey("hidden_artists")
private val seenKey = stringSetPreferencesKey("seen")
private val fetchedKey = longPreferencesKey("fetched")

@Keep
data class MusicUpdate(
    val id: String,
    val title: String,
    val artists: List<String>,
    val artwork: String,
    val song: Boolean,
    val explicit: Boolean,
    val personal: Boolean = false,
    val artistIds: List<String?> = emptyList(),
    val albumId: String? = null,
) {
    fun artistKey(index: Int): String = artistIds.getOrNull(index)?.takeIf { it.isNotBlank() }
        ?.let { "id:$it" } ?: "name:" + artists[index].trim().lowercase()

    fun hiddenBy(hidden: Set<String>): Boolean = artists.indices.any { index ->
        artistKey(index) in hidden || "name:" + artists[index].trim().lowercase() in hidden
    }

    val targetAlbumId: String?
        get() = if (song) albumId?.takeIf { it.isNotBlank() } else id.takeIf { it.isNotBlank() }

    val key get() = (if (song) "song:" else "album:") + id
}

data class MusicInboxState(
    val items: List<MusicUpdate> = emptyList(),
    val unread: Set<String> = emptySet(),
)

internal fun rankReleases(items: List<MusicUpdate>, top: Set<String>): List<MusicUpdate> =
    items.asSequence().filter { it.id.isNotBlank() && it.title.isNotBlank() && it.artists.any(String::isNotBlank) }
        .distinctBy { it.key }
        .map { item -> item.copy(personal = item.artists.any { it.trim().lowercase() in top }) }
        .sortedByDescending { it.personal }.take(40).toList()

@Singleton
class MusicInbox @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: UserPreferencesRepository,
    private val stats: PlaybackStatsRepository,
) {
    private val store = context.musicInboxStore
    private val gson = Gson()
    private val lock = Mutex()

    private fun decode(raw: String?): List<MusicUpdate> = runCatching {
        gson.fromJson(raw, Array<MusicUpdate>::class.java)?.toList().orEmpty()
    }.getOrDefault(emptyList())

    val state = combine(
        store.data, preferences.blockedReleaseIdsFlow, preferences.hideExplicitFlow,
        preferences.filterKeywordsFlow, preferences.localModeEnabledFlow,
    ) { prefs, blocked, hideExplicit, keywords, local ->
        if (local) return@combine MusicInboxState()
        val items = decode(prefs[releasesKey]).filter { item ->
            !item.hiddenBy(prefs[hiddenArtistsKey].orEmpty()) && item.id !in blocked && (!hideExplicit || !item.explicit) &&
                !ContentFilterUtils.matchesFilterKeywords(item.title, item.artists.joinToString(), null, keywords)
        }
        val seen = prefs[seenKey].orEmpty()
        MusicInboxState(items, items.mapTo(mutableSetOf()) { it.key } - seen)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun hideArtist(item: MusicUpdate, index: Int) {
        store.edit { prefs ->
            prefs[hiddenArtistsKey] = prefs[hiddenArtistsKey].orEmpty() + item.artistKey(index) +
                ("name:" + item.artists[index].trim().lowercase())
        }
    }

    suspend fun markSeen(keys: Set<String>) {
        if (keys.isEmpty()) return
        store.edit { prefs ->
            prefs[seenKey] = keys + prefs[seenKey].orEmpty().take(300 - keys.size)
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (preferences.localModeEnabledFlow.first()) return@withLock
            val now = System.currentTimeMillis()
            val cached = store.data.first()
            if (now - (cached[fetchedKey] ?: 0L) in 0L until 6 * 60 * 60 * 1000L) return@withLock
            try {
                val releases = YouTube.newReleaseAlbums().getOrNull().orEmpty()
                val home = YouTube.home().getOrNull()
                val personal = home?.sections.orEmpty()
                    .filter { HomeShelfClassifier.classify(it) == HomeShelfClassifier.Kind.NEW_RELEASES }
                    .flatMap { it.items }
                val items = (personal + releases).mapNotNull { item ->
                    when (item) {
                        is SongItem -> MusicUpdate(
                            id = item.id,
                            title = item.title,
                            artists = item.artists.map { it.name },
                            artwork = item.thumbnail,
                            song = true,
                            explicit = item.explicit,
                            artistIds = item.artists.map { it.id },
                            albumId = item.album?.id,
                        )
                        is AlbumItem -> MusicUpdate(item.browseId, item.title, item.artists.orEmpty().map { it.name },
                            item.thumbnail, false, item.explicit, artistIds = item.artists.orEmpty().map { it.id })
                        else -> null
                    }
                }
                if (items.isEmpty()) return@withLock
                val previous = if (home == null || releases.isEmpty()) decode(cached[releasesKey]) else emptyList()
                val allowed = (items + previous).filterNot { it.hiddenBy(cached[hiddenArtistsKey].orEmpty()) }
                val ranked = rankReleases(allowed, stats.recentTopArtistNames())
                store.edit {
                    it[releasesKey] = gson.toJson(ranked)
                    it[fetchedKey] = now
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Could not refresh music inbox")
            }
        }
    }
}
