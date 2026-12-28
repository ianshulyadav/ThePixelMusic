@file:Suppress("EXPERIMENTAL_API_USAGE", "EXPERIMENTAL_API_USAGE_ERROR", "EXPERIMENTAL_IS_NOT_ENABLED")
package com.unshoo.pixelmusic.presentation.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.unshoo.pixelmusic.utils.ShareLinks
import androidx.compose.foundation.text.TextAutoSize
import dev.shreyaspatil.capturable.capturable
import dev.shreyaspatil.capturable.controller.rememberCaptureController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Lyrics
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.DarkColorScheme
import com.unshoo.pixelmusic.ui.theme.LightColorScheme
import com.google.android.material.color.utilities.Hct
import com.unshoo.pixelmusic.presentation.components.blur.ArtworkGaussianBlur
import com.unshoo.pixelmusic.presentation.components.blur.BlurredArtworkImage
import com.unshoo.pixelmusic.presentation.viewmodel.ThemeStateHolder
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.io.File
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import android.os.Build
import androidx.compose.ui.draw.drawBehind
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.snapchat.kit.sdk.SnapCreative
import com.snapchat.kit.sdk.creative.models.SnapPhotoContent

// Landing page: install / learn about PixelMusic (fallback share link for local-only songs).
private const val GITHUB_LINK = com.unshoo.pixelmusic.utils.ShareLinks.SITE + "/"
private const val SNAPCHAT_PACKAGE = "com.snapchat.android"
private const val INSTAGRAM_PACKAGE = "com.instagram.android"

@Volatile
private var cachedShareAppIcons: Pair<ImageBitmap?, ImageBitmap?>? = null

internal enum class ShareThemeStyle {
    DYNAMIC_PALETTE, SOOTHING_GRADIENT, BLURRED_ARTWORK, MIDNIGHT_MINIMAL, VIBRANT_GLOW
}

/**
 * Utility to clean raw LRC lyric timestamps and metadata headers
 */
object LyricCleaner {
    internal fun shareLines(lyrics: Lyrics?, raw: String?): List<String> {
        val synced = lyrics?.synced.orEmpty().mapNotNull { it.line.trim().takeIf(String::isNotEmpty) }
        if (synced.isNotEmpty()) return synced
        return lyrics?.plain.orEmpty().mapNotNull { it.trim().takeIf(String::isNotEmpty) }
            .ifEmpty { clean(raw) }
    }

