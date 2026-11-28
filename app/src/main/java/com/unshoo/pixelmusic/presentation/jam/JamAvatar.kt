package com.unshoo.pixelmusic.presentation.jam

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.data.jam.model.JamRoom

/** Who queued a song in a Jam. */
data class JamAdder(val userId: String, val name: String) {
    val initial: Char get() = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '?'
}

private val AvatarPalette = listOf(
    0xFFE57373, 0xFF64B5F6, 0xFF81C784, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC,
    0xFFF06292, 0xFF9575CD, 0xFFDCE775, 0xFF4FC3F7, 0xFFFF8A65, 0xFFA1887F
).map { Color(it) }

/**
 * Avatar colour per user id. Every device derives it from the same room data (participant ids
 * and names), so host and guests always agree; members who share an initial get distinct colours.
 */
fun jamAvatarColors(users: Collection<JamAdder>): Map<String, Color> {
    val result = HashMap<String, Color>()
    users.filter { it.userId.isNotBlank() }
        .distinctBy { it.userId }
        .sortedBy { it.userId } // same order everywhere
        .groupBy { it.initial }
        .forEach { (_, sameInitial) ->
            val used = HashSet<Int>()
            sameInitial.forEach { user ->
                // String.hashCode is specified by the JVM, so it's identical on every phone.
                var idx = Math.floorMod(user.userId.hashCode(), AvatarPalette.size)
                while (idx in used && used.size < AvatarPalette.size) idx = (idx + 1) % AvatarPalette.size
                used += idx
                result[user.userId] = AvatarPalette[idx]
            }
        }
    return result
}

/** trackId -> adder, plus colours for everyone in the room, or empty when not in a Jam. */
fun jamQueueAttribution(room: JamRoom?): Pair<Map<String, JamAdder>, Map<String, Color>> {
    if (room == null) return emptyMap<String, JamAdder>() to emptyMap()
    // Keyed by the host's track id AND the YouTube id: a guest's copy of the same song can
    // carry a different local id, so guests look songs up by YouTube id.
    val byTrack = HashMap<String, JamAdder>()
    room.hostQueueList.filter { it.addedBy.isNotBlank() }.forEach { item ->
        val adder = JamAdder(item.addedBy, item.addedByName)
        byTrack[item.trackId] = adder
        com.unshoo.pixelmusic.data.jam.model.JamTrackSource.youtubeIdOf(item.trackId, item.contentUri, item.youtubeId)
            ?.let { byTrack["yt:$it"] = adder }
    }
    val everyone = room.participants.values.map { JamAdder(it.userId, it.name) } + byTrack.values
    return byTrack to jamAvatarColors(everyone)
}

/** Spotify-style "added by" bubble: the adder's initial on their colour. */
@Composable
fun JamAdderAvatar(
    initial: Char,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial.toString(),
            color = if (color.luminance() > 0.5f) Color.Black else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.5f).sp
        )
    }
}
