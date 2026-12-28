package com.unshoo.pixelmusic.ui.glancewidget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.unshoo.pixelmusic.data.model.WidgetThemeColors
import com.unshoo.pixelmusic.data.preferences.AppThemeMode
import com.unshoo.pixelmusic.data.preferences.ThemePreference
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import com.unshoo.pixelmusic.ui.theme.getStaticColorScheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class WidgetShape(
    val label: String,
    val containerRadiusDp: Int,
    val artRadiusDp: Int,
    val buttonRadiusDp: Int,
    val outerCapRadiusDp: Int,
) {
    ROUNDED("Rounded", 28, 20, 10, 18),
    PILL("Pill", 36, 28, 16, 26),
    SOFT("Soft", 20, 14, 8, 13),
    COMPACT("Compact", 14, 10, 6, 9),
}

@Serializable
enum class WidgetColorMode(val label: String) {
    ARTWORK("Artwork"),
    THEME("App Theme"),
    DYNAMIC("Material You"),
    OBSIDIAN("Obsidian"),
    PAPER("Paper"),
    FOREST("Forest"),
}

@Serializable
data class WidgetDesignConfig(
    val style: String,
    val shape: WidgetShape = WidgetShape.ROUNDED,
    val colorMode: WidgetColorMode = WidgetColorMode.ARTWORK,
    val showArtist: Boolean = true,
    val showBranding: Boolean = true,
    val showDeviceBadge: Boolean = true,
)

/** Resolved ARGB palette shared verbatim between Home screen RemoteViews and Compose previews. */
data class WidgetResolvedPalette(
    val cardBg: Int,
    val capsuleBg: Int,
    val badgeBg: Int,
    val badgeAlpha: Int,
    val glassBg: Int,
    val glassAlpha: Int,
    val shadeColor: Int,
    val title: Int,
    val artist: Int,
    val playBg: Int,
    val onPlay: Int,
    val prevBg: Int,
    val onPrev: Int,
    val nextBg: Int,
    val onNext: Int,
    val heartBg: Int,
    val onHeart: Int,
    val circleBg: Int,
    val onCircle: Int,
    val progressFill: Int,
    val progressTrack: Int,
    val deviceTint: Int,
    val isDark: Boolean,
)

internal object WidgetDesignStore {
    private const val PREFS_NAME = "pixelmusic_widget_designs_v2"
    private const val KEY_CONFIGS = "configs_json"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val lock = Any()
    private val _configs = MutableStateFlow<Map<String, WidgetDesignConfig>>(emptyMap())
    val configs: StateFlow<Map<String, WidgetDesignConfig>> = _configs.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun defaultConfig(styleName: String): WidgetDesignConfig =
        WidgetDesignConfig(style = styleName)

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val raw = prefs(context).getString(KEY_CONFIGS, null)
            val parsed = if (!raw.isNullOrBlank()) {
                runCatching { json.decodeFromString<Map<String, WidgetDesignConfig>>(raw) }.getOrNull()
            } else {
                null
            }
            _configs.value = parsed ?: emptyMap()
            loaded = true
        }
    }

    fun get(context: Context, styleName: String): WidgetDesignConfig {
        ensureLoaded(context)
        return _configs.value[styleName]?.copy(style = styleName) ?: defaultConfig(styleName)
    }

    fun save(context: Context, config: WidgetDesignConfig) {
        ensureLoaded(context)
        synchronized(lock) {
            val updated = _configs.value.toMutableMap()
            updated[config.style] = config
            _configs.value = updated
            prefs(context).edit()
                .putString(KEY_CONFIGS, json.encodeToString(updated))
                .apply()
        }
    }

    fun reset(context: Context, styleName: String) {
        ensureLoaded(context)
        synchronized(lock) {
            val updated = _configs.value.toMutableMap()
            updated.remove(styleName)
            _configs.value = updated
            prefs(context).edit()
                .putString(KEY_CONFIGS, json.encodeToString(updated))
                .apply()
        }
    }

    fun anyUsesArtwork(context: Context, styleNames: Iterable<String>): Boolean {
        ensureLoaded(context)
        return styleNames.any { get(context, it).colorMode == WidgetColorMode.ARTWORK }
    }
}