    fun clean(rawLyrics: String?): List<String> {
        if (rawLyrics.isNullOrBlank()) return emptyList()
        // Strip metadata headers like [ti:Title], [ar:Artist], or [offset:0]
        val noMeta = rawLyrics.replace(Regex("(?m)^\\[[a-zA-Z]+:.*\\]\\r?\\n?"), "")
        // Strip timestamp tags like [00:12.34], [01:23], [00:12.345] or empty brackets
        val noTimestamps = noMeta.replace(Regex("\\[\\d{2}:\\d{2}(?:\\.\\d{1,3})?\\]"), "")
        return noTimestamps.lines()
            .map { it.trim() }
            // Filter out blank lines and noise starting with bracket tags
            .filter { it.isNotEmpty() && !it.startsWith("[") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ShareCardContent(
    onClose: () -> Unit,
    positionMs: Long,
    playing: Boolean,
    song: Song,
    colorScheme: ColorScheme = MaterialTheme.colorScheme,
    lyrics: Lyrics?,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val entryPoint = remember(appContext) {
        EntryPointAccessors.fromApplication(appContext, ShareBottomSheetEntryPoint::class.java)
    }
    val themeStateHolder = entryPoint.themeStateHolder()
    val artUri = song.albumArtUriString.orEmpty()
    val albumColorSchemeFlow = remember(themeStateHolder, artUri) {
        themeStateHolder.getAlbumColorSchemeFlow(artUri)
    }
    val albumColorSchemeState by albumColorSchemeFlow.collectAsStateWithLifecycle()
    val activePlayerSchemePair by themeStateHolder.currentAlbumArtColorSchemePair.collectAsStateWithLifecycle()
    val activePlayerArtUri by themeStateHolder.currentAlbumArtUri.collectAsStateWithLifecycle()
    val resolvedAlbumColorScheme = remember(albumColorSchemeState, activePlayerSchemePair, activePlayerArtUri, artUri) {
        albumColorSchemeState ?: activePlayerSchemePair?.takeIf { artUri.isNotBlank() && activePlayerArtUri == artUri }
    }
    val fallbackDarkScheme = remember(colorScheme) {
        if (colorScheme.surface.luminance() < 0.5f) colorScheme else DarkColorScheme
    }
    val userPreferencesRepository = remember(entryPoint) { entryPoint.userPreferencesRepository() }
    val useBlurEffects by userPreferencesRepository.effectiveBlurEffectsFlow.collectAsStateWithLifecycle(initialValue = false)
    val performanceModeEnabled = com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current
    val storyCardBlurEnabled by userPreferencesRepository.storyCardBlurEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val isStoryCardBlurActive = !performanceModeEnabled && useBlurEffects && storyCardBlurEnabled
    val scope = rememberCoroutineScope()
    var lyricsMode by remember(song.id) { mutableStateOf(false) }
    var isCardDark by remember { mutableStateOf(true) }
    var activeThemeStyle by remember { mutableStateOf(ShareThemeStyle.DYNAMIC_PALETTE) }
    // Only parse when Share is open. Never reuse the last song's line indices on a track change.
    val lines by key(song.id) {
        produceState<List<String>>(emptyList(), song.lyrics, lyrics) {
            value = withContext(Dispatchers.Default) { LyricCleaner.shareLines(lyrics, song.lyrics) }
        }
    }
    var selection by remember(song.id, lines) { mutableStateOf(lines.indices.take(3)) }
    var picking by remember(song.id) { mutableStateOf(false) }
    val selected = remember(selection, lines) { selection.mapNotNull(lines::getOrNull) }
    val musicUrl = remember(song.youtubeId, song.id, song.contentUriString) {
        ShareLinks.musicUrl(song.youtubeId, song.id, song.contentUriString)
    }
    val installedApps by produceState(cachedShareAppIcons ?: (null to null), appContext) {
        val loaded = withContext(Dispatchers.IO) {
            installedIcon(appContext, SNAPCHAT_PACKAGE) to installedIcon(appContext, INSTAGRAM_PACKAGE)
        }
        cachedShareAppIcons = loaded
        value = loaded
    }
    val (snap, instagram) = installedApps
    val darkScheme = resolvedAlbumColorScheme?.dark ?: fallbackDarkScheme
    var isCapturing by remember { mutableStateOf(false) }
    val captureController = rememberCaptureController()

    fun copyLink(link: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(song.title, link))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.share_link_copied, Toast.LENGTH_SHORT).show()
    }

    fun captureAndShare(action: suspend (Bitmap) -> Unit) {
        if (isCapturing) return
        isCapturing = true
        scope.launch {
            try {
                val bitmap = captureController.captureAsync().await().asAndroidBitmap()
                val scaled = withContext(Dispatchers.Default) {
                    Bitmap.createScaledBitmap(bitmap, 1080, 1920, true)
                }
                action(scaled)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                android.util.Log.e("ShareBottomSheet", "Could not share card", e)
                Toast.makeText(context, R.string.ui_message_failed_to_capture_card, Toast.LENGTH_SHORT).show()
            } finally {
                isCapturing = false
            }
        }
    }

    fun shareFile(action: (File) -> Unit) = captureAndShare { bitmap ->
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share_cards").also { it.mkdirs() }
            File.createTempFile("pixelmusic_", ".png", dir).also { file ->
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            }
        }
        action(file)
    }

