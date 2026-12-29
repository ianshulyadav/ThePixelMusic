@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.graphics.shapes.RoundedPolygon
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedPersonality
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedSlide
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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

internal enum class WrappedCardType { TOP_ARTIST, TOP_SONG, MINUTES, GENRE, PERSONALITY, SUMMARY }

internal fun cardForSlide(slide: WrappedSlide): WrappedCardType = when (slide) {
    WrappedSlide.TOP_ARTIST -> WrappedCardType.TOP_ARTIST
    WrappedSlide.TOP_SONG, WrappedSlide.REPEAT, WrappedSlide.TOP_SONGS, WrappedSlide.TOP_ALBUMS -> WrappedCardType.TOP_SONG
    WrappedSlide.MINUTES, WrappedSlide.CLOCK, WrappedSlide.HABITS -> WrappedCardType.MINUTES
    WrappedSlide.GENRES -> WrappedCardType.GENRE
    WrappedSlide.PERSONALITY -> WrappedCardType.PERSONALITY
    WrappedSlide.DISCOVERY, WrappedSlide.INTRO, WrappedSlide.SUMMARY -> WrappedCardType.SUMMARY
}

private fun WrappedData.cardTypes(): List<WrappedCardType> = WrappedCardType.entries.filter {
    when (it) {
        WrappedCardType.TOP_ARTIST -> topArtists.isNotEmpty()
        WrappedCardType.TOP_SONG -> topSongs.isNotEmpty()
        WrappedCardType.GENRE -> topGenres.isNotEmpty()
        else -> true
    }
}

@Composable
internal fun cardTitle(type: WrappedCardType): String = stringResource(
    when (type) {
        WrappedCardType.TOP_ARTIST -> R.string.wrapped_card_my_top_artist
        WrappedCardType.TOP_SONG -> R.string.wrapped_card_my_top_song
        WrappedCardType.MINUTES -> R.string.wrapped_card_my_minutes
        WrappedCardType.GENRE -> R.string.wrapped_card_my_genre
        WrappedCardType.PERSONALITY -> R.string.wrapped_card_my_personality
        WrappedCardType.SUMMARY -> R.string.wrapped_card_my_summary
    },
)

// ------------------------------------------------------------------ share overlay

@Composable
internal fun WrappedShareOverlay(
    data: WrappedData,
    initialCard: WrappedCardType,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val types = remember(data) { data.cardTypes() }
    val pager = rememberPagerState(initialPage = types.indexOf(initialCard).coerceAtLeast(0)) { types.size }
    val layers = remember { mutableStateMapOf<Int, GraphicsLayer>() }
    // Every card opens on its first look (the pass card); the chips or the shuffle button change it.
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val styles = remember(types) {
        mutableStateMapOf<WrappedCardType, ShareStyle>().apply {
            types.forEach { put(it, it.stylesAvailable(isDark).first()) }
        }
    }
    // A style the current theme does not offer (Stack after a switch to dark) falls back.
    fun styleOf(type: WrappedCardType): ShareStyle {
        val available = type.stylesAvailable(isDark)
        return styles[type]?.takeIf { it in available } ?: available.first()
    }
    var busy by remember { mutableStateOf(false) }
    val savedMsg = stringResource(R.string.wrapped_saved_image)
    val saveFailedMsg = stringResource(R.string.wrapped_save_failed)
    val shareText = stringResource(R.string.wrapped_period_share, data.period.label, stringResource(R.string.wrapped_site_url))
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    fun export(share: Boolean) {
        val layer = layers[pager.currentPage] ?: return
        if (busy) return
        busy = true
        scope.launch {
            val bitmap = runCatching {
                layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
            val name = "pixel_wrapped_${data.period.start}_${types[pager.currentPage].name.lowercase()}"
            val ok = bitmap != null && withContext(Dispatchers.IO) {
                if (share) shareBitmap(context, bitmap!!, name, shareText) else saveBitmap(context, bitmap!!, name)
            }
            haptics.performHapticFeedback(if (ok) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            if (!share || !ok) {
                Toast.makeText(context, if (ok) savedMsg else saveFailedMsg, Toast.LENGTH_SHORT).show()
            }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceContainerLowest)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.wrapped_close))
            }
            Text(
                stringResource(R.string.wrapped_share_title, cardTitle(types[pager.currentPage])),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = GoogleSansRounded),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = {
                val type = types[pager.currentPage]
                val options = type.stylesAvailable(isDark).filter { it != styleOf(type) }
                if (options.isNotEmpty()) styles[type] = options.random()
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }) {
                Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.wrapped_shuffle_style))
            }
        }

        LaunchedEffect(pager) {
            snapshotFlow { pager.currentPage }.drop(1).collect {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 32.dp),
            pageSpacing = 16.dp,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            val layer = rememberGraphicsLayer()
            SideEffect { layers[page] = layer }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ShareCanvas(
                    data = data,
                    type = types[page],
                    style = styleOf(types[page]),
                    // Rounded only on screen: the recorded picture stays full bleed.
                    modifier = Modifier
                        .clip(RoundedCornerShape(28.dp))
                        .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
                )
            }
        }

        val currentType = types[pager.currentPage]
        Row(
            modifier = Modifier
                .padding(top = 12.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            currentType.stylesAvailable(isDark).forEach { style ->
                FilterChip(
                    selected = styleOf(currentType) == style,
                    onClick = {
                        if (styleOf(currentType) != style) {
                            styles[currentType] = style
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    label = { Text(stringResource(style.labelRes())) },
                    shape = CircleShape,
                )
            }
        }

        Row(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(types.size) { i ->
                Box(
                    Modifier
                        .height(8.dp)
                        .width(if (i == pager.currentPage) 22.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (i == pager.currentPage) colors.primary else colors.outlineVariant),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = { export(share = false) },
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Icon(Icons.Rounded.Download, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.wrapped_save))
            }
            Button(
                onClick = { export(share = true) },
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1.4f)
                    .height(56.dp),
            ) {
                Icon(Icons.Rounded.Share, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.wrapped_share))
            }
        }
    }
}

@StringRes
private fun ShareStyle.labelRes(): Int = when (this) {
    ShareStyle.PASS -> R.string.wrapped_style_pass
    ShareStyle.AURA -> R.string.wrapped_style_aura
    ShareStyle.STACK -> R.string.wrapped_style_stack
    ShareStyle.SPOTLIGHT -> R.string.wrapped_style_spotlight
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

/** The recap card shown on the last slide and as the "My Wrapped" share card. */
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

