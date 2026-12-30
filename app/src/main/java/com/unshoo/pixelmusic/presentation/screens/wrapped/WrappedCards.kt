@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.graphics.shapes.RoundedPolygon
import com.google.android.material.color.utilities.Hct
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.meshGradient
import com.unshoo.pixelmusic.presentation.components.optionPress
import com.unshoo.pixelmusic.presentation.utils.CardColorExtractor
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedPersonality
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedSlide
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// ------------------------------------------------------------------ personality

internal data class PersonalityInfo(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val shape: RoundedPolygon,
)

internal fun personalityInfo(p: WrappedPersonality): PersonalityInfo = when (p) {
    WrappedPersonality.LOYALIST -> PersonalityInfo(
        R.string.wrapped_personality_loyalist, R.string.wrapped_personality_loyalist_desc,
        Icons.Rounded.Favorite, MaterialShapes.Cookie12Sided,
    )
    WrappedPersonality.NIGHT_OWL -> PersonalityInfo(
        R.string.wrapped_personality_night_owl, R.string.wrapped_personality_night_owl_desc,
        Icons.Rounded.Bedtime, MaterialShapes.Clover8Leaf,
    )
    WrappedPersonality.EARLY_BIRD -> PersonalityInfo(
        R.string.wrapped_personality_early_bird, R.string.wrapped_personality_early_bird_desc,
        Icons.Rounded.WbSunny, MaterialShapes.Sunny,
    )
    WrappedPersonality.EXPLORER -> PersonalityInfo(
        R.string.wrapped_personality_explorer, R.string.wrapped_personality_explorer_desc,
        Icons.Rounded.Explore, MaterialShapes.SoftBurst,
    )
    WrappedPersonality.GENRE_HOPPER -> PersonalityInfo(
        R.string.wrapped_personality_genre_hopper, R.string.wrapped_personality_genre_hopper_desc,
        Icons.Rounded.Category, MaterialShapes.Flower,
    )
    WrappedPersonality.ON_REPEAT -> PersonalityInfo(
        R.string.wrapped_personality_on_repeat, R.string.wrapped_personality_on_repeat_desc,
        Icons.Rounded.Repeat, MaterialShapes.Cookie9Sided,
    )
    WrappedPersonality.ALL_ROUNDER -> PersonalityInfo(
        R.string.wrapped_personality_all_rounder, R.string.wrapped_personality_all_rounder_desc,
        Icons.Rounded.Tune, MaterialShapes.Puffy,
    )
}

// ------------------------------------------------------------------ card types

internal enum class WrappedCardType(val slide: WrappedSlide, @StringRes val label: Int) {
    INTRO(WrappedSlide.INTRO, R.string.wrapped_label_intro),
    MINUTES(WrappedSlide.MINUTES, R.string.wrapped_label_minutes),
    TOP_SONG(WrappedSlide.TOP_SONG, R.string.wrapped_card_my_top_song),
    TOP_SONGS(WrappedSlide.TOP_SONGS, R.string.wrapped_label_top_songs),
    TOP_ARTIST(WrappedSlide.TOP_ARTIST, R.string.wrapped_card_my_top_artist),
    TOP_ARTISTS(WrappedSlide.TOP_ARTIST, R.string.wrapped_summary_top_artists),
    TOP_ALBUMS(WrappedSlide.TOP_ALBUMS, R.string.wrapped_label_top_albums),
    GENRE(WrappedSlide.GENRES, R.string.wrapped_label_genres),
    CLOCK(WrappedSlide.CLOCK, R.string.wrapped_label_clock),
    HABITS(WrappedSlide.HABITS, R.string.wrapped_label_habits),
    PERSONALITY(WrappedSlide.PERSONALITY, R.string.wrapped_label_personality),
    SUMMARY(WrappedSlide.SUMMARY, R.string.wrapped_label_summary),
}

internal fun cardForSlide(slide: WrappedSlide): WrappedCardType = when (slide) {
    WrappedSlide.TOP_SONG, WrappedSlide.REPEAT -> WrappedCardType.TOP_SONG
    WrappedSlide.TOP_SONGS -> WrappedCardType.TOP_SONGS
    WrappedSlide.DISCOVERY -> WrappedCardType.SUMMARY
    else -> WrappedCardType.entries.first { it.slide == slide }
}

internal fun WrappedData.cardTypes(): List<WrappedCardType> {
    val available = slides
    return WrappedCardType.entries.filter { it.slide in available }
}

@Composable
internal fun cardTitle(type: WrappedCardType): String = stringResource(type.label)

// ------------------------------------------------------------------ share overlay