    fun uriFor(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    val colors = if (colorScheme.surface.luminance() < 0.5f) darkScheme
        else resolvedAlbumColorScheme?.light ?: colorScheme
    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = picking && lines.isNotEmpty(),
                transitionSpec = {
                    if (performanceModeEnabled) fadeIn(tween(100)) togetherWith fadeOut(tween(80))
                    else fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "shareLyricsEditor",
            ) { editing ->
                if (editing) {
                    LyricsPicker(lines, selection, onCancel = { picking = false }) {
                        selection = it
                        lyricsMode = true
                        picking = false
                    }
                } else {
                    val showLyrics = lyricsMode && selected.isNotEmpty()
                    ShareStudio(
                        title = song.title,
                        dark = isCardDark,
                        onDarkChange = { isCardDark = it },
                        hasLyrics = lines.isNotEmpty(),
                        lyricsMode = showLyrics,
                        onModeChange = { lyricsMode = it },
                        onClose = onClose,
                        preview = {
                            // A single capture node survives theme and mode changes. Its artwork uses
                            // fixed proportions while all surrounding controls respect system font size.
                            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                val width = minOf(maxWidth, maxHeight * (9f / 16f), 320.dp)
                                val artDensity = with(LocalDensity.current) { width.toPx() / 240f }
                                if (artDensity > 0f) {
                                    Box(Modifier.width(width).aspectRatio(9f / 16f).clip(RoundedCornerShape(22.dp))) {
                                        CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(artDensity, 1f)) {
                                            ShareableCard(
                                                modifier = Modifier.fillMaxSize().capturable(captureController),
                                                positionMs = positionMs,
                                                playing = playing,
                                                song = song,
                                                isLyricsMode = showLyrics,
                                                selectedLyrics = selected,
                                                themeStyle = activeThemeStyle,
                                                colorScheme = colors,
                                                albumColorScheme = resolvedAlbumColorScheme,
                                                isCardDark = isCardDark,
                                                isBlurEnabled = isStoryCardBlurActive,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        tools = {
                            ShareThemePicker(
                                scheme = darkScheme,
                                artwork = song.albumArtUriString,
                                theme = activeThemeStyle,
                                selectedLineCount = if (showLyrics) selection.size else 0,
                                onSelectLyrics = { picking = true },
                            ) { activeThemeStyle = it }
                            ShareActions(
                                snap = snap, instagram = instagram,
                                canCopyMusic = musicUrl != null,
                                canCopyApp = ShareLinks.isShareable(song),
                                onCopyMusic = { musicUrl?.let(::copyLink) },
                                onCopyApp = { copyLink(ShareLinks.forSong(song)) },
                                onSnap = { shareFile { shareToSnapchat(context, it, ShareLinks.forSong(song)) } },
                                onInstagram = {
                                    shareFile { file ->
                                        val top = when (activeThemeStyle) {
                                            ShareThemeStyle.SOOTHING_GRADIENT -> darkScheme.primary
                                            ShareThemeStyle.MIDNIGHT_MINIMAL -> darkScheme.surfaceContainerLowest
                                            else -> darkScheme.primaryContainer
                                        }
                                        shareToInstagramStory(context, uriFor(file), top.toInstagramHex(),
                                            darkScheme.surfaceContainerLowest.toInstagramHex())
                                    }
                                },
                                onSave = {
                                    captureAndShare { bitmap ->
                                        saveStory(context, bitmap)
                                        Toast.makeText(context, R.string.share_card_saved, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onMore = {
                                    shareFile { file ->
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uriFor(file))
                                            putExtra(Intent.EXTRA_TEXT,
                                                "${song.title} — ${song.displayArtist}\n🎵 ${ShareLinks.forSong(song)}")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_sheet_chooser_title)))
                                    }
                                }
                            )
                        },
                    )
                }
            }
            if (isCapturing) {
                Box(Modifier.matchParentSize().background(colors.scrim.copy(alpha = 0.24f))
                    .clickable(interactionSource = null, indication = null) {}, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

private fun installedIcon(context: Context, name: String): ImageBitmap? = try {
    context.packageManager.getApplicationIcon(name).toBitmap(120, 120).asImageBitmap()
} catch (_: PackageManager.NameNotFoundException) {
    null
} catch (_: SecurityException) {
    null
}

private suspend fun saveStory(context: Context, bitmap: Bitmap) = withContext(Dispatchers.IO) {
    val images = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "PixelMusic_${System.currentTimeMillis()}.png")
        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/png")
        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PixelMusic")
        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = checkNotNull(resolver.insert(images, values))
    try {
        checkNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        values.clear()
        values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) > 0)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

// Shareable Card Composable (9:16 captures)
// ────────────────────────────────────────────────────────────────────────────
@Composable
private fun ShareableCard(
    modifier: Modifier = Modifier,
    positionMs: Long,
    playing: Boolean,
    song: Song,
    isLyricsMode: Boolean,
    selectedLyrics: List<String>,
    themeStyle: ShareThemeStyle,
    colorScheme: ColorScheme,
    albumColorScheme: ColorSchemePair?,
    isCardDark: Boolean = true,
    isBlurEnabled: Boolean = false,
) {
    val cardRatio = 9f / 16f
    val isInputDark = colorScheme.surface.luminance() < 0.5f
    val darkScheme = albumColorScheme?.dark ?: if (isInputDark) colorScheme else DarkColorScheme
    val lightScheme = albumColorScheme?.light ?: if (!isInputDark) colorScheme else LightColorScheme

    // Outer card background is ALWAYS dark & rich for Instagram / Snapchat share cards
    val bgScheme = darkScheme
    val primaryColor = bgScheme.primary
    val secondaryColor = bgScheme.secondary
    val surfaceContainerLowest = bgScheme.surfaceContainerLowest

    // Inner song mini card theme (switchable between Light and Dark palette)
    val activeCardScheme = if (isCardDark) darkScheme else lightScheme

    // Full-bleed 9:16 rectangular canvas for crisp exports (preview wrapper handles rounding).
    Box(
        modifier = modifier
            .aspectRatio(cardRatio)
    ) {
        // ── 1. Outer Background (Always Dark & Dynamic) ─────────────────────
        // Song card: themeStyle dynamic dark bg
        val primaryContainer = bgScheme.primaryContainer
        val secondaryContainer = bgScheme.secondaryContainer

        when (themeStyle) {
            ShareThemeStyle.DYNAMIC_PALETTE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryContainer, surfaceContainerLowest)
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(primaryColor.copy(alpha = 0.45f), Color.Transparent),
                                    radius = 700f
                                )
                            )
                    )
                }
            }
            ShareThemeStyle.SOOTHING_GRADIENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryContainer, secondaryContainer, surfaceContainerLowest)
                            )
                        )
                )
            }
            ShareThemeStyle.BLURRED_ARTWORK -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    ShareBackdrop(song.albumArtUriString, 48, Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 1.08f
                        scaleY = 1.08f
                        alpha = 0.90f
                    })
                    // Atmospheric subtle depth tint so the artwork is clearly recognizable and visible
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.16f))
                    )
                    // Gradient scrim only at top and bottom for readability, keeping black tone in both light and dark
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.35f),
                                    0.25f to Color.Transparent,
                                    0.70f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.45f)
                                )
                            )
                    )
                }
            }
            ShareThemeStyle.MIDNIGHT_MINIMAL -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(surfaceContainerLowest)
                ) {
                    Box(
                        modifier = Modifier
                            .size(420.dp)
                            .align(Alignment.TopStart)
                            .offset(x = (-120).dp, y = (-60).dp)
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(primaryColor.copy(alpha = 0.18f), Color.Transparent)
                                )
                            )
                    )
                }
            }
            ShareThemeStyle.VIBRANT_GLOW -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryContainer, surfaceContainerLowest)
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        primaryColor.copy(alpha = 0.38f),
                                        secondaryColor.copy(alpha = 0.28f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }
        }
        // Vignette for depth
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (themeStyle == ShareThemeStyle.BLURRED_ARTWORK) 0.20f else 0.45f)),
                        radius = 1200f
                    )
                )
        )

        // One frame on the 240 dp story canvas. Neither selected lines nor branding
        // participate in sizing the card, so switching modes preserves the artwork bounds.
        val cardColors = remember(activeCardScheme, isCardDark, isBlurEnabled) {
            if (isCardDark) activeCardScheme else lightShareCardColors(activeCardScheme, isBlurEnabled)
        }
        val darkBlur = isCardDark && isBlurEnabled
        val panelShape = RoundedCornerShape(26.dp)
        val border = if (isLyricsMode) {
            Modifier.border(0.5.dp, cardColors.onPrimaryContainer.copy(alpha = 0.16f), panelShape)
        } else Modifier
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = 168.dp, height = 270.dp)
                .then(border)
                .clip(panelShape)
                .background(if (darkBlur) Color(0xFF090D13) else cardColors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (isBlurEnabled) {
                MiniCardAtmosphereBackdrop(
                    albumArtUri = song.albumArtUriString,
                    albumScheme = activeCardScheme,
                    isCardDark = isCardDark,
                )
            }
            if (isLyricsMode) {
                LyricsMiniCard(song, selectedLyrics, cardColors, darkBlur)
            } else {
                Box(Modifier.padding(9.dp)) {
                    SongMiniCard(
                        positionMs = positionMs,
                        playing = playing,
                        song = song,
                        albumScheme = cardColors,
                    )
                }
            }
        }
    }
}