fun WidgetThemeColors.Companion.fromColorSchemePair(pair: ColorSchemePair): WidgetThemeColors =
    WidgetThemeColors(
        lightSurfaceContainer = pair.light.surfaceContainer.toArgb(),
        lightSurfaceContainerLowest = pair.light.surfaceContainerLowest.toArgb(),
        lightSurfaceContainerLow = pair.light.surfaceContainerLow.toArgb(),
        lightSurfaceContainerHigh = pair.light.surfaceContainerHigh.toArgb(),
        lightSurfaceContainerHighest = pair.light.surfaceContainerHighest.toArgb(),
        lightTitle = pair.light.onSurface.toArgb(),
        lightArtist = pair.light.onSurfaceVariant.toArgb(),
        lightPlayPauseBackground = pair.light.primary.toArgb(),
        lightPlayPauseIcon = pair.light.onPrimary.toArgb(),
        lightPrevNextBackground = pair.light.secondaryContainer.toArgb(),
        lightPrevNextIcon = pair.light.onSecondaryContainer.toArgb(),
        lightTertiaryFixedDim = pair.light.tertiaryFixedDim.toArgb(),
        lightOnTertiaryFixed = pair.light.onTertiaryFixed.toArgb(),
        lightSecondaryFixedDim = pair.light.secondaryFixedDim.toArgb(),
        lightOnSecondaryFixed = pair.light.onSecondaryFixed.toArgb(),
        lightPrimaryFixedDim = pair.light.primaryFixedDim.toArgb(),
        lightOnPrimaryFixed = pair.light.onPrimaryFixed.toArgb(),
        lightPrimaryContainer = pair.light.primaryContainer.toArgb(),
        lightOnPrimaryContainer = pair.light.onPrimaryContainer.toArgb(),
        lightSecondaryContainer = pair.light.secondaryContainer.toArgb(),
        lightOnSecondaryContainer = pair.light.onSecondaryContainer.toArgb(),
        lightPrimary = pair.light.primary.toArgb(),

        darkSurfaceContainer = pair.dark.surfaceContainer.toArgb(),
        darkSurfaceContainerLowest = pair.dark.surfaceContainerLowest.toArgb(),
        darkSurfaceContainerLow = pair.dark.surfaceContainerLow.toArgb(),
        darkSurfaceContainerHigh = pair.dark.surfaceContainerHigh.toArgb(),
        darkSurfaceContainerHighest = pair.dark.surfaceContainerHighest.toArgb(),
        darkTitle = pair.dark.onSurface.toArgb(),
        darkArtist = pair.dark.onSurfaceVariant.toArgb(),
        darkPlayPauseBackground = pair.dark.primary.toArgb(),
        darkPlayPauseIcon = pair.dark.onPrimary.toArgb(),
        darkPrevNextBackground = pair.dark.secondaryContainer.toArgb(),
        darkPrevNextIcon = pair.dark.onSecondaryContainer.toArgb(),
        darkTertiaryFixedDim = pair.dark.tertiaryFixedDim.toArgb(),
        darkOnTertiaryFixed = pair.dark.onTertiaryFixed.toArgb(),
        darkSecondaryFixedDim = pair.dark.secondaryFixedDim.toArgb(),
        darkOnSecondaryFixed = pair.dark.onSecondaryFixed.toArgb(),
        darkPrimaryFixedDim = pair.dark.primaryFixedDim.toArgb(),
        darkOnPrimaryFixed = pair.dark.onPrimaryFixed.toArgb(),
        darkPrimaryContainer = pair.dark.primaryContainer.toArgb(),
        darkOnPrimaryContainer = pair.dark.onPrimaryContainer.toArgb(),
        darkSecondaryContainer = pair.dark.secondaryContainer.toArgb(),
        darkOnSecondaryContainer = pair.dark.onSecondaryContainer.toArgb(),
        darkPrimary = pair.dark.primary.toArgb(),
    )

internal fun isAppDarkTheme(context: Context, appThemeMode: String): Boolean = when (appThemeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
}

internal fun resolveSystemDynamicThemeColors(context: Context): WidgetThemeColors? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return WidgetThemeColors.fromColorSchemePair(
        ColorSchemePair(
            light = dynamicLightColorScheme(context),
            dark = dynamicDarkColorScheme(context),
        )
    )
}