private const val PRINT_WIDTH = 1080
private const val PRINT_HEIGHT = 1920

/** Only the selected card requests artwork. A shared cover is sampled once per editor session. */
@Composable
private fun rememberArtworkPalettes(
    data: WrappedData, requested: String?, reduced: Boolean,
): Map<String, PosterPalette?> {
    val context = LocalContext.current
    val palettes = remember(data, reduced) { mutableStateMapOf<String, PosterPalette?>() }
    LaunchedEffect(palettes, requested) {
        if (reduced || requested == null || requested in palettes) return@LaunchedEffect
        val cached = CardColorExtractor.peekColorArgb(requested)
        if (cached == null) delay(120) // Skip cold loads while flinging past a page.
        val result = try {
            withTimeoutOrNull(1500L) {
                val argb = cached ?: CardColorExtractor.extractColorArgb(context, requested)
                argb?.let {
                    withContext(Dispatchers.Default) {
                        val seed = Hct.fromInt(it)
                        if (seed.chroma >= 8.0) posterPalette(seed) else null
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            // A cache invalidation can cancel just the shared producer.
            currentCoroutineContext().ensureActive()
            null
        }
        // A completed lookup with no colour uses the theme and must not block Save.
        palettes[requested] = result
    }
    return palettes
}

@Composable
internal fun WrappedShareOverlay(
    data: WrappedData,
    initialCard: WrappedCardType,
    styles: IntArray,
    onStylesChange: (IntArray) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val types = remember(data) { data.cardTypes() }
    val carousel = rememberPagerState(types.indexOf(initialCard).coerceAtLeast(0)) { types.size }
    val page = carousel.currentPage.coerceIn(types.indices)
    val reduced = LocalPerformanceModeEnabled.current
    val current = types[page]
    fun styleOf(type: WrappedCardType) = ShareStyle.entries[styles[type.ordinal]]
    val layers = remember { mutableMapOf<Int, GraphicsLayer>() }
    var busy by remember { mutableStateOf(false) }
    val savedMsg = stringResource(R.string.wrapped_saved_image)
    val saveFailedMsg = stringResource(R.string.wrapped_save_failed)
    val shareText = stringResource(R.string.wrapped_period_share, data.period.label, stringResource(R.string.wrapped_site_url))
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val primary = remember(colors.primary) { posterPalette(Hct.fromInt(colors.primary.toArgb())) }
    val secondary = remember(colors.secondary) { posterPalette(Hct.fromInt(colors.secondary.toArgb())) }
    val tertiary = remember(colors.tertiary) { posterPalette(Hct.fromInt(colors.tertiary.toArgb())) }
    val requested = if (!reduced && styleOf(current) == ShareStyle.AUTO) current.artwork(data) else null
    val artwork = rememberArtworkPalettes(data, requested, reduced)

    fun automatic(type: WrappedCardType): PosterPalette {
        type.artwork(data)?.let { artwork[it] }?.let { return it }
        return when (type) {
            WrappedCardType.MINUTES, WrappedCardType.HABITS, WrappedCardType.TOP_ALBUMS -> tertiary
            WrappedCardType.GENRE, WrappedCardType.CLOCK, WrappedCardType.TOP_ARTISTS -> secondary
            else -> primary
        }
    }
    fun look(type: WrappedCardType): PosterLook {
        val style = styleOf(type)
        return PosterLook(style, type.palette(style, automatic(type)))
    }
    val target = look(current)
    val transition = key(current) { updateTransition(target, label = "Poster format") }
    val exportTarget by rememberUpdatedState(
        if (requested == null || requested in artwork) target else null,
    )

    fun select(style: ShareStyle) {
        if (style == styleOf(current) || busy) return
        onStylesChange(styles.copyOf().apply { this[current.ordinal] = style.ordinal })
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun export(share: Boolean) {
        if (busy || carousel.isScrollInProgress) return
        busy = true
        scope.launch {
            try {
                // Wait for the artwork lookup and its colour transition, including a rapid Auto → Save.
                snapshotFlow {
                    val expected = exportTarget
                    expected != null && expected.style == styleOf(current) &&
                        transition.currentState == expected && !transition.isRunning
                }.first { it }
                withFrameNanos { }
                val bitmap = runCatching {
                    layers[page]?.toImageBitmap()?.asAndroidBitmap()
                }.getOrNull()
                val name = "pixel_wrapped_${data.period.start}_${current.name.lowercase()}"
                val ok = bitmap != null && withContext(Dispatchers.IO) {
                    val pixels = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@withContext false
                    if (share) shareBitmap(context, pixels, name, shareText) else saveBitmap(context, pixels, name)
                }
                haptics.performHapticFeedback(if (ok) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                if (!share || !ok) {
                    Toast.makeText(context, if (ok) savedMsg else saveFailedMsg, Toast.LENGTH_SHORT).show()
                }
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(carousel) {
        snapshotFlow { carousel.currentPage }.drop(1).collect {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    Column(Modifier.fillMaxSize().background(colors.surface).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, stringResource(R.string.wrapped_close), tint = colors.onSurface)
            }
            Text(
                stringResource(R.string.wrapped_share_recap), color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = GoogleSansRounded),
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            FilledTonalIconButton(
                enabled = !busy,
                onClick = { select(ShareStyle.entries.filter { it != styleOf(current) }.random()) },
            ) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.wrapped_shuffle_style))
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val split = maxWidth > maxHeight && maxWidth >= 520.dp
            val controls: @Composable () -> Unit = {
                EditorControls(
                    type = current, style = styleOf(current), page = page, count = types.size,
                    automatic = automatic(current), transition = transition,
                    busy = busy,
                    // Local function references can compare equal after paging and retain the first card.
                    onStyle = { select(it) },
                    onExport = { export(it) },
                )
            }
            val gallery: @Composable (Modifier) -> Unit = { modifier ->
                BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
                    val cardWidth = min(maxWidth - 56.dp, maxHeight * 9f / 16f).coerceAtLeast(1.dp)
                    val inset = (maxWidth - cardWidth) / 2
                    HorizontalPager(
                        state = carousel,
                        modifier = Modifier.fillMaxWidth().height(cardWidth * 16f / 9f),
                        contentPadding = PaddingValues(horizontal = inset),
                        pageSpacing = 10.dp,
                        userScrollEnabled = !busy,
                    ) { index ->
                        val type = types[index]
                        val layer = rememberGraphicsLayer()
                        DisposableEffect(index, layer) {
                            layers[index] = layer
                            onDispose { layers.remove(index) }
                        }
                        val format = if (index == page) transition else updateTransition(look(type), label = "Rest")
                        // Apply carousel transforms outside the printable layer.
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                val distance = abs(carousel.getOffsetDistanceInPages(index)).coerceAtMost(1f)
                                scaleY = if (reduced) 1f else 1f - distance * .085f
                                shape = RoundedCornerShape(if (reduced) 28.dp else (28 + 36 * distance).dp)
                                clip = true
                                alpha = 1f - distance * .46f
                            }.then(if (index == page) Modifier else Modifier.clearAndSetSemantics { }),
                        ) {
                            ShareCanvas(data, type, format, Modifier.printLayer(layer))
                        }
                    }
                }
            }

            if (split) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    gallery(Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                }
            } else {
                val minHeight = 240.dp + 168.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                Column(
                    Modifier.widthIn(max = 580.dp).fillMaxSize()
                        .verticalScroll(rememberScrollState()).height(maxOf(minHeight, maxHeight)),
                ) {
                    gallery(Modifier.fillMaxWidth().weight(1f))
                    controls()
                }
            }
        }
    }
}

/** Measure once in print pixels. The carousel's rounded viewport only affects the scaled copy. */
private fun Modifier.printLayer(layer: GraphicsLayer) =
    layout { measurable, constraints ->
        val child = measurable.measure(Constraints.fixed(PRINT_WIDTH, PRINT_HEIGHT))
        layout(constraints.maxWidth, constraints.maxHeight) {
            child.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = constraints.maxWidth.toFloat() / PRINT_WIDTH
                scaleY = constraints.maxHeight.toFloat() / PRINT_HEIGHT
            }
        }
    }.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }

