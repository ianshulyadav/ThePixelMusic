package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.R
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.preferences.AlbumArtColorAccuracy
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.SettingsViewModel
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.generateColorSchemeFromSeed
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaletteStyleSettingsScreen(
    playerViewModel: PlayerViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    onBackClick: () -> Unit
) {
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val dark = LocalPixelMusicDarkTheme.current
    var previewDark by rememberSaveable(dark) { mutableStateOf(dark) }
    val albumSchemePair by playerViewModel.currentAlbumArtColorSchemePair.collectAsStateWithLifecycle()
    val currentSong = stablePlayerState.currentSong
    val hasArt = !currentSong?.albumArtUriString.isNullOrBlank()
    val baseScheme = MaterialTheme.colorScheme
    val resolvedSeed = if (hasArt) albumSchemePair?.light?.primary ?: baseScheme.primary else baseScheme.primary
    val styleSchemes = remember(resolvedSeed, previewDark) {
        AlbumArtPaletteStyle.entries.associateWith { style ->
            val pair = generateColorSchemeFromSeed(seedColor = resolvedSeed, paletteStyle = style)
            if (previewDark) pair.dark else pair.light
        }
    }

    var pendingStyle by rememberSaveable(uiState.albumArtPaletteStyle) { mutableStateOf(uiState.albumArtPaletteStyle) }
    var pendingAccuracy by rememberSaveable(uiState.albumArtColorAccuracy) { mutableStateOf(uiState.albumArtColorAccuracy) }
    var previewSchemePair by remember(currentSong?.albumArtUriString) {
        mutableStateOf<ColorSchemePair?>(null)
    }
    LaunchedEffect(
        currentSong?.albumArtUriString,
        pendingStyle,
        pendingAccuracy,
        uiState.albumArtPaletteStyle,
        uiState.albumArtColorAccuracy,
        albumSchemePair
    ) {
        val artUriString = currentSong?.albumArtUriString
        if (artUriString.isNullOrBlank()) {
            previewSchemePair = null
            return@LaunchedEffect
        }

        val matchesApplied =
            pendingStyle == uiState.albumArtPaletteStyle &&
                pendingAccuracy == uiState.albumArtColorAccuracy
        previewSchemePair = if (matchesApplied && albumSchemePair != null) {
            albumSchemePair
        } else {
            settingsViewModel.getAlbumArtPalettePreview(
                uriString = artUriString,
                style = pendingStyle,
                accuracyLevel = pendingAccuracy
            )
        }
    }

    val hasPendingChanges =
        pendingStyle != uiState.albumArtPaletteStyle ||
            pendingAccuracy != uiState.albumArtColorAccuracy
    val previewScheme = previewSchemePair?.let { if (previewDark) it.dark else it.light }
        ?: styleSchemes.getValue(pendingStyle)
    WithPlayerPreview(playerViewModel, previewScheme) {
        PaletteStylePicker(
            layout = currentPlayerLayout(), miniPlayer = currentSong != null, hasArt = hasArt,
            previewScheme = previewScheme, styleSchemes = styleSchemes,
            previewDark = previewDark, pendingStyle = pendingStyle, pendingAccuracy = pendingAccuracy,
            hapticsEnabled = uiState.hapticsEnabled, changed = hasPendingChanges,
            onMode = { previewDark = it }, onStyle = { pendingStyle = it },
            onAccuracy = { pendingAccuracy = it }, onBackClick = onBackClick,
            onApply = { settingsViewModel.setAlbumArtPaletteSettings(style = pendingStyle, accuracyLevel = pendingAccuracy) }
        )
    }
}

