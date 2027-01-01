package com.unshoo.pixelmusic.presentation.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.viewmodel.SpotifyImportResult
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

typealias SpotifyImportAction = (
    url: String,
    onProgress: (Int, Int) -> Unit,
    onDone: (Result<SpotifyImportResult>) -> Unit
) -> Unit

enum class QuickImportSource {
    SPOTIFY,
    YOUTUBE,
    YOUTUBE_MUSIC,
    APPLE_MUSIC
}

private val SpotifyGreen = Color(0xFF1DB954)
private val YouTubeRed = Color(0xFFFF0000)
private val AppleRed = Color(0xFFFA2D48)

private data class QuickImportOption(
    val source: QuickImportSource,
    val title: String,
    val subtitle: String,
    val placeholder: String,
    val accent: Color
)

/**
 * Compact Quick Import card used in Cloud Streaming and Accounts (Spotify & YouTube tabs only).
 */
@Composable
fun QuickImportCard(
    modifier: Modifier = Modifier,
    onImportSpotify: SpotifyImportAction,
    onImportYouTube: (url: String, onDone: (Result<String>) -> Unit) -> Unit,
    onSuccess: (playlistId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var selectedSource by remember { mutableStateOf(QuickImportSource.SPOTIFY) }
    var urlText by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val cardShape = AbsoluteSmoothCornerShape(26.dp, 60)

    fun submit() {
        val trimmed = urlText.trim()
        if (trimmed.isBlank()) {
            Toast.makeText(context, context.getString(R.string.ui_message_please_enter_a_valid_playlist_link), Toast.LENGTH_SHORT).show()
            return
        }

        keyboardController?.hide()
        isLoading = true

        fun finish(result: Result<String>, message: String) {
            isLoading = false
            progress = null
            result.fold(
                onSuccess = { id ->
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    urlText = ""
                    onSuccess(id)
                },
                onFailure = { error ->
                    Toast.makeText(context, error.message ?: "Failed to import playlist", Toast.LENGTH_LONG).show()
                }
            )
        }

        when (selectedSource) {
            QuickImportSource.SPOTIFY -> onImportSpotify(trimmed, { done, total ->
                progress = context.getString(R.string.spotify_matching_progress, done, total)
            }) { result ->
                val message = result.getOrNull()?.let {
                    context.getString(R.string.spotify_import_result, it.imported, it.total, it.unmatched, it.duplicates)
                }
                finish(result.map { it.playlistId }, message.orEmpty())
            }
            QuickImportSource.YOUTUBE,
            QuickImportSource.YOUTUBE_MUSIC -> onImportYouTube(trimmed) { result ->
                finish(result, "Playlist imported successfully! Syncing songs...")
            }
            QuickImportSource.APPLE_MUSIC -> {
                finish(Result.failure(IllegalStateException("Apple Music import unavailable")), "")
            }
        }
    }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(
            defaultElevation = com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
                com.unshoo.pixelmusic.ui.theme.MinimalShadows.Card
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.quick_import_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.quick_import_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Tab Buttons: Spotify vs YouTube
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isSpotify = selectedSource == QuickImportSource.SPOTIFY
                val spotifyBg by animateColorAsState(
                    targetValue = if (isSpotify) SpotifyGreen else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "spotifyBg"
                )
                val spotifyContentColor = if (isSpotify) Color.White else MaterialTheme.colorScheme.onSurface

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(spotifyBg)
                        .clickable { selectedSource = QuickImportSource.SPOTIFY }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_spotify),
                        contentDescription = null,
                        tint = if (isSpotify) Color.White else SpotifyGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Spotify",
                        fontWeight = if (isSpotify) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = GoogleSansRounded,
                        fontSize = 14.sp,
                        maxLines = 1,
                        color = spotifyContentColor
                    )
                }

                val isYouTube = selectedSource == QuickImportSource.YOUTUBE
                val ytBg by animateColorAsState(
                    targetValue = if (isYouTube) YouTubeRed else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "ytBg"
                )
                val ytTextColor = if (isYouTube) Color.White else MaterialTheme.colorScheme.onSurface

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ytBg)
                        .clickable { selectedSource = QuickImportSource.YOUTUBE }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isYouTube) {
                        Icon(
                            painter = painterResource(R.drawable.ic_youtube_cutout),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.ic_youtube),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "YouTube",
                        fontWeight = if (isYouTube) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = GoogleSansRounded,
                        fontSize = 14.sp,
                        maxLines = 1,
                        color = ytTextColor
                    )
                }
            }

            Text(
                text = progress ?: when (selectedSource) {
                    QuickImportSource.SPOTIFY -> "Import public playlist from Spotify"
                    QuickImportSource.YOUTUBE,
                    QuickImportSource.YOUTUBE_MUSIC -> "Import public playlist from YT Music"
                    QuickImportSource.APPLE_MUSIC -> "Import public playlist from Apple Music"
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = GoogleSansRounded,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            QuickImportUrlField(
                urlText = urlText,
                onUrlChange = { urlText = it },
                placeholder = when (selectedSource) {
                    QuickImportSource.SPOTIFY -> "https://open.spotify.com/playlist/..."
                    QuickImportSource.YOUTUBE,
                    QuickImportSource.YOUTUBE_MUSIC -> "https://music.youtube.com/playlist?list=..."
                    QuickImportSource.APPLE_MUSIC -> "https://music.apple.com/.../playlist/..."
                },
                isLoading = isLoading,
                isAnyLoading = isLoading,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                accentColor = MaterialTheme.colorScheme.primary,
                buttonContentColor = MaterialTheme.colorScheme.onPrimary,
                onSubmit = { submit() }
            )
        }
    }
}