@Composable
private fun EditorControls(
    type: WrappedCardType, style: ShareStyle, page: Int, count: Int, busy: Boolean,
    automatic: PosterPalette, transition: Transition<PosterLook>,
    onStyle: (ShareStyle) -> Unit, onExport: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalPerformanceModeEnabled.current
    val palette = transition.colors()
    val title = cardTitle(type)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.clearAndSetSemantics {
                contentDescription = title
                stateDescription = "${page + 1} / $count"
                liveRegion = LiveRegionMode.Polite
            },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(count) { i ->
                val width by animateDpAsState(
                    if (page == i) 24.dp else 7.dp,
                    if (reduced) snap() else MaterialTheme.motionScheme.fastSpatialSpec(), label = "Page",
                )
                Box(Modifier.size(width, 7.dp).background(if (page == i) scheme.primary else scheme.outlineVariant, CircleShape))
            }
        }
        FlowRow(
            Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            ShareStyle.entries.forEach { option ->
                val selected = option == style
                val swatch = if (selected) palette else type.palette(option, automatic)
                val auto = option == ShareStyle.AUTO
                val corner by animateDpAsState(
                    if (selected) 12.dp else 24.dp,
                    if (reduced) snap() else MaterialTheme.motionScheme.fastSpatialSpec(), label = "Swatch",
                )
                val label = stringResource(option.label)
                Box(
                    Modifier.widthIn(min = if (auto) 80.dp else 48.dp).heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(corner))
                        .selectable(selected, enabled = !busy, role = Role.RadioButton) { onStyle(option) }
                        .semantics { contentDescription = label }
                        .padding(4.dp).clip(RoundedCornerShape(corner)).meshGradient(swatch.button),
                    contentAlignment = Alignment.Center,
                ) {
                    if (auto) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), swatch.ink)
                            Text(label, color = swatch.ink, style = MaterialTheme.typography.labelLarge)
                        }
                    } else if (selected) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(24.dp), swatch.ink)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false, true).forEach { share ->
                val ink = if (share) palette.ink else scheme.onSurface
                val fill = if (share) Modifier.meshGradient(palette.button) else Modifier.background(scheme.surfaceContainerHighest)
                Row(
                    Modifier.weight(if (share) 1.35f else 1f)
                        .optionPress(ink, enabled = !busy) { onExport(share) }.then(fill)
                        .heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (share) Icons.Rounded.Share else Icons.Rounded.Download, null, Modifier.size(22.dp), ink)
                    Text(
                        stringResource(if (share) R.string.wrapped_share else R.string.wrapped_save),
                        color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun saveBitmap(context: Context, bitmap: Bitmap, name: String): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PixelMusic")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    try {
        resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("no stream")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
    true
}.getOrDefault(false)

private suspend fun shareBitmap(context: Context, bitmap: Bitmap, name: String, text: String): Boolean = runCatching {
    val dir = File(context.cacheDir, "images").apply { mkdirs() }
    val file = File(dir, "$name.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    withContext(Dispatchers.Main) {
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    true
}.getOrDefault(false)

// ------------------------------------------------------------------ summary card

/** The recap card shown on the last story slide. */
@Composable
internal fun SummaryCardContent(data: WrappedData, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val container = if (compact) lerp(c.surfaceContainerHigh, Color.White, 0.04f) else c.surfaceContainer
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(container)
            .padding(if (compact) 14.dp else 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
                contentDescription = null,
                tint = c.primary,
                modifier = Modifier.size(36.dp),
            )
            Text(
                stringResource(R.string.wrapped_period_title, data.period.label),
                color = c.onSurface,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 18.sp else 22.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 12.dp, bottomEnd = 28.dp, bottomStart = 12.dp))
                .background(c.inverseSurface)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmartImage(
                model = data.topSongs.firstOrNull()?.artUri ?: data.topArtists.firstOrNull()?.imageUrl,
                contentDescription = null,
                shape = MaterialShapes.Cookie9Sided.toShape(),
                modifier = Modifier.size(if (compact) 64.dp else 78.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    formatNumber(data.totalMinutes),
                    color = c.inverseOnSurface,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = if (compact) 38.sp else 46.sp,
                    lineHeight = if (compact) 38.sp else 46.sp,
                    maxLines = 1,
                )
                Text(stringResource(R.string.wrapped_summary_minutes), color = c.inverseOnSurface.copy(alpha = 0.8f))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row {
            RankedColumn(
                title = stringResource(R.string.wrapped_summary_top_artists),
                items = data.topArtists.map { it.name },
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            RankedColumn(
                title = stringResource(R.string.wrapped_summary_top_songs),
                items = data.topSongs.map { it.title },
                compact = compact,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        // Full-width rows, so long values such as "The All-Rounder" are never cut off.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            data.topGenres.firstOrNull()?.let { genre ->
                SummaryTile(
                    label = stringResource(R.string.wrapped_summary_top_genre),
                    value = genre.name,
                )
            }
            SummaryTile(
                label = stringResource(R.string.wrapped_summary_personality),
                value = stringResource(personalityInfo(data.personality).title),
            )
        }
    }
}

@Composable
private fun RankedColumn(title: String, items: List<String>, compact: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(modifier) {
        Text(title, color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        items.take(5).forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                Text(
                    "${i + 1}",
                    color = c.primary,
                    fontWeight = FontWeight.Black,
                    fontFamily = GoogleSansRounded,
                    fontSize = if (compact) 13.sp else 15.sp,
                    modifier = Modifier.width(16.dp),
                )
                Text(
                    item,
                    color = c.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 12.sp else 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(c.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = c.onSecondaryContainer.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = c.onSecondaryContainer,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

