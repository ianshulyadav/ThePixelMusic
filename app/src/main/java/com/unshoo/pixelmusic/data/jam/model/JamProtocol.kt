package com.unshoo.pixelmusic.data.jam.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Wire format for online (relay) Jam messages. One codec for every model so no transport drops
 * fields (contentUri, source, durationMs, both timestamps…).
 *
 * Host → guests (state channel): [MSG_ROOM], [MSG_PLAYBACK], [MSG_QUEUE], [MSG_KICK], [MSG_END]
 * Guest → host (control channel): [MSG_JOIN], [MSG_PING], [MSG_LEAVE], [MSG_CONTROL]
 */
object JamProtocol {
    const val VERSION = 1

    const val MSG_ROOM = "room"
    const val MSG_PLAYBACK = "playback"
    const val MSG_QUEUE = "queue"
    const val MSG_KICK = "kick"
    const val MSG_END = "end"

    const val MSG_JOIN = "join"
    const val MSG_PING = "ping"
    const val MSG_LEAVE = "leave"
    const val MSG_CONTROL = "control"

    // ---------------- playback ----------------

    fun playbackToJson(p: JamPlaybackState): JSONObject = JSONObject()
        .put("trackId", p.trackId)
        .put("title", p.title)
        .put("artist", p.artist)
        .put("artworkUrl", p.artworkUrl)
        .put("source", p.source)
        .put("isPlaying", p.isPlaying)
        .put("positionMs", p.positionMs)
        .put("serverTimestamp", p.serverTimestamp)
        .put("hostClockMs", p.hostClockMs)
        .put("durationMs", p.durationMs)
        .put("youtubeId", p.youtubeId ?: "")
        .put("contentUri", p.contentUri ?: "")

    fun playbackFromJson(j: JSONObject): JamPlaybackState = JamPlaybackState(
        trackId = j.optString("trackId"),
        title = j.optString("title"),
        artist = j.optString("artist"),
        artworkUrl = j.optString("artworkUrl"),
        source = j.optString("source", "YOUTUBE"),
        isPlaying = j.optBoolean("isPlaying"),
        positionMs = j.optLong("positionMs"),
        serverTimestamp = j.optLong("serverTimestamp"),
        hostClockMs = j.optLong("hostClockMs"),
        durationMs = j.optLong("durationMs"),
        youtubeId = j.optString("youtubeId").ifBlank { null },
        contentUri = j.optString("contentUri").ifBlank { null }
    )

    // ---------------- queue ----------------

    fun queueItemToJson(q: JamQueueItem): JSONObject = JSONObject()
        .put("queueId", q.queueId)
        .put("trackId", q.trackId)
        .put("title", q.title)
        .put("artist", q.artist)
        .put("artworkUrl", q.artworkUrl)
        .put("source", q.source)
        .put("durationMs", q.durationMs)
        .put("youtubeId", q.youtubeId ?: "")
        .put("contentUri", q.contentUri ?: "")
        .put("addedBy", q.addedBy)
        .put("addedByName", q.addedByName)
        .put("addedAt", q.addedAt)
        .put("isPlayNext", q.isPlayNext)

    fun queueItemFromJson(j: JSONObject): JamQueueItem = JamQueueItem(
        queueId = j.optString("queueId"),
        trackId = j.optString("trackId"),
        title = j.optString("title"),
        artist = j.optString("artist"),
        artworkUrl = j.optString("artworkUrl"),
        source = j.optString("source", "YOUTUBE"),
        durationMs = j.optLong("durationMs"),
        youtubeId = j.optString("youtubeId").ifBlank { null },
        contentUri = j.optString("contentUri").ifBlank { null },
        addedBy = j.optString("addedBy"),
        addedByName = j.optString("addedByName"),
        addedAt = j.optLong("addedAt"),
        isPlayNext = j.optBoolean("isPlayNext")
    )

