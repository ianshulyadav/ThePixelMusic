package com.unshoo.pixelmusic.presentation.components.player

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R

internal fun Modifier.playerActionClick(
    ink: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = clickable(
    interactionSource = null,
    indication = ripple(bounded = true, color = ink),
    enabled = enabled,
    role = Role.Button,
    onClick = onClick,
)

@Composable
internal fun PlayerMetadataActions(
    background: Brush,
    ink: Color,
    onLyrics: () -> Unit,
    onMore: () -> Unit,
    onQueue: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val height = if (onQueue == null) 48.dp else 42.dp
    val end = RoundedCornerShape(6.dp, 50.dp, 50.dp, 6.dp)

    @Composable
    fun Action(
        shape: RoundedCornerShape,
        @DrawableRes icon: Int,
        @StringRes description: Int,
        onClick: () -> Unit,
    ) {
        // A single clip keeps the ripple flush with the full segment, including its end cap.
        Box(
            modifier = Modifier.size(width = 44.dp, height = height)
                .clip(shape)
                .background(background)
                .playerActionClick(ink, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = stringResource(description), tint = ink)
        }
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Action(
            RoundedCornerShape(50.dp, 6.dp, 6.dp, 50.dp),
            R.drawable.rounded_lyrics_24,
            R.string.presentation_batch_g_player_cd_lyrics,
            onLyrics,
        )
        Action(
            if (onQueue == null) end else RoundedCornerShape(6.dp),
            R.drawable.rounded_more_vert_24,
            R.string.cd_player_more_options,
            onMore,
        )
        if (onQueue != null) {
            Action(end, R.drawable.rounded_queue_music_24, R.string.presentation_batch_g_player_cd_queue, onQueue)
        }
    }
}