internal fun resolveAppThemeWidgetColors(
    context: Context,
    playerTheme: String,
    colorPalette: String,
): WidgetThemeColors {
    val useDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
        playerTheme == ThemePreference.DYNAMIC ||
            (playerTheme == ThemePreference.GLOBAL && colorPalette == "DYNAMIC")
        )
    val pair = if (useDynamic) {
        ColorSchemePair(
            light = dynamicLightColorScheme(context),
            dark = dynamicDarkColorScheme(context),
        )
    } else {
        ColorSchemePair(
            light = getStaticColorScheme(colorPalette, darkTheme = false),
            dark = getStaticColorScheme(colorPalette, darkTheme = true),
        )
    }
    return WidgetThemeColors.fromColorSchemePair(pair)
}

internal fun resolveWidgetPalette(
    mode: WidgetColorMode,
    hasSong: Boolean,
    isDark: Boolean,
    artworkColors: WidgetThemeColors?,
    appThemeColors: WidgetThemeColors?,
    dynamicColors: WidgetThemeColors? = null,
    forceDarkOverlay: Boolean = false,
): WidgetResolvedPalette {
    val useDark = forceDarkOverlay || isDark
    val fallback = appThemeColors ?: defaultForestThemeColors()
    return when (mode) {
        WidgetColorMode.FOREST -> forestPalette()
        WidgetColorMode.OBSIDIAN -> obsidianPalette()
        WidgetColorMode.PAPER -> if (forceDarkOverlay) obsidianPalette() else paperPalette()
        WidgetColorMode.DYNAMIC -> paletteFromThemeColors(dynamicColors ?: fallback, useDark)
        WidgetColorMode.THEME -> paletteFromThemeColors(fallback, useDark)
        WidgetColorMode.ARTWORK -> {
            val chosen = if (hasSong && artworkColors != null) artworkColors else fallback
            paletteFromThemeColors(chosen, useDark)
        }
    }
}

/** Compose-friendly helper wrapping [ColorSchemePair] straight into [WidgetResolvedPalette]. */
fun resolveComposeWidgetPalette(
    mode: WidgetColorMode,
    hasSong: Boolean,
    isDark: Boolean,
    artworkPair: ColorSchemePair?,
    appThemePair: ColorSchemePair,
    dynamicPair: ColorSchemePair?,
    forceDarkOverlay: Boolean = false,
): WidgetResolvedPalette = resolveWidgetPalette(
    mode = mode,
    hasSong = hasSong,
    isDark = isDark,
    artworkColors = artworkPair?.let { WidgetThemeColors.fromColorSchemePair(it) },
    appThemeColors = WidgetThemeColors.fromColorSchemePair(appThemePair),
    dynamicColors = dynamicPair?.let { WidgetThemeColors.fromColorSchemePair(it) },
    forceDarkOverlay = forceDarkOverlay,
)

fun WidgetThemeColors.toLightOrDarkPalette(isDark: Boolean): WidgetResolvedPalette =
    paletteFromThemeColors(this, isDark)

