package com.unshoo.pixelmusic.presentation.components.cards

import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import com.unshoo.pixelmusic.presentation.components.FeedTint
import com.unshoo.pixelmusic.presentation.components.LocalFeedTint
import com.unshoo.pixelmusic.presentation.components.rememberFeedTintProgressState
import com.unshoo.pixelmusic.presentation.components.LocalFeedArtworkMotion
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCompactListTargetSize
import com.unshoo.pixelmusic.presentation.components.bounceClick
import com.unshoo.pixelmusic.presentation.utils.CardColorExtractor
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.MinimalShadows
import com.unshoo.pixelmusic.ui.theme.generateColorSchemeFromSeed
import com.unshoo.pixelmusic.ui.theme.optionalShadow
import com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// ──────────────────────────────────────────────────────────────────────────────
// OOP Pillar 1 (Abstraction) & Pillar 2 (Encapsulation) — Shared Contracts
// ──────────────────────────────────────────────────────────────────────────────

/**
 * Common read-only contract for cards rendered on Home, Explore, and category rails.
 * Keeps UI components independent of ViewModels and database/network entities (DIP & LSP).
 */
@Immutable
interface MediaCardData {
    val key: String
    val title: String
    val subtitle: String
    val artworkUrl: String?
    val badge: String? get() = null
}

/**
 * Lightweight playback overlay passed separately from [MediaCardData] so track switches
 * do not force rebuilding entire card lists (SRP & recomposition isolation).
 */
@Immutable
data class CardPlaybackState(
    val isCurrent: Boolean = false,
    val isPlaying: Boolean = false,
)

/**
 * Encapsulated derived palette for tinted media cards. Computed once per `(argb, style, isDark)`
 * and reused everywhere instead of repeating tonal math across cards.
 */
@Immutable
data class CardPalette(
    val container: Color,
    val content: Color,
    val subContent: Color,
    val accent: Color,
    val onAccent: Color,
)

// ──────────────────────────────────────────────────────────────────────────────
// OOP Pillar 3 (Inheritance / Sealed Subtypes) — Header Actions & Card Layouts
// ──────────────────────────────────────────────────────────────────────────────

sealed interface SectionHeaderAction {
    val onClick: () -> Unit

    data class Arrow(
        override val onClick: () -> Unit,
        val enabled: Boolean = true,
        val contentDescription: String? = null,
    ) : SectionHeaderAction

    data class Label(
        val text: String,
        override val onClick: () -> Unit,
        val withPlayIcon: Boolean = false,
    ) : SectionHeaderAction
}

// ──────────────────────────────────────────────────────────────────────────────
// DP-style Memoization Caches (eliminating overlapping subproblems & GC churn)
// ──────────────────────────────────────────────────────────────────────────────

/** Pre-allocated shapes reused across lists and pills to avoid per-frame allocations. */
object SharedShapeTokens {
    val PillFull: Shape = RoundedCornerShape(29.dp)
    val PillPlaying: Shape = RoundedCornerShape(14.dp)
    val TrackRowSingle: Shape = RoundedCornerShape(18.dp)
    val TrackRowTop: Shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    val TrackRowMiddle: Shape = RoundedCornerShape(8.dp)
    val TrackRowBottom: Shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    val TrackArt: Shape = RoundedCornerShape(12.dp)
    val SquareCard: Shape = RoundedCornerShape(24.dp)
    val SquareCardArt: Shape = RoundedCornerShape(18.dp)
    val HeaderActionPill: Shape = RoundedCornerShape(18.dp)
}

/**
 * Memoizes art-seeded Material colour schemes and derived [CardPalette] instances.
 * Shared across Home, Explore, Library, and Podcasts so overlapping artwork URLs solve
 * palette derivation once off the main thread.
 */
object ArtworkCardPaletteCache {
    private data class PaletteKey(val argb: Int, val styleOrdinal: Int, val isDark: Boolean)

