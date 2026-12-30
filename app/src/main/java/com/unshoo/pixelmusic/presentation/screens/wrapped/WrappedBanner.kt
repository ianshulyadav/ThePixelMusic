@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.unshoo.pixelmusic.data.preferences.WrappedPeriod
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.StatsViewModel.WrappedPreview
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedUiState
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.MinimalShadows
import com.unshoo.pixelmusic.ui.theme.optionalShadow
import com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow
import java.time.LocalDate

@Composable
internal fun WrappedEntryCard(preview: WrappedPreview?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.primaryContainer
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    val ready = preview?.takeIf { it.minutes > 0 }
    val cardShape = RoundedCornerShape(40.dp)
    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)
    Column(modifier.fillMaxWidth()
        .optionalShadow(cardShadow, cardShape)
        .clip(cardShape).background(bg)
        .clickable(onClick = onClick).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WrappedMonogramBadge(54.dp, ink, bg, 26.sp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.wrapped_hub_title), color = ink, fontFamily = WideDisplayFamily,
                    fontWeight = FontWeight.Black, maxLines = 1, autoSize = TextAutoSize.StepBased(11.sp, 18.sp))
                Text(if (ready == null) stringResource(R.string.wrapped_entry_subtitle)
                    else stringResource(R.string.wrapped_ready_label, ready.period.label),
                    color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(44.dp).background(ink, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.wrapped_entry_cd), tint = bg)
            }
        }
        if (ready != null) {
            Row(Modifier.fillMaxWidth().background(ink.copy(alpha = 0.10f), CircleShape).padding(vertical = 8.dp)) {
                BannerStatColumn(formatNumber(ready.minutes), stringResource(R.string.wrapped_summary_minutes), ink, Modifier.weight(1f))
                BannerStatColumn(ready.days.toString(), stringResource(R.string.wrapped_hub_active_days_label), ink, Modifier.weight(1f))
                BannerStatColumn(ready.songs.toString(), stringResource(R.string.wrapped_hub_songs_label), ink, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun WrappedHomeCard(preview: WrappedPreview, onClick: () -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    val open = {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        onClick()
    }
    if (preview.minutes == 0L) WrappedEntryCard(preview, open, modifier)
    else WrappedBanner(preview.period, preview.minutes, preview.artist, preview.art, open, modifier)
}

/** Monthly and yearly recap cards, history and playback settings. */
@Composable
fun WrappedHubScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val c = MaterialTheme.colorScheme
    val hasPlayer by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.currentSong != null }
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.stablePlayerState.value.currentSong != null)
    val tabsBottom = if (hasPlayer) 84.dp else 6.dp
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ready = (state as? WrappedUiState.Ready)?.data
    val haptics = LocalHapticFeedback.current
    val openStory: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        navController.navigateSafely(Screen.Wrapped.route)
    }
    val prefs by viewModel.settings.collectAsStateWithLifecycle()
    val periods by viewModel.periods.collectAsStateWithLifecycle()
    val selected by viewModel.selection.collectAsStateWithLifecycle()
    var settings by rememberSaveable { mutableStateOf(false) }
    val recapScroll = rememberLazyListState()
    val settingsScroll = rememberLazyListState()
    val compact by remember { androidx.compose.runtime.derivedStateOf {
        recapScroll.firstVisibleItemIndex > 0 || recapScroll.firstVisibleItemScrollOffset > 0
    } }
    Box(
        Modifier.fillMaxSize()
            .background(c.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .background(c.surfaceContainerHigh)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
    ) {
        Column {
            Row(Modifier.fillMaxWidth().background(c.surface).height(64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.wrapped_close))
                }
                if (settings || compact) Text(stringResource(R.string.wrapped_hub_title), Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            androidx.compose.animation.AnimatedVisibility(visible = !settings && !compact) {
                Text(stringResource(R.string.wrapped_hub_title), Modifier.fillMaxWidth().background(c.surface).padding(start = 20.dp, top = 12.dp, bottom = 20.dp),
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }
            Crossfade(settings, modifier = Modifier.background(c.surface), label = "wrappedPages") { showSettings ->
                LazyColumn(
                    state = if (showSettings) settingsScroll else recapScroll,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                        .background(c.surfaceContainerHigh),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = tabsBottom + 88.dp),
                    verticalArrangement = Arrangement.spacedBy(if (showSettings) 0.dp else 16.dp)
                ) {
                    if (showSettings) {
                        wrappedSettings(prefs, viewModel)
                    } else {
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
                                    title = stringResource(R.string.wrapped_first),
                                    body = stringResource(R.string.wrapped_first_body),
                                )
                            }
                            else -> {
                                item("banner") {
                                    if (ready != null) {
                                        WrappedBanner(ready.period, ready.totalMinutes, ready.topArtists.firstOrNull()?.name,
                                            ready.topSongs.firstOrNull()?.artUri, openStory)
                                    } else {
                                        Box(Modifier.fillMaxWidth().height(304.dp), contentAlignment = Alignment.Center) {
                                            ContainedLoadingIndicator()
                                        }
                                    }
                                }
                            }
                        }

                        if (periods.size > 1 || (periods.isNotEmpty() && state == WrappedUiState.Empty)) {
                            item {
                                Text(stringResource(R.string.wrapped_past), style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(periods) { period ->
                                        val active = period == (selected?.takeIf { it.monthly == prefs.monthly } ?: periods.first())
                                        Column(Modifier.width(156.dp).height(138.dp).clip(RoundedCornerShape(28.dp))
                                            .background(if (active && ready != null) c.primaryContainer else c.surface)
                                            .clickable(enabled = !active || ready != null) {
                                                if (active) openStory() else {
                                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    viewModel.select(period)
                                                }
                                            }.padding(16.dp)) {
                                            Text(period.headline(), fontFamily = WideDisplayFamily, fontWeight = FontWeight.Black,
                                                maxLines = 1, autoSize = TextAutoSize.StepBased(16.sp, 36.sp))
                                            if (period.monthly) Text(period.start.year.toString(), style = MaterialTheme.typography.labelLarge)
                                            Spacer(Modifier.weight(1f))
                                            if (active && state == WrappedUiState.Empty) {
                                                Text(stringResource(R.string.wrapped_short), style = MaterialTheme.typography.bodySmall)
                                            } else if (!active) {
                                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                                            } else if (ready != null) {
                                                Icon(Icons.Rounded.PlayArrow, stringResource(R.string.wrapped_entry_cd))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item("privacy") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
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
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tabsBottom + 78.dp).background(
            Brush.verticalGradient(0f to c.surfaceContainerHigh.copy(alpha = 0f), 0.9f to c.surfaceContainerHigh)
        ))
        WrappedTabs(settings, { settings = it }, Modifier.align(Alignment.BottomCenter).padding(bottom = tabsBottom))
    }
}

internal fun WrappedPeriod.headline(): String = if (monthly) {
    start.format(java.time.format.DateTimeFormatter.ofPattern("LLL")).uppercase(java.util.Locale.getDefault())
} else start.year.toString()

@Composable
private fun WrappedBanner(
    period: WrappedPeriod,
    minutes: Long,
    artist: String?,
    art: String?,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = MaterialTheme.colorScheme.tertiaryContainer
    val ink = MaterialTheme.colorScheme.onTertiaryContainer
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

    val bannerShape = RoundedCornerShape(22.dp)
    val bannerShadow = rememberMinimalShadow(MinimalShadows.Card)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .optionalShadow(bannerShadow, bannerShape)
            .clip(bannerShape)
            .background(container)
            .clickable(onClick = onPlay),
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
                .align(Alignment.BottomEnd)
                .offset(x = (-34).dp, y = 42.dp)
                .graphicsLayer { rotationZ = -spin }
                .clip(MaterialShapes.SoftBurst.toShape())
                .background(ink.copy(alpha = 0.08f)),
        )

        Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(128.dp)) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = -spin }
                .clip(MaterialShapes.Cookie9Sided.toShape()).background(ink.copy(alpha = 0.13f))) {
                if (art != null) SmartImage(model = art, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer {
                        rotationZ = spin
                        scaleX = 1.42f
                        scaleY = 1.42f
                    })
                else Icon(Icons.Rounded.MusicNote, null, Modifier.align(Alignment.Center).size(52.dp), tint = ink)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp)) {
            Box(Modifier.height(94.dp)) {
                Text(if (LocalDate.now() < period.next) stringResource(R.string.wrapped_banner_in_progress)
                    else stringResource(R.string.wrapped_recaps), color = container,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.background(ink, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp))
            }
            Text(stringResource(R.string.wrapped_banner_title), color = ink.copy(alpha = 0.75f),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(period.headline(), Modifier.weight(1f, fill = false), color = ink, fontFamily = WideDisplayFamily,
                    fontWeight = FontWeight.Black, autoSize = TextAutoSize.StepBased(22.sp, 54.sp), maxLines = 1)
                if (period.monthly) Text(period.start.year.toString(), color = ink,
                    modifier = Modifier.background(ink.copy(alpha = 0.12f), CircleShape).padding(10.dp, 5.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(listOfNotNull(stringResource(R.string.wrapped_recap_minutes, formatNumber(minutes)), artist)
                .joinToString(" · "), color = ink.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.height(48.dp).background(ink, CircleShape).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, tint = container)
                Text(stringResource(R.string.wrapped_banner_play), color = container,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            .background(c.surface)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(c.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = c.onTertiaryContainer,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = title,
            color = c.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            textAlign = TextAlign.Start,
        )
        Text(
            text = body,
            color = c.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Start,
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
internal val WideDisplayFamily = FontFamily(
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