// Both mini cards use the same album tones, including when effects are disabled.
internal fun lightShareCardColors(scheme: ColorScheme, blur: Boolean): ColorScheme =
    scheme.copy(
        primaryContainer = lerp(scheme.primaryContainer, scheme.primaryFixedDim, if (blur) 0.67f else 0.82f),
        primary = lerp(scheme.primary, scheme.onSurface, 0.35f),
        onPrimaryContainer = scheme.onSurface,
        tertiaryFixedDim = if (blur) scheme.tertiaryContainer else scheme.tertiaryFixedDim,
    )

@Composable
private fun LyricsMiniCard(
    song: Song,
    lines: List<String>,
    colors: ColorScheme,
    darkBlur: Boolean,
) {
    val ink = if (darkBlur) Color.White else colors.onPrimaryContainer
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .background(colors.surfaceContainerLowest.copy(alpha = 0.72f), CircleShape)
                .padding(start = 4.dp, top = 3.dp, bottom = 3.dp, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmartImage(
                model = song.albumArtUriString ?: R.drawable.rounded_album_24,
                shape = CircleShape,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                targetSize = SmartImageListTargetSize,
                modifier = Modifier.size(26.dp),
            )
            Column(Modifier.weight(1f, fill = false)) {
                Text(song.title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp, lineHeight = 12.5.sp, color = colors.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.displayArtist, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Medium,
                    fontSize = 8.5.sp, lineHeight = 10.5.sp, color = colors.onSurface.copy(alpha = 0.8f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
            // Measure actual glyphs and wraps, including mixed scripts and repeated lines.
            val maxSize = when (lines.size) {
                1, 2 -> 15.sp
                3 -> 13.5.sp
                4 -> 12.sp
                else -> 11.sp
            }
            BasicText(
                text = remember(lines) { lines.joinToString("\n") },
                style = androidx.compose.ui.text.TextStyle(
                    color = ink, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold,
                    lineHeight = 1.9.em,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 5.sp, maxFontSize = maxSize, stepSize = 0.25.sp),
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(painterResource(R.drawable.ic_pixelmusic_logo_monochrome), null, Modifier.size(10.dp), tint = ink)
            Text("PixelMusic", fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
                color = ink, fontSize = 8.sp, lineHeight = 11.sp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(15.dp, 4.dp).background(ink, CircleShape))
            Box(Modifier.size(4.dp).background(ink.copy(alpha = 0.62f), CircleShape))
            Box(Modifier.size(4.dp).background(ink.copy(alpha = 0.32f), CircleShape))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SongMiniCard(
    positionMs: Long,
    playing: Boolean,
    song: Song,
    albumScheme: ColorScheme,
) {
    val durationMs = song.duration.coerceAtLeast(0L)
    val formattedDuration = remember(durationMs) {
        if (durationMs == 0L) return@remember "--:--"
        val totalSecs = durationMs / 1000
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        String.format("%02d:%02d", mins, secs)
    }
    val elapsed = positionMs.coerceIn(0L, durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
    val progressRatio = if (durationMs > 0L) elapsed.toFloat() / durationMs else 0f
    val formattedProgress = remember(elapsed) {
        val progressSecs = elapsed / 1000
        val mins = progressSecs / 60
        val secs = progressSecs % 60
        String.format("%02d:%02d", mins, secs)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // ── 1. Album Artwork (Concentric with outer 26.dp card minus 9.dp padding) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(17.dp))
                .background(albumScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // ── 2. Song Info (Full width, no action buttons) ───────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = song.title,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = albumScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Medium,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                color = albumScheme.onPrimaryContainer.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // ── 3. Wavy Progress Bar Slider + Thumb Indicator ──────────────────
        val density = LocalDensity.current
        val stroke = remember(density) {
            Stroke(width = with(density) { 2.2.dp.toPx() }, cap = StrokeCap.Round)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            // The share preview has a fixed position. Draw once without a frame clock.
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height / 2f
                val stop = size.width * progressRatio
                drawLine(albumScheme.onPrimaryContainer.copy(alpha = 0.2f),
                    Offset(stop, y), Offset(size.width, y), stroke.width, StrokeCap.Round)
                val wave = Path().apply {
                    moveTo(0f, y)
                    val wavelength = 10.dp.toPx()
                    for (x in 1..stop.toInt()) {
                        lineTo(x.toFloat(), y + 1.dp.toPx() * kotlin.math.sin(x * 6.283185f / wavelength))
                    }
                }
                drawPath(wave, albumScheme.primary, style = stroke)
                val thumbRadiusPx = 3.dp.toPx()
                val thumbX = size.width * progressRatio
                drawCircle(
                    color = albumScheme.onPrimaryContainer,
                    radius = thumbRadiusPx,
                    center = Offset(thumbX.coerceIn(thumbRadiusPx, size.width - thumbRadiusPx), size.height / 2)
                )
            }
        }

        // ── 4. Timestamps & Audio Meta Badge ─────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-2).dp)
                .padding(horizontal = 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    formattedProgress,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 6.5.sp,
                    color = albumScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Text(
                    formattedDuration,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 6.5.sp,
                    color = albumScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 26.dp),
                shape = RoundedCornerShape(999.dp),
                color = albumScheme.onPrimaryContainer.copy(alpha = 0.14f),
                contentColor = albumScheme.onPrimaryContainer.copy(alpha = 0.96f)
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.pixelmusic_base_monochrome),
                        contentDescription = null,
                        tint = albumScheme.onPrimaryContainer.copy(alpha = 0.96f),
                        modifier = Modifier.size(6.5.dp)
                    )
                    Text(
                        text = "PixelMusic",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Medium,
                            fontSize = 6.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // ── 5. Expressive Playback Transport Controls (Prev | Pause | Next) ──
        val playPauseBg = albumScheme.tertiaryFixedDim
        val playPauseTint = albumScheme.onTertiaryFixed
        val skipBg = albumScheme.primary
        val skipTint = albumScheme.onPrimary
        val heroCorner = 12.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp)
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Previous Button
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(skipBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = skipTint,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Hero Play/Pause Button
            Box(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .clip(
                        AbsoluteSmoothCornerShape(
                            cornerRadiusTL = heroCorner,
                            smoothnessAsPercentTR = 60,
                            cornerRadiusBL = heroCorner,
                            smoothnessAsPercentTL = 60,
                            cornerRadiusTR = heroCorner,
                            smoothnessAsPercentBL = 60,
                            cornerRadiusBR = heroCorner,
                            smoothnessAsPercentBR = 60
                        )
                    )
                    .background(playPauseBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = playPauseTint,
                    modifier = Modifier.size(17.dp)
                )
            }

            // Next Button
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(skipBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = skipTint,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}


// ────────────────────────────────────────────────────────────────────────────
// Shared background for Song Card and Lyrics Card.
@Composable
private fun BoxScope.MiniCardAtmosphereBackdrop(
    albumArtUri: String?,
    albumScheme: ColorScheme,
    isCardDark: Boolean,
) {
    if (!isCardDark) {
        val base = lerp(albumScheme.primaryContainer, albumScheme.primaryFixedDim, 0.67f)
        val accent = lerp(albumScheme.tertiaryContainer, albumScheme.tertiaryFixedDim, 0.55f)
        val companionTone = remember(albumScheme.primary, base) {
            val seed = Hct.fromInt(albumScheme.primary.toArgb())
            if (seed.chroma < 9.0) base else Color(Hct.from(seed.hue - 32.0, 43.0, 82.0).toInt())
        }
        // Reuse the player's cached, downsampled Gaussian. A new URI must never
        // briefly display the previous song's backdrop while its image loads.
        if (!albumArtUri.isNullOrBlank()) key(albumArtUri) {
            val context = LocalContext.current.applicationContext
            val artwork by produceState(ArtworkGaussianBlur.cached(albumArtUri), context) {
                if (value == null) {
                    try {
                        value = ArtworkGaussianBlur.load(context, albumArtUri)
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        timber.log.Timber.w(error, "Unable to load share card backdrop")
                    }
                }
            }
            artwork?.let { BlurredArtworkImage(it, Modifier.matchParentSize()) { 0.21f } }
        }

        Box(Modifier.matchParentSize().drawWithCache {
            val tint = Brush.verticalGradient(
                0f to base.copy(alpha = 0.56f),
                0.63f to albumScheme.primaryContainer.copy(alpha = 0.80f),
                1f to base.copy(alpha = 0.76f),
            )
            val title = Brush.radialGradient(
                listOf(companionTone.copy(alpha = 0.86f), companionTone.copy(alpha = 0f)),
                center = Offset(0f, size.height * 0.67f), radius = size.width * 0.73f,
            )
            val corner = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.94f), accent.copy(alpha = 0f)),
                center = Offset(size.width, size.height * 0.99f), radius = size.width * 0.71f,
            )
            onDrawBehind {
                drawRect(tint)
                drawRect(title)
                drawRect(corner)
            }
        })
        return
    }

    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                scaleX = 1.20f
                scaleY = 1.20f
                alpha = 0.72f
            }
    ) {
        ShareBackdrop(albumArtUri, 16, Modifier.fillMaxSize())
    }

    Box(
        modifier = Modifier
            .matchParentSize()
            .drawBehind {
                drawRect(
                    color = Color(0xFF090D13).copy(alpha = 0.26f)
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.18f),
                        0.35f to Color.Transparent,
                        1.0f to Color.Transparent
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.62f to Color.Transparent,
                        0.80f to Color.Black.copy(alpha = 0.48f),
                        0.92f to Color(0xFF090D13).copy(alpha = 0.78f),
                        1.0f to Color(0xFF090D13).copy(alpha = 0.92f)
                    )
                )
            }
    )
}

// ────────────────────────────────────────────────────────────────────────────
private fun shareToSnapchat(context: Context, imageFile: File, attachmentUrl: String = GITHUB_LINK) {
    try {
        val snapCreative = SnapCreative.getApi(context)
        val mediaFactory = SnapCreative.getMediaFactory(context)
        val snapPhotoFile = mediaFactory.getSnapPhotoFromFile(imageFile)
        val snapPhotoContent = SnapPhotoContent(snapPhotoFile).apply {
            this.attachmentUrl = attachmentUrl
        }
        snapCreative.send(snapPhotoContent)
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.ui_message_snapchat_sharing_failed_1_s, e.localizedMessage), Toast.LENGTH_SHORT).show()
    }
}