    // Serialize cold HCT solves so several cards appearing together don't occupy all CPU cores.
    private val paletteDispatcher = Dispatchers.Default.limitedParallelism(1)
    private val schemeCache = LruCache<Long, ColorSchemePair>(320)
    private val paletteCache = LruCache<PaletteKey, CardPalette>(384)

    fun peekPalette(argb: Int, style: AlbumArtPaletteStyle, isDark: Boolean): CardPalette? =
        paletteCache.get(PaletteKey(argb, style.ordinal, isDark))

    suspend fun resolvePaletteAsync(
        argb: Int,
        style: AlbumArtPaletteStyle,
        isDark: Boolean,
    ): CardPalette {
        peekPalette(argb, style, isDark)?.let { return it }
        return withContext(paletteDispatcher) {
            paletteFor(argb, style, isDark)
        }
    }

    fun schemeFor(argb: Int, style: AlbumArtPaletteStyle): ColorSchemePair {
        val key = (argb.toLong() shl 32) or (style.ordinal.toLong() and 0xFFFF_FFFFL)
        return schemeCache.get(key) ?: generateColorSchemeFromSeed(Color(argb), style).also {
            schemeCache.put(key, it)
        }
    }

    fun paletteFor(argb: Int, style: AlbumArtPaletteStyle, isDark: Boolean): CardPalette {
        val key = PaletteKey(argb, style.ordinal, isDark)
        paletteCache.get(key)?.let { return it }
        val pair = schemeFor(argb, style)
        val scheme = if (isDark) pair.dark else pair.light
        return CardPalette(
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            subContent = scheme.onPrimaryContainer.copy(alpha = 0.78f),
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
        ).also { paletteCache.put(key, it) }
    }
}

/**
 * Resolves a cached [CardPalette] for [artworkUrl] without main-thread colour-scheme generation
 * or per-frame animations during scroll:
 * - Warm hits return synchronously on the first frame (zero recomposition, zero LaunchedEffect).
 * - Cold misses stay on neutral `surfaceContainerHigh`, debounce briefly during fast flings,
 *   and run both palette extraction (IO) and HCT scheme generation (Default) off the UI thread.
 */
@Composable
fun rememberSharedCardPalette(
    artworkUrl: String?,
    style: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
): CardPalette = rememberSharedCardPaletteState(artworkUrl, style).value

/** Draw-phase consumers can observe a cold tint transition without recomposing the card. */
@Composable
internal fun rememberSharedCardPaletteState(
    artworkUrl: String?,
    style: AlbumArtPaletteStyle,
): State<CardPalette> {
    val isDark = LocalPixelMusicDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val fallback = remember(scheme) {
        CardPalette(
            container = scheme.surfaceContainerHigh,
            content = scheme.onSurface,
            subContent = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
        )
    }
    val tint = LocalFeedTint.current
    if (tint == FeedTint.Disabled || artworkUrl.isNullOrBlank()) return rememberUpdatedState(fallback)
    val initialPalette = remember(artworkUrl, style, isDark) {
        val cachedArgb = CardColorExtractor.peekColorArgb(artworkUrl)
        if (cachedArgb != null) ArtworkCardPaletteCache.peekPalette(cachedArgb, style, isDark) else null
    }
    if (initialPalette != null) return rememberUpdatedState(initialPalette)

    var resolvedPalette by remember(artworkUrl, style, isDark) { mutableStateOf<CardPalette?>(null) }
    if (resolvedPalette == null) {
        val motion = LocalFeedArtworkMotion.current
        LaunchedEffect(artworkUrl, style, isDark, motion) {
            motion?.awaitPaletteWindow()
            val cachedArgb = CardColorExtractor.peekColorArgb(artworkUrl)
            val argb = if (cachedArgb != null) {
                cachedArgb
            } else {
                // Short debounce cancels extraction when the user flings straight past a card.
                delay(120L)
                motion?.awaitPaletteWindow()
                CardColorExtractor.extractColorArgb(context, artworkUrl)
            }
            if (argb != null) {
                motion?.awaitPaletteWindow()
                val palette = ArtworkCardPaletteCache.resolvePaletteAsync(argb, style, isDark)
                motion?.awaitPaletteWindow()
                resolvedPalette = palette
            }
        }
    }
    val palette = resolvedPalette ?: return rememberUpdatedState(fallback)
    if (tint != FeedTint.Blend || palette == fallback) return rememberUpdatedState(palette)
    val progress = rememberFeedTintProgressState(artworkUrl, style, isDark)
    return remember(progress, fallback, palette) {
        derivedStateOf {
            val t = progress.value
            if (t >= 1f) return@derivedStateOf palette
            fun blend(from: Color, to: Color) = androidx.compose.ui.graphics.lerp(from, to, t)
            CardPalette(
                blend(fallback.container, palette.container),
                blend(fallback.content, palette.content),
                blend(fallback.subContent, palette.subContent),
                blend(fallback.accent, palette.accent),
                blend(fallback.onAccent, palette.onAccent),
            )
        }
    }
}