    /** [items] may be a window of the full queue; [currentIndex] is relative to [items]. */
    fun queueToJson(items: List<JamQueueItem>, currentIndex: Int, repeatMode: Int, shuffleEnabled: Boolean, totalCount: Int): JSONObject =
        JSONObject()
            .put("v", VERSION)
            .put("items", JSONArray().apply { items.forEach { put(queueItemToJson(it)) } })
            .put("currentIndex", currentIndex)
            .put("repeatMode", repeatMode)
            .put("shuffleEnabled", shuffleEnabled)
            .put("totalCount", totalCount)

    fun queueItemsFromJson(j: JSONObject): List<JamQueueItem> {
        val arr = j.optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::queueItemFromJson) }
    }

    // ---------------- room ----------------

    fun participantToJson(p: JamParticipant): JSONObject = JSONObject()
        .put("userId", p.userId)
        .put("name", p.name)
        .put("isHost", p.isHost)
        .put("isPending", p.isPending)
        .put("joinedAt", p.joinedAt)
        .put("device", p.device)

    fun participantFromJson(j: JSONObject): JamParticipant = JamParticipant(
        userId = j.optString("userId"),
        name = j.optString("name", "Guest"),
        isHost = j.optBoolean("isHost"),
        isPending = j.optBoolean("isPending"),
        joinedAt = j.optLong("joinedAt"),
        device = j.optString("device")
    )

    fun settingsToJson(s: JamRoomSettings): JSONObject = JSONObject()
        .put("allowGuestsToAddTracks", s.allowGuestsToAddTracks)
        .put("allowGuestsToControlPlayback", s.allowGuestsToControlPlayback)
        .put("requireHostApprovalToJoin", s.requireHostApprovalToJoin)

    fun settingsFromJson(j: JSONObject?): JamRoomSettings = JamRoomSettings(
        allowGuestsToAddTracks = j?.optBoolean("allowGuestsToAddTracks", true) ?: true,
        allowGuestsToControlPlayback = j?.optBoolean("allowGuestsToControlPlayback", true) ?: true,
        requireHostApprovalToJoin = j?.optBoolean("requireHostApprovalToJoin", false) ?: false
    )

    fun logItemToJson(l: JamActivityLogItem): JSONObject = JSONObject()
        .put("id", l.id)
        .put("iconType", l.iconType)
        .put("message", l.message)
        .put("timestamp", l.timestamp)

    fun logItemFromJson(j: JSONObject): JamActivityLogItem = JamActivityLogItem(
        id = j.optString("id"),
        iconType = j.optString("iconType", "info"),
        message = j.optString("message"),
        timestamp = j.optLong("timestamp")
    )

    /** Room metadata (everything except playback and queue, which have their own messages). */
    fun roomToJson(room: JamRoom): JSONObject = JSONObject()
        .put("v", VERSION)
        .put("roomId", room.roomId)
        .put("hostId", room.hostId)
        .put("hostName", room.hostName)
        .put("createdAt", room.createdAt)
        .put("settings", settingsToJson(room.settings))
        .put("participants", JSONArray().apply { room.participants.values.forEach { put(participantToJson(it)) } })
        .put("activityLog", JSONArray().apply { room.activityLog.forEach { put(logItemToJson(it)) } })
        .put("lanHostIp", room.localHostIp ?: "")
        .put("lanPort", room.localPort ?: 0)
        .put("isOnline", room.isOnline)

    /** Applies a room-metadata payload on top of [base] (keeps base playback/queue). */
    fun applyRoomJson(base: JamRoom?, j: JSONObject): JamRoom {
        val participants = j.optJSONArray("participants")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::participantFromJson) }
                .associateBy { it.userId }
        } ?: emptyMap()
        val log = j.optJSONArray("activityLog")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::logItemFromJson) }
        } ?: emptyList()
        val from = base ?: JamRoom()
        return from.copy(
            roomId = j.optString("roomId", from.roomId),
            hostId = j.optString("hostId", from.hostId),
            hostName = j.optString("hostName", from.hostName),
            createdAt = j.optLong("createdAt", from.createdAt),
            settings = settingsFromJson(j.optJSONObject("settings")),
            participants = participants,
            activityLog = log,
            localHostIp = j.optString("lanHostIp").ifBlank { null },
            localPort = j.optInt("lanPort", 0).takeIf { it > 0 },
            isOnline = j.optBoolean("isOnline", true)
        )
    }

    // ---------------- guest control ----------------

    fun controlToJson(action: JamControlAction, senderId: String, senderName: String): JSONObject {
        // "mid": a unique id per command, so a resent message (network retry) is applied only once.
        val j = JSONObject().put("senderId", senderId).put("guestName", senderName)
            .put("mid", java.util.UUID.randomUUID().toString())
        when (action) {
            JamControlAction.Play -> j.put("type", "play")
            JamControlAction.Pause -> j.put("type", "pause")
            JamControlAction.SkipNext -> j.put("type", "skipNext")
            JamControlAction.SkipPrevious -> j.put("type", "skipPrevious")
            is JamControlAction.SeekTo -> j.put("type", "seekTo").put("positionMs", action.positionMs)
            is JamControlAction.SeekToIndex -> j.put("type", "seekToIndex").put("index", action.index).put("positionMs", action.positionMs)
            is JamControlAction.SeekToTrack -> j.put("type", "seekToTrack").put("trackId", action.trackId).put("positionMs", action.positionMs)
            is JamControlAction.SetShuffle -> j.put("type", "setShuffle").put("enabled", action.enabled)
            is JamControlAction.SetRepeatMode -> j.put("type", "setRepeat").put("mode", action.repeatMode)
            is JamControlAction.MoveTrack -> j.put("type", "moveTrack").put("trackId", action.trackId).put("anchorTrackId", action.anchorTrackId)
            is JamControlAction.RemoveTrack -> j.put("type", "removeTrack").put("trackId", action.trackId)
            is JamControlAction.AddTrack -> j.put("type", "addTrack")
                .put("isPlayNext", action.isPlayNext)
                .put("playNow", action.playNow)
                .put("track", queueItemToJson(action.track))
        }
        return j
    }

    fun controlFromJson(j: JSONObject): JamControlAction? = when (j.optString("type")) {
        "play" -> JamControlAction.Play
        "pause" -> JamControlAction.Pause
        "skipNext" -> JamControlAction.SkipNext
        "skipPrevious" -> JamControlAction.SkipPrevious
        "seekTo" -> JamControlAction.SeekTo(j.optLong("positionMs"))
        "seekToIndex" -> JamControlAction.SeekToIndex(j.optInt("index"), j.optLong("positionMs"))
        "seekToTrack" -> JamControlAction.SeekToTrack(j.optString("trackId"), j.optLong("positionMs"))
        "setShuffle" -> JamControlAction.SetShuffle(j.optBoolean("enabled"))
        "setRepeat" -> JamControlAction.SetRepeatMode(j.optInt("mode"))
        "moveTrack" -> JamControlAction.MoveTrack(j.optString("trackId"), j.optString("anchorTrackId"))
            .takeIf { it.trackId.isNotBlank() && it.anchorTrackId.isNotBlank() }
        "removeTrack" -> JamControlAction.RemoveTrack(j.optString("trackId")).takeIf { it.trackId.isNotBlank() }
        "addTrack" -> j.optJSONObject("track")?.let { t ->
            val isPlayNext = j.optBoolean("isPlayNext")
            JamControlAction.AddTrack(
                queueItemFromJson(t).copy(queueId = "q-${System.currentTimeMillis()}", addedAt = System.currentTimeMillis(), isPlayNext = isPlayNext),
                isPlayNext,
                playNow = j.optBoolean("playNow")
            )
        }
        else -> null
    }
}