private fun Color.toInstagramHex(): String {
    return String.format("#%06X", 0xFFFFFF and this.toArgb())
}

private fun shareToInstagramStory(
    context: Context,
    imageUri: android.net.Uri,
    topColorHex: String? = null,
    bottomColorHex: String? = null
) {
    fun grantInstagramRead() {
        runCatching { context.grantUriPermission(INSTAGRAM_PACKAGE, imageUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    grantInstagramRead()

    val storyIntent = Intent("com.instagram.share.ADD_TO_STORY").apply {
        setDataAndType(imageUri, "image/png")
        // Use background_asset_uri so the rendered card fills the story as the background without creating a floating duplicate sticker
        putExtra("background_asset_uri", imageUri)
        putExtra("source_application", context.packageName)
        putExtra("content_url", GITHUB_LINK)
        if (topColorHex != null) putExtra("top_background_color", topColorHex)
        if (bottomColorHex != null) putExtra("bottom_background_color", bottomColorHex)
        clipData = ClipData.newUri(context.contentResolver, "PixelMusic share card", imageUri)
        `package` = INSTAGRAM_PACKAGE
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    try {
        context.startActivity(storyIntent)
        return
    } catch (_: Exception) {
        // Fall through to feed/share intent. Instagram does not allow silent direct posting;
        // this opens Instagram's composer with the card attached.
    }

    val feedIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, imageUri)
        clipData = ClipData.newUri(context.contentResolver, "PixelMusic share card", imageUri)
        `package` = INSTAGRAM_PACKAGE
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(feedIntent)
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.ui_message_instagram_sharing_failed), Toast.LENGTH_SHORT).show()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShareBottomSheetEntryPoint {
    fun themeStateHolder(): ThemeStateHolder
    fun userPreferencesRepository(): UserPreferencesRepository
}


// Cache a tiny softened texture in Coil. Moving the sheet only scales the texture,
// so the GPU doesn't have to blur the full card and its swatches on every drag.
@Composable
internal fun ShareBackdrop(uri: String?, side: Int, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(context, uri, side) {
        ImageRequest.Builder(context).data(uri).size(side * 2, side * 2)
            .allowHardware(false).crossfade(false)
            .transformations(object : coil.transform.Transformation {
                override val cacheKey = "share-soft-v1-" + side
                override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap {
                    val edge = minOf(input.width, input.height)
                    val square = Bitmap.createBitmap(input, (input.width - edge) / 2, (input.height - edge) / 2, edge, edge)
                    val tiny = Bitmap.createScaledBitmap(square, side / 2, side / 2, true)
                    return Bitmap.createScaledBitmap(tiny, side * 2, side * 2, true)
                }
            }).build()
    }
    AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}