private fun paletteFromThemeColors(colors: WidgetThemeColors, isDark: Boolean): WidgetResolvedPalette {
    fun pick(preferred: Int, fallback: Int): Int = if (preferred != 0) preferred else fallback
    return if (isDark) {
        val surfaceLow = pick(colors.darkSurfaceContainerLowest, colors.darkSurfaceContainer)
        val surface = pick(colors.darkSurfaceContainer, surfaceLow)
        val surfaceHigh = pick(colors.darkSurfaceContainerHigh, surface)
        val surfaceHighest = pick(colors.darkSurfaceContainerHighest, surfaceHigh)
        val playBg = pick(colors.darkTertiaryFixedDim, colors.darkPlayPauseBackground)
        val onPlay = pick(colors.darkOnTertiaryFixed, colors.darkPlayPauseIcon)
        val nextBg = pick(colors.darkSecondaryFixedDim, colors.darkPrevNextBackground)
        val onNext = pick(colors.darkOnSecondaryFixed, colors.darkPrevNextIcon)
        val prevBg = pick(colors.darkSecondaryContainer, surfaceHighest)
        val onPrev = pick(colors.darkOnSecondaryContainer, colors.darkTitle)
        val heartBg = pick(colors.darkPrimaryContainer, playBg)
        val onHeart = pick(colors.darkOnPrimaryContainer, onPlay)
        val circleBg = pick(colors.darkPrimaryFixedDim, nextBg)
        val onCircle = pick(colors.darkOnPrimaryFixed, onNext)
        val primary = pick(colors.darkPrimary, playBg)
        WidgetResolvedPalette(
            cardBg = surfaceLow,
            capsuleBg = surfaceLow,
            badgeBg = surfaceLow,
            badgeAlpha = 216,
            glassBg = pick(colors.darkSurfaceContainerLow, surfaceLow),
            glassAlpha = 188,
            shadeColor = surfaceLow,
            title = colors.darkTitle,
            artist = colors.darkArtist,
            playBg = playBg,
            onPlay = onPlay,
            prevBg = prevBg,
            onPrev = onPrev,
            nextBg = nextBg,
            onNext = onNext,
            heartBg = heartBg,
            onHeart = onHeart,
            circleBg = circleBg,
            onCircle = onCircle,
            progressFill = playBg,
            progressTrack = surfaceHighest,
            deviceTint = primary,
            isDark = true,
        )
    } else {
        val surfaceLow = pick(colors.lightSurfaceContainerLow, colors.lightSurfaceContainer)
        val surfaceLowest = pick(colors.lightSurfaceContainerLowest, surfaceLow)
        val surfaceHigh = pick(colors.lightSurfaceContainerHigh, surfaceLow)
        val surfaceHighest = pick(colors.lightSurfaceContainerHighest, surfaceHigh)
        val playBg = pick(colors.lightTertiaryFixedDim, colors.lightPlayPauseBackground)
        val onPlay = pick(colors.lightOnTertiaryFixed, colors.lightPlayPauseIcon)
        val nextBg = pick(colors.lightSecondaryFixedDim, colors.lightPrevNextBackground)
        val onNext = pick(colors.lightOnSecondaryFixed, colors.lightPrevNextIcon)
        val prevBg = pick(colors.lightSecondaryContainer, surfaceHighest)
        val onPrev = pick(colors.lightOnSecondaryContainer, colors.lightTitle)
        val heartBg = pick(colors.lightPrimaryContainer, playBg)
        val onHeart = pick(colors.lightOnPrimaryContainer, onPlay)
        val circleBg = pick(colors.lightPrimaryFixedDim, nextBg)
        val onCircle = pick(colors.lightOnPrimaryFixed, onNext)
        val primary = pick(colors.lightPrimary, playBg)
        WidgetResolvedPalette(
            cardBg = surfaceLow,
            capsuleBg = surfaceLowest,
            badgeBg = surfaceLowest,
            badgeAlpha = 230,
            glassBg = surfaceLow,
            glassAlpha = 204,
            shadeColor = surfaceLowest,
            title = colors.lightTitle,
            artist = colors.lightArtist,
            playBg = playBg,
            onPlay = onPlay,
            prevBg = prevBg,
            onPrev = onPrev,
            nextBg = nextBg,
            onNext = onNext,
            heartBg = heartBg,
            onHeart = onHeart,
            circleBg = circleBg,
            onCircle = onCircle,
            progressFill = primary,
            progressTrack = surfaceHighest,
            deviceTint = primary,
            isDark = false,
        )
    }
}

private fun forestPalette() = WidgetResolvedPalette(
    cardBg = 0xFF051E16.toInt(),
    capsuleBg = 0xFF031A11.toInt(),
    badgeBg = 0xFF031D1B.toInt(),
    badgeAlpha = 220,
    glassBg = 0xFF032318.toInt(),
    glassAlpha = 180,
    shadeColor = 0xFF021E10.toInt(),
    title = 0xFFECFFEF.toInt(),
    artist = 0xFFCDE6D4.toInt(),
    playBg = 0xFFA1DBAB.toInt(),
    onPlay = 0xFF07331F.toInt(),
    prevBg = 0xFF1D542E.toInt(),
    onPrev = 0xFFB7EABF.toInt(),
    nextBg = 0xFF204E58.toInt(),
    onNext = 0xFFB5E8F3.toInt(),
    heartBg = 0xFFF6BAB7.toInt(),
    onHeart = 0xFF591914.toInt(),
    circleBg = 0xFF9CD6E2.toInt(),
    onCircle = 0xFF092D31.toInt(),
    progressFill = 0xFFA1DBAB.toInt(),
    progressTrack = 0xFF44744F.toInt(),
    deviceTint = 0xFF9CD6E2.toInt(),
    isDark = true,
)

