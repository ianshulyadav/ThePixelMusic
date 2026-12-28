@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedUiState
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The small "PixelWrapped" row on Listening Stats that opens the PixelWrapped page. */
@Composable
fun WrappedEntryCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(c.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WrappedMonogramBadge(
            size = 48.dp,
            badgeColor = c.onPrimaryContainer,
            letterColor = c.primaryContainer,
            letterSize = 24.sp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.wrapped_hub_title),
                color = c.onPrimaryContainer,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.wrapped_entry_subtitle),
                color = c.onPrimaryContainer.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = stringResource(R.string.wrapped_entry_cd),
            tint = c.onPrimaryContainer,
        )
    }
}

/** The PixelWrapped hub: featured hero recap card, top highlights, yearly recaps, and privacy note. */
@Composable
fun WrappedHubScreen(
    navController: NavController,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val c = MaterialTheme.colorScheme
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ready = (state as? WrappedUiState.Ready)?.data
    val isLoading = state is WrappedUiState.Loading
    val openStory: () -> Unit = { navController.navigateSafely(Screen.Wrapped.route) }
    val spinAngle = if (isLoading) {
        val spin = rememberInfiniteTransition(label = "wrappedRefreshSpin")
        val angle = spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "wrappedRefreshAngle",
        )
        angle
    } else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Top bar: Back | PixelWrapped | Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(
                onClick = { navController.popBackStack() },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.wrapped_close))
            }
            Text(
                text = stringResource(R.string.wrapped_hub_title),
                color = c.onSurface,
                fontFamily = WideDisplayFamily,
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = { viewModel.retry() },
                enabled = !isLoading,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.wrapped_hub_refresh),
                    modifier = Modifier.graphicsLayer { rotationZ = spinAngle?.value ?: 0f },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when (val current = state) {
                is WrappedUiState.Error -> item("error") {
                    WrappedHubMessageCard(
                        title = stringResource(R.string.wrapped_error_title),
                        body = current.message,
                        actionLabel = stringResource(R.string.wrapped_retry),
                        onAction = { viewModel.retry() },
                    )
                }
                WrappedUiState.Empty -> item("empty") {
                    WrappedHubMessageCard(
                        title = stringResource(R.string.wrapped_empty_title),
                        body = stringResource(R.string.wrapped_empty_body),
                    )
                }
                else -> {
                    item("banner") {
                        WrappedBanner(
                            onPlay = openStory,
                            minutes = ready?.totalMinutes,
                            activeDays = ready?.activeDays,
                            uniqueSongs = ready?.uniqueSongs,
                            year = ready?.year,
                            isAllTime = ready?.isAllTime == true,
                            isLoading = isLoading,
                        )
                    }

                    if (ready != null) {
                        item("highlights") { WrappedHighlightsSection(data = ready, onOpenStory = openStory) }
                        item("recap") { YearlyRecapsSection(data = ready, onOpenStory = openStory) }
                    }
                }
            }

            item("privacy") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surfaceContainerLow)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        stringResource(R.string.wrapped_banner_privacy),
                        color = c.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/**
 * Featured hero recap banner: W scalloped monogram, title + current month, circular play button,
 * and an integrated 3-column tonal stats pill (minutes | active days | songs).
 */
