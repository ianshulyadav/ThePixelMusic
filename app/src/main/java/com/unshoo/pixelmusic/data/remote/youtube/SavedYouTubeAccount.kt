package com.unshoo.pixelmusic.data.remote.youtube

import java.util.UUID
import kotlinx.serialization.Serializable
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState

internal data class ChannelLabel(val id: String, val name: String, val handle: String, val avatar: String)

@Serializable
internal class SavedYouTubeAccount(
    val cookie: String,
    val syncId: String,
    val name: String,
    val handle: String,
    val avatar: String,
    val id: String = UUID.randomUUID().toString(),
) {
    fun label() = ChannelLabel(id, name, handle, avatar)
    fun session() = PlaybackAuthState(cookie = cookie, dataSyncId = syncId).normalized()

    private fun matches(other: SavedYouTubeAccount): Boolean = when {
        syncId.isNotBlank() && other.syncId.isNotBlank() -> syncId == other.syncId
        handle.isNotBlank() && other.handle.isNotBlank() -> handle.equals(other.handle, ignoreCase = true)
        else -> cookie == other.cookie
    }

    // Only inactive sessions are archived. Logout drops the current session.
    fun inactiveAfterSwitch(previous: SavedYouTubeAccount?, saved: List<SavedYouTubeAccount>): List<SavedYouTubeAccount> {
        if (!session().hasLoginCookie) return saved
        val remaining = saved.filterNot { matches(it) || previous?.matches(it) == true }
        return if (previous != null && !matches(previous)) listOf(previous) + remaining else remaining
    }
}