/** Shared pill width-bucket table used by both Quick Picks and Recently Played. */
object SongPillMetrics {
    val Height: Dp = 58.dp
    val ArtSize: Dp = 38.dp
    val Spacing: Dp = 10.dp
    val WidthSteps: List<Dp> = listOf(148.dp, 166.dp, 184.dp, 202.dp, 220.dp)

    fun widthFor(title: String, artist: String): Dp {
        val weighted = title.trim().length + artist.trim().length * 0.55f
        val step = when {
            weighted < 18f -> 0
            weighted < 28f -> 1
            weighted < 40f -> 2
            weighted < 54f -> 3
            else -> 4
        }
        return WidthSteps[step.coerceIn(0, WidthSteps.lastIndex)]
    }
}

/** Thread-local cached date formatters to eliminate per-row SimpleDateFormat/Calendar allocations. */
object DateLabelFormatter {
    private val sameYearFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMMM d", Locale.getDefault())
    }
    private val otherYearFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    }
    private val calendarHolder = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    fun formatMonthDay(timestampMs: Long, nowMs: Long): String {
        val cal = calendarHolder.get() ?: Calendar.getInstance()
        cal.timeInMillis = timestampMs
        val year = cal.get(Calendar.YEAR)
        cal.timeInMillis = nowMs
        val thisYear = cal.get(Calendar.YEAR)
        val formatter = if (year == thisYear) sameYearFormat.get() else otherYearFormat.get()
        return formatter?.format(Date(timestampMs)).orEmpty()
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// OOP Pillar 4 (Polymorphism) — Shared Reusable Composables
// ──────────────────────────────────────────────────────────────────────────────

/** Single section header shared across Home and Explore rails (replaces 5+ inline copies). */
@Composable
fun SharedSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: SectionHeaderAction? = null,
    horizontalPadding: Dp = 16.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        when (action) {
            is SectionHeaderAction.Arrow -> {
                FilledIconButton(
                    modifier = Modifier
                        .height(40.dp)
                        .width(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.secondary,
                    ),
                    enabled = action.enabled,
                    onClick = action.onClick,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = action.contentDescription,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            is SectionHeaderAction.Label -> {
                Row(
                    modifier = Modifier
                        .clip(SharedShapeTokens.HeaderActionPill)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = action.onClick)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (action.withPlayIcon) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = action.text,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
            null -> Unit
        }
    }
}

/**
 * Shared compact pill card for Quick Picks and Recently Played.
 * Uses cached [CardPalette] and pre-allocated shapes with zero per-pill `animate*AsState`
 * allocations during initial composition or fast scrolling.
 */
@Composable
fun MediaPillCard(
    item: MediaCardData,
    width: Dp,
    playback: CardPlaybackState,
    palette: CardPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = if (playback.isCurrent) SharedShapeTokens.PillPlaying else SharedShapeTokens.PillFull
    val containerColor = if (playback.isCurrent) palette.accent else palette.container
    val contentColor = if (playback.isCurrent) palette.onAccent else palette.content
    val artStartPadding = (SongPillMetrics.Height - SongPillMetrics.ArtSize) / 2
    val pillShadow = rememberMinimalShadow(MinimalShadows.Subtle)

    Row(
        modifier = modifier
            .width(width)
            .height(SongPillMetrics.Height)
            .optionalShadow(pillShadow, shape)
            .background(containerColor, shape)
            .bounceClick(scaleDown = 0.96f, onClick = onClick)
            .padding(start = artStartPadding, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmartImage(
            model = item.artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            shape = CircleShape,
            targetSize = SmartImageCompactListTargetSize,
            placeholderResId = 0,
            errorResId = 0,
            crossfadeDurationMillis = 0,
            modifier = Modifier.size(SongPillMetrics.ArtSize),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Lightweight track row for Explore / non-library rails (Interface Segregation Principle):
 * avoids constructing fake `Song` entities or subscribing every visible row to
 * `OfflineAudioResolver.downloadedIds`.
 */
@Composable
fun MediaTrackRow(
    item: MediaCardData,
    playback: CardPlaybackState,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = when {
        playback.isCurrent -> SharedShapeTokens.TrackRowSingle
        isFirst && isLast -> SharedShapeTokens.TrackRowSingle
        isFirst -> SharedShapeTokens.TrackRowTop
        isLast -> SharedShapeTokens.TrackRowBottom
        else -> SharedShapeTokens.TrackRowMiddle
    }
    val container = if (playback.isCurrent) scheme.primaryContainer else scheme.surfaceContainerHigh
    val titleColor = if (playback.isCurrent) scheme.onPrimaryContainer else scheme.onSurface
    val subColor = if (playback.isCurrent) scheme.onPrimaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant
    val rowShadow = rememberMinimalShadow(MinimalShadows.Subtle)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .optionalShadow(rowShadow, shape)
            .background(container, shape)
            .bounceClick(onLongClick = onMoreClick, onClick = onClick)
            .padding(start = 8.dp, end = if (onMoreClick != null) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SmartImage(
            model = item.artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            shape = if (playback.isCurrent) CircleShape else SharedShapeTokens.TrackArt,
            targetSize = SmartImageCompactListTargetSize,
            crossfadeDurationMillis = 0,
            modifier = Modifier.size(46.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = if (playback.isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (playback.isCurrent) {
            SharedEqualizerIcon(
                isPlaying = playback.isPlaying,
                color = scheme.primary,
                modifier = Modifier.size(width = 16.dp, height = 14.dp),
            )
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = null,
                    tint = subColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Lightweight 3-bar equalizer driven by a single [rememberInfiniteTransition] and [Canvas]
 * instead of spawning multiple Animatable coroutines per visible row.
 */
@Composable
fun SharedEqualizerIcon(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val phase = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "shared_eq")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shared_eq_phase",
        )
        value
    } else {
        0.35f
    }

    Canvas(modifier = modifier) {
        val barCount = 3
        val gap = size.width * 0.16f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        for (i in 0 until barCount) {
            val fraction = if (isPlaying) {
                val wave = ((phase + i * 0.33f) % 1f)
                0.28f + 0.72f * (1f - abs(wave * 2f - 1f))
            } else {
                if (i == 1) 0.55f else 0.30f
            }
            val barHeight = (size.height * fraction).coerceAtLeast(barWidth)
            drawRoundRect(
                color = color,
                topLeft = Offset(x = i * (barWidth + gap), y = size.height - barHeight),
                size = Size(width = barWidth, height = barHeight),
                cornerRadius = radius,
            )
        }
    }
}