@Composable
fun WrappedBanner(
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    minutes: Long? = null,
    activeDays: Int? = null,
    uniqueSongs: Int? = null,
    year: Int? = null,
    isAllTime: Boolean = false,
    isLoading: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val displayYear = year ?: remember { LocalDate.now().year }
    val monthYear = remember(displayYear) {
        val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
        LocalDate.now().withYear(displayYear).format(formatter)
    }
    val container = c.primaryContainer
    val deepContainer = lerp(c.primaryContainer, c.primary, 0.22f)
    val ink = c.onPrimaryContainer
    val subtitle = if (isAllTime) stringResource(R.string.wrapped_all_time) else monthYear

    val motion = rememberInfiniteTransition(label = "bannerShapes")
    val spin by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart),
        label = "bannerSpin",
    )
    val breathe by motion.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(3_600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bannerBreathe",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(container, deepContainer)))
            .clickable(enabled = !isLoading, onClick = onPlay),
    ) {
        Box(
            Modifier
                .size(180.dp)
                .align(Alignment.TopEnd)
                .offset(x = 52.dp, y = (-48).dp)
                .graphicsLayer {
                    rotationZ = spin
                    scaleX = breathe
                    scaleY = breathe
                }
                .clip(MaterialShapes.Clover4Leaf.toShape())
                .background(ink.copy(alpha = 0.10f)),
        )
        Box(
            Modifier
                .size(120.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-36).dp, y = 42.dp)
                .graphicsLayer { rotationZ = -spin }
                .clip(MaterialShapes.SoftBurst.toShape())
                .background(ink.copy(alpha = 0.08f)),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                WrappedMonogramBadge(
                    size = 56.dp,
                    badgeColor = ink,
                    letterColor = container,
                    letterSize = 28.sp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_brand),
                        color = ink,
                        fontFamily = WideDisplayFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        lineHeight = 25.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = subtitle,
                            color = ink.copy(alpha = 0.84f),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!isAllTime) {
                            Text(
                                text = stringResource(R.string.wrapped_banner_in_progress),
                                color = container,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(ink.copy(alpha = 0.90f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ink),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.wrapped_banner_play),
                        tint = container,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            if (isLoading && minutes == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(ink.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ContainedLoadingIndicator(modifier = Modifier.size(40.dp))
                }
            } else if (minutes != null && activeDays != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(22.dp))
                        .background(ink.copy(alpha = 0.12f))
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BannerStatColumn(
                        value = formatNumber(minutes),
                        label = stringResource(R.string.wrapped_summary_minutes),
                        color = ink,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight(0.62f)
                            .background(ink.copy(alpha = 0.18f)),
                    )
                    BannerStatColumn(
                        value = activeDays.toString(),
                        label = stringResource(R.string.wrapped_hub_active_days_label),
                        color = ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (uniqueSongs != null) {
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.62f)
                                .background(ink.copy(alpha = 0.18f)),
                        )
                        BannerStatColumn(
                            value = formatNumber(uniqueSongs.toLong()),
                            label = stringResource(R.string.wrapped_hub_songs_label),
                            color = ink,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerStatColumn(
    value: String,
    label: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            color = color,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            color = color.copy(alpha = 0.78f),
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WrappedHighlightsSection(data: WrappedData, onOpenStory: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val topArtist = data.topArtists.firstOrNull()
    val topSong = data.topSongs.firstOrNull()
    val topGenre = data.topGenres.firstOrNull()
    val personality = remember(data.personality) { personalityInfo(data.personality) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.wrapped_hub_highlights),
            color = c.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        if (topArtist != null || topSong != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                topArtist?.let { artist ->
                    Surface(
                        onClick = onOpenStory,
                        shape = RoundedCornerShape(24.dp),
                        color = c.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (!artist.imageUrl.isNullOrBlank()) {
                                    SmartImage(
                                        model = artist.imageUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        shape = CircleShape,
                                        modifier = Modifier.size(44.dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(c.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Person, null, tint = c.onPrimaryContainer, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.wrapped_card_my_top_artist),
                                    color = c.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = artist.name,
                                    color = c.onSurface,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.wrapped_min_short, artist.minutes),
                                    color = c.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                topSong?.let { song ->
                    Surface(
                        onClick = onOpenStory,
                        shape = RoundedCornerShape(24.dp),
                        color = c.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (!song.artUri.isNullOrBlank()) {
                                    SmartImage(
                                        model = song.artUri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(44.dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(c.secondaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, null, tint = c.onSecondaryContainer, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.wrapped_card_my_top_song),
                                    color = c.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = song.title,
                                    color = c.onSurface,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.wrapped_plays_short, song.plays),
                                    color = c.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Listening personality + top genre pill
        Surface(
            onClick = onOpenStory,
            shape = RoundedCornerShape(24.dp),
            color = c.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(personality.shape.toShape())
                        .background(c.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = personality.icon,
                        contentDescription = null,
                        tint = c.onTertiaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_summary_personality),
                        color = c.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        text = stringResource(personality.title),
                        color = c.onSurface,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (topGenre != null) {
                    Text(
                        text = topGenre.name,
                        color = c.onSecondaryContainer,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun YearlyRecapsSection(data: WrappedData, onOpenStory: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(if (data.isAllTime) R.string.wrapped_all_time else R.string.wrapped_hub_yearly_recaps),
            color = c.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Active year recap tile (modeled on the reference card)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(c.surfaceContainerHigh)
                    .clickable(onClick = onOpenStory),
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = 28.dp, y = 28.dp)
                        .clip(MaterialShapes.SoftBurst.toShape())
                        .background(c.primary.copy(alpha = 0.14f)),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WrappedMonogramBadge(
                            size = 42.dp,
                            badgeColor = c.primaryContainer,
                            letterColor = c.onPrimaryContainer,
                            letterSize = 20.sp,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (data.isAllTime) stringResource(R.string.wrapped_all_time) else data.year.toString(),
                            color = c.onSurface,
                            fontFamily = WideDisplayFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.wrapped_min_short, data.totalMinutes),
                            color = c.onSurface,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(
                                R.string.wrapped_hub_year_meta,
                                formatNumber(data.uniqueSongs.toLong()),
                                data.activeDays,
                            ),
                            color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Companion summary card: total plays, unique artists, longest streak
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(c.surfaceContainerHigh)
                    .clickable(onClick = onOpenStory),
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = 28.dp, y = 28.dp)
                        .clip(MaterialShapes.Flower.toShape())
                        .background(c.tertiary.copy(alpha = 0.14f)),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(MaterialShapes.Puffy.toShape())
                                .background(c.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = c.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = formatNumber(data.totalPlays.toLong()),
                            color = c.onSurface,
                            fontFamily = WideDisplayFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.wrapped_card_plays),
                            color = c.onSurface,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (data.longestStreakDays > 0) {
                                "${stringResource(R.string.wrapped_hub_artists_meta, formatNumber(data.uniqueArtists.toLong()))} · ${stringResource(R.string.wrapped_streak_chip, data.longestStreakDays)}"
                            } else {
                                stringResource(R.string.wrapped_hub_artists_meta, formatNumber(data.uniqueArtists.toLong()))
                            },
                            color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedMonogramBadge(
    size: androidx.compose.ui.unit.Dp,
    badgeColor: androidx.compose.ui.graphics.Color,
    letterColor: androidx.compose.ui.graphics.Color,
    letterSize: androidx.compose.ui.unit.TextUnit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(badgeColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "W",
            color = letterColor,
            fontFamily = WideDisplayFamily,
            fontWeight = FontWeight.Black,
            fontSize = letterSize,
            lineHeight = letterSize,
        )
    }
}

@Composable
private fun WrappedHubMessageCard(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(c.surfaceContainerHigh)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(c.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = c.onPrimaryContainer,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = title,
            color = c.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            color = c.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Button(onClick = onAction, shape = CircleShape) {
                Text(actionLabel)
            }
        }
    }
}

/** Google Sans Flex at its widest, heaviest and roundest: display headings & W badge. */
@OptIn(ExperimentalTextApi::class)
private val WideDisplayFamily = FontFamily(
    Font(
        resId = R.font.gflex_variable,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(900),
            FontVariation.width(140f),
            FontVariation.Setting("ROND", 100f),
        ),
    ),
)