/**
 * Expandable vertical list layout used in Library → Import Playlist:
 * Spotify, YouTube Music (supports YouTube & YT Music links), and Apple Music.
 */
@Composable
fun QuickImportList(
    modifier: Modifier = Modifier,
    onImportSpotify: SpotifyImportAction,
    onImportYouTube: (url: String, onDone: (Result<String>) -> Unit) -> Unit,
    onImportAppleMusic: SpotifyImportAction? = null,
    onSuccess: (playlistId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var expandedSource by remember { mutableStateOf<QuickImportSource?>(null) }
    var activeImportSource by remember { mutableStateOf<QuickImportSource?>(null) }
    var urlText by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<String?>(null) }
    val isAnyLoading = activeImportSource != null

    val hasAppleMusic = onImportAppleMusic != null
    val options = remember(hasAppleMusic) {
        buildList {
            add(
                QuickImportOption(
                    source = QuickImportSource.SPOTIFY,
                    title = "Spotify",
                    subtitle = "Import public playlist from Spotify",
                    placeholder = "https://open.spotify.com/playlist/...",
                    accent = SpotifyGreen
                )
            )
            add(
                QuickImportOption(
                    source = QuickImportSource.YOUTUBE_MUSIC,
                    title = "YouTube Music",
                    subtitle = "Import public playlist from YouTube or YT Music",
                    placeholder = "https://music.youtube.com/playlist?list=...",
                    accent = YouTubeRed
                )
            )
            if (hasAppleMusic) {
                add(
                    QuickImportOption(
                        source = QuickImportSource.APPLE_MUSIC,
                        title = "Apple Music",
                        subtitle = "Import public playlist from Apple Music",
                        placeholder = "https://music.apple.com/.../playlist/...",
                        accent = AppleRed
                    )
                )
            }
        }
    }

    fun submit(source: QuickImportSource) {
        val trimmed = urlText.trim()
        if (trimmed.isBlank()) {
            Toast.makeText(
                context,
                context.getString(R.string.ui_message_please_enter_a_valid_playlist_link),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        keyboardController?.hide()
        activeImportSource = source

        fun finish(result: Result<String>, message: String) {
            activeImportSource = null
            progress = null
            result.fold(
                onSuccess = { id ->
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    urlText = ""
                    expandedSource = null
                    onSuccess(id)
                },
                onFailure = { error ->
                    Toast.makeText(context, error.message ?: "Failed to import playlist", Toast.LENGTH_LONG).show()
                }
            )
        }

        when (source) {
            QuickImportSource.SPOTIFY -> onImportSpotify(trimmed, { done, total ->
                progress = context.getString(R.string.spotify_matching_progress, done, total)
            }) { result ->
                val message = result.getOrNull()?.let {
                    context.getString(R.string.spotify_import_result, it.imported, it.total, it.unmatched, it.duplicates)
                }
                finish(result.map { it.playlistId }, message.orEmpty())
            }
            QuickImportSource.YOUTUBE,
            QuickImportSource.YOUTUBE_MUSIC -> onImportYouTube(trimmed) { result ->
                finish(result, "Playlist imported successfully! Syncing songs...")
            }
            QuickImportSource.APPLE_MUSIC -> {
                val action = onImportAppleMusic ?: run {
                    finish(Result.failure(IllegalStateException("Apple Music import unavailable")), "")
                    return
                }
                action(trimmed, { done, total ->
                    progress = context.getString(R.string.spotify_matching_progress, done, total)
                }) { result ->
                    val message = result.getOrNull()?.let {
                        context.getString(R.string.spotify_import_result, it.imported, it.total, it.unmatched, it.duplicates)
                    }
                    finish(result.map { it.playlistId }, message.orEmpty())
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        options.forEach { option ->
            val isExpanded = expandedSource == option.source
            val isRowLoading = activeImportSource == option.source
            val interactionSource = remember(option.source) { MutableInteractionSource() }
            val containerColor by animateColorAsState(
                targetValue = if (isExpanded) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "quickImportRowBg_${option.source.name}"
            )
            val chevronRotation by animateFloatAsState(
                targetValue = if (isExpanded) 180f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "quickImportChevron_${option.source.name}"
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = containerColor,
                tonalElevation = 0.dp
            ) {
                // Draw the ripple on the full card Column so it covers the entire rounded Surface
                // (header + expanded input area) without cutting off sharply beneath the header row,
                // while keeping the click target on the header Row so tapping near the URL field
                // doesn't accidentally collapse the card.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .indication(interactionSource = interactionSource, indication = ripple())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                enabled = !isAnyLoading,
                                role = Role.Button
                            ) {
                                if (isExpanded) {
                                    expandedSource = null
                                } else {
                                    if (expandedSource != option.source) urlText = ""
                                    expandedSource = option.source
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(option.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            when (option.source) {
                                QuickImportSource.SPOTIFY -> Icon(
                                    painter = painterResource(R.drawable.ic_spotify),
                                    contentDescription = null,
                                    tint = SpotifyGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                QuickImportSource.YOUTUBE,
                                QuickImportSource.YOUTUBE_MUSIC -> Image(
                                    painter = painterResource(R.drawable.ic_youtube_music),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                QuickImportSource.APPLE_MUSIC -> Image(
                                    painter = painterResource(R.drawable.apple_music),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = GoogleSansRounded,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isRowLoading && progress != null) progress.orEmpty() else option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(chevronRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                        exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                    ) {
                        QuickImportUrlField(
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            urlText = urlText,
                            onUrlChange = { urlText = it },
                            placeholder = option.placeholder,
                            isLoading = isRowLoading,
                            isAnyLoading = isAnyLoading,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            accentColor = option.accent,
                            buttonContentColor = Color.White,
                            onSubmit = { submit(option.source) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickImportUrlField(
    modifier: Modifier = Modifier,
    urlText: String,
    onUrlChange: (String) -> Unit,
    placeholder: String,
    isLoading: Boolean,
    isAnyLoading: Boolean,
    containerColor: Color,
    accentColor: Color,
    buttonContentColor: Color,
    onSubmit: () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = containerColor,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (urlText.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                BasicTextField(
                    value = urlText,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !isAnyLoading,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = GoogleSansRounded
                    ),
                    cursorBrush = SolidColor(accentColor),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onSubmit() }
                    )
                )
            }

            if (urlText.isNotEmpty() && !isAnyLoading) {
                IconButton(
                    onClick = { onUrlChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ui_label_clear),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onSubmit,
                enabled = !isAnyLoading && urlText.isNotBlank(),
                modifier = Modifier.size(36.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = accentColor,
                    contentColor = buttonContentColor,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = buttonContentColor
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.ui_label_import),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