@Composable
internal fun PaletteStylePicker(
    layout: PlayerVariant, miniPlayer: Boolean, hasArt: Boolean, previewScheme: ColorScheme,
    styleSchemes: Map<AlbumArtPaletteStyle, ColorScheme>, previewDark: Boolean,
    pendingStyle: AlbumArtPaletteStyle, pendingAccuracy: Int, hapticsEnabled: Boolean,
    changed: Boolean, onMode: (Boolean) -> Unit, onStyle: (AlbumArtPaletteStyle) -> Unit,
    onAccuracy: (Int) -> Unit, onBackClick: () -> Unit, onApply: () -> Unit,
) {
    val baseScheme = MaterialTheme.colorScheme
    PlayerSettingsPage(stringResource(R.string.setcat_album_art_palette_title), miniPlayer,
        changed, onBackClick, onApply) {
        Surface(color = previewScheme.surfaceContainerHigh, shape = RoundedCornerShape(32.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text(albumArtPaletteStyleLabel(pendingStyle), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = previewScheme.onSurface)
                Text(albumArtPaletteStyleDescription(pendingStyle), style = MaterialTheme.typography.bodySmall,
                    color = previewScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(null, layout).forEach { variant ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            PlayerDiagram(variant, previewScheme, Modifier.fillMaxWidth())
                            Text(stringResource(if (variant == null) R.string.tab_home else R.string.player_preview_label),
                                Modifier.padding(top = 8.dp), color = previewScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        PlayerSection(R.string.player_preview_mode)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(false, true).forEach { night ->
                val selected = previewDark == night
                val shape = RoundedCornerShape(if (selected) 16.dp else 28.dp)
                Row(Modifier.weight(1f).heightIn(min = 52.dp).clip(shape)
                    .background(if (selected) baseScheme.primary else baseScheme.surfaceContainer)
                    .selectable(selected, role = Role.RadioButton) { onMode(night) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    val ink = if (selected) baseScheme.onPrimary else baseScheme.onSurface
                    Icon(if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, null, Modifier.size(18.dp), ink)
                    Text(stringResource(if (night) R.string.ui_label_dark else R.string.ui_label_light), color = ink)
                }
            }
        }
        PlayerSection(R.string.player_palette_styles)
        Column(Modifier.clip(RoundedCornerShape(28.dp)).selectableGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AlbumArtPaletteStyle.entries.forEach { style ->
                val selected = style == pendingStyle
                val colors = if (selected) previewScheme else styleSchemes.getValue(style)
                PlayerChoice(albumArtPaletteStyleLabel(style), albumArtPaletteStyleDescription(style),
                    selected, { onStyle(style) }) {
                    Column(Modifier.size(50.dp).clip(CircleShape)) {
                        Box(Modifier.fillMaxWidth().weight(1f).background(colors.primary))
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            Box(Modifier.fillMaxHeight().weight(1f).background(colors.tertiary))
                            Box(Modifier.fillMaxHeight().weight(1f).background(colors.secondary))
                        }
                    }
                }
            }
        }
        PlayerSection(R.string.player_color_extraction)
        Surface(color = baseScheme.surfaceContainer, shape = RoundedCornerShape(28.dp)) {
            Box(Modifier.padding(18.dp)) {
                PaletteAccuracySlider(baseScheme, pendingAccuracy, hapticsEnabled, onAccuracy)
            }
        }
        if (!hasArt) PlayerHint(R.string.player_palette_hint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaletteAccuracySlider(
    scheme: ColorScheme,
    value: Int,
    hapticsEnabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    val clampedValue = AlbumArtColorAccuracy.clamp(value)
    val hapticFeedback = LocalHapticFeedback.current
    var lastDispatchedValue by remember { mutableIntStateOf(clampedValue) }

    LaunchedEffect(clampedValue) {
        lastDispatchedValue = clampedValue
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.presentation_batch_f_color_accuracy_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.presentation_batch_f_color_accuracy_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .background(
                        color = scheme.primaryContainer,
                        shape = CircleShape
                    )
            ) {
                Text(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    text = accuracySummaryText(clampedValue),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Slider(
            value = clampedValue.toFloat(),
            onValueChange = {
                val nextValue = AlbumArtColorAccuracy.clamp(it.roundToInt())
                if (nextValue == lastDispatchedValue) return@Slider

                if (hapticsEnabled) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                lastDispatchedValue = nextValue
                onValueChange(nextValue)
            },
            valueRange = AlbumArtColorAccuracy.MIN.toFloat()..AlbumArtColorAccuracy.MAX.toFloat(),
            steps = AlbumArtColorAccuracy.STEPS,
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.surfaceContainerHighest,
                activeTickColor = scheme.primary,
                inactiveTickColor = scheme.onSurfaceVariant.copy(alpha = 0.22f)
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.presentation_batch_f_accuracy_current),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.presentation_batch_f_accuracy_more_accurate),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun albumArtPaletteStyleDescription(style: AlbumArtPaletteStyle): String =
    stringResource(
        when (style) {
            AlbumArtPaletteStyle.TONAL_SPOT -> R.string.presentation_batch_f_palette_style_tonal_spot_desc
            AlbumArtPaletteStyle.VIBRANT -> R.string.presentation_batch_f_palette_style_vibrant_desc
            AlbumArtPaletteStyle.EXPRESSIVE -> R.string.presentation_batch_f_palette_style_expressive_desc
            AlbumArtPaletteStyle.FRUIT_SALAD -> R.string.presentation_batch_f_palette_style_fruit_salad_desc
        }
    )

@Composable
private fun albumArtPaletteStyleLabel(style: AlbumArtPaletteStyle): String =
    stringResource(
        when (style) {
            AlbumArtPaletteStyle.TONAL_SPOT -> R.string.presentation_batch_f_palette_label_tonal_spot
            AlbumArtPaletteStyle.VIBRANT -> R.string.presentation_batch_f_palette_label_vibrant
            AlbumArtPaletteStyle.EXPRESSIVE -> R.string.presentation_batch_f_palette_label_expressive
            AlbumArtPaletteStyle.FRUIT_SALAD -> R.string.presentation_batch_f_palette_label_fruit_salad
        }
    )

@Composable
private fun accuracySummaryText(value: Int): String {
    val clamped = AlbumArtColorAccuracy.clamp(value)
    return when {
        clamped == 0 -> stringResource(R.string.presentation_batch_f_accuracy_summary_current)
        clamped in 1..3 -> stringResource(R.string.presentation_batch_f_accuracy_summary_subtle, clamped)
        clamped in 4..7 -> stringResource(R.string.presentation_batch_f_accuracy_summary_balanced, clamped)
        else -> stringResource(R.string.presentation_batch_f_accuracy_summary_precise, clamped)
    }
}