private fun obsidianPalette() = WidgetResolvedPalette(
    cardBg = 0xFF121214.toInt(),
    capsuleBg = 0xFF09090B.toInt(),
    badgeBg = 0xFF0B0B0D.toInt(),
    badgeAlpha = 222,
    glassBg = 0xFF16161A.toInt(),
    glassAlpha = 195,
    shadeColor = 0xFF08080A.toInt(),
    title = 0xFFF4F4F6.toInt(),
    artist = 0xFFB2B2BA.toInt(),
    playBg = 0xFFEAEAEF.toInt(),
    onPlay = 0xFF111114.toInt(),
    prevBg = 0xFF2B2B30.toInt(),
    onPrev = 0xFFECECF0.toInt(),
    nextBg = 0xFF3A3A42.toInt(),
    onNext = 0xFFF4F4F8.toInt(),
    heartBg = 0xFFD9C7C7.toInt(),
    onHeart = 0xFF2B1313.toInt(),
    circleBg = 0xFFDADAE2.toInt(),
    onCircle = 0xFF16161A.toInt(),
    progressFill = 0xFFEAEAEF.toInt(),
    progressTrack = 0xFF3C3C42.toInt(),
    deviceTint = 0xFFDADAE2.toInt(),
    isDark = true,
)

private fun paperPalette() = WidgetResolvedPalette(
    cardBg = 0xFFF5F4F0.toInt(),
    capsuleBg = 0xFFFFFFFF.toInt(),
    badgeBg = 0xFFFFFFFF.toInt(),
    badgeAlpha = 235,
    glassBg = 0xFFF3F2EE.toInt(),
    glassAlpha = 212,
    shadeColor = 0xFF1A1A1D.toInt(),
    title = 0xFF18181B.toInt(),
    artist = 0xFF5A5A63.toInt(),
    playBg = 0xFF1E1E22.toInt(),
    onPlay = 0xFFF7F7F9.toInt(),
    prevBg = 0xFFE4E3DE.toInt(),
    onPrev = 0xFF1E1E22.toInt(),
    nextBg = 0xFFD7DCE2.toInt(),
    onNext = 0xFF19222C.toInt(),
    heartBg = 0xFFF2D4D2.toInt(),
    onHeart = 0xFF5B1B17.toInt(),
    circleBg = 0xFFD7DCE2.toInt(),
    onCircle = 0xFF19222C.toInt(),
    progressFill = 0xFF1E1E22.toInt(),
    progressTrack = 0xFFD7D6D0.toInt(),
    deviceTint = 0xFF1E1E22.toInt(),
    isDark = false,
)

private fun defaultForestThemeColors(): WidgetThemeColors {
    val p = forestPalette()
    return WidgetThemeColors(
        lightSurfaceContainer = p.cardBg,
        lightTitle = p.title,
        lightArtist = p.artist,
        lightPlayPauseBackground = p.playBg,
        lightPlayPauseIcon = p.onPlay,
        lightPrevNextBackground = p.nextBg,
        lightPrevNextIcon = p.onNext,
        darkSurfaceContainer = p.cardBg,
        darkSurfaceContainerLowest = p.capsuleBg,
        darkSurfaceContainerLow = p.glassBg,
        darkSurfaceContainerHigh = p.prevBg,
        darkSurfaceContainerHighest = p.progressTrack,
        darkTitle = p.title,
        darkArtist = p.artist,
        darkPlayPauseBackground = p.playBg,
        darkPlayPauseIcon = p.onPlay,
        darkPrevNextBackground = p.nextBg,
        darkPrevNextIcon = p.onNext,
        darkTertiaryFixedDim = p.playBg,
        darkOnTertiaryFixed = p.onPlay,
        darkSecondaryFixedDim = p.nextBg,
        darkOnSecondaryFixed = p.onNext,
        darkPrimaryFixedDim = p.circleBg,
        darkOnPrimaryFixed = p.onCircle,
        darkPrimaryContainer = p.heartBg,
        darkOnPrimaryContainer = p.onHeart,
        darkSecondaryContainer = p.prevBg,
        darkOnSecondaryContainer = p.onPrev,
        darkPrimary = p.progressFill,
    )
}
