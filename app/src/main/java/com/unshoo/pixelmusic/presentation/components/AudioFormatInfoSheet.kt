@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)

package com.unshoo.pixelmusic.presentation.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.color.utilities.Hct
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.service.player.ActiveDecoderInfo
import com.unshoo.pixelmusic.data.service.player.HiFiCapabilityChecker
import com.unshoo.pixelmusic.presentation.screens.lossless.AppleMusicIcon
import com.unshoo.pixelmusic.presentation.viewmodel.LOCAL_STORAGE_SOURCE
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.utils.AudioMetaUtils
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

@Immutable
private data class StreamAccent(
    val pill: Color,
    val onPill: Color,
    val node: Color,
    val onNode: Color,
    val signal: Color,
)

@Immutable
private data class ButtonFinish(
    val base: Color,
    val vivid: Color,
    val accent: Color,
    val highlight: Color,
    val label: Color,
)

@Immutable
private data class StreamPalette(
    val depth: StreamAccent,
    val rate: StreamAccent,
    val bitrate: StreamAccent,
    val channels: StreamAccent,
    val size: StreamAccent,
    val button: ButtonFinish,
)

@Composable
private fun rememberStreamPalette(): StreamPalette {
    val colors = MaterialTheme.colorScheme
    return remember(colors) {
        val light = colors.surface.luminance() > 0.5f
        val primary = Hct.fromInt(colors.primary.toArgb())
        val baseHue = if (primary.chroma < 8.0) 305.0 else primary.hue

        // Keep the dark theme's bright nodes. In light mode rotate the artwork hue,
        // using fixed Material tones for readable icons even on muted album palettes.
        fun accent(rotation: Double, darkNode: Color, darkIcon: Color): StreamAccent {
            if (!light) {
                val pill = lerp(colors.surfaceContainerLow, darkNode, 0.18f)
                return StreamAccent(pill, darkNode, darkNode, darkIcon, darkNode)
            }
            val hue = (baseHue + rotation + 360.0) % 360.0
            fun tone(value: Double, chroma: Double = 52.0) = Color(Hct.from(hue, chroma, value).toInt())
            val ink = tone(27.0)
            return StreamAccent(tone(90.0, 26.0), ink, tone(81.0, 38.0), ink, tone(48.0))
        }

        // A warm primary gives coral and gold. Rotate both together for other
        // album colors and retain neutral tones for monochrome themes.
        fun finishColor(rotation: Double, chroma: Double, tone: Double): Color {
            val saturation = if (primary.chroma < 8.0) primary.chroma else chroma
            return Color(Hct.from(primary.hue + rotation, saturation, tone).toInt())
        }
        val lift = if (light) 0.0 else 4.0

        StreamPalette(
            depth = accent(0.0, colors.primary, colors.onPrimary),
            rate = accent(-55.0, colors.tertiary, colors.onTertiary),
            bitrate = accent(-144.0, colors.secondary, colors.onSecondary),
            channels = accent(100.0, colors.primary, colors.onPrimary),
            size = accent(48.0, colors.tertiary, colors.onTertiary),
            button = ButtonFinish(
                base = finishColor(-4.0, 55.0, 71.0 + lift),
                vivid = finishColor(0.0, 74.0, 64.0 + lift),
                accent = finishColor(53.0, 51.0, 62.0 + lift),
                highlight = finishColor(-7.0, 34.0, 79.0 + lift),
                label = finishColor(0.0, 14.0, 13.0),
            ),
        )
    }
}

@Immutable
private data class StreamSpecPill(
    val icon: ImageVector,
    val text: String,
    val accent: StreamAccent,
)

@Immutable
private data class PipelineStage(
    val label: String,
    val primaryLine: String,
    val secondaryLine: String?,
    val icon: ImageVector,
    val shape: Shape,
    val accent: StreamAccent,
)

@Composable
fun AudioFormatInfoSheet(
    song: Song?,
    mimeType: String?,
    bitrate: Int?,
    sampleRate: Int?,
    bitDepth: Int? = null,
    channelCount: Int? = null,
    formatTag: String? = null,
    provider: String? = null,
    filePath: String? = null,
    activeDecoderInfo: ActiveDecoderInfo? = null,
    hiFiModeEnabled: Boolean = false,
    onSwitchSource: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val colors = MaterialTheme.colorScheme

    val isReducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    // Derive codec once for the single header badge (never repeated across rows).
    val codecName = remember(mimeType, filePath, formatTag) {
        val pathLower = filePath?.lowercase(Locale.ROOT).orEmpty()
        when {
            pathLower.endsWith(".flac") -> "FLAC"
            pathLower.endsWith(".alac") -> "ALAC"
            pathLower.endsWith(".wav") -> "WAV"
            pathLower.endsWith(".aiff") || pathLower.endsWith(".aif") -> "AIFF"
            pathLower.endsWith(".opus") -> "Opus"
            pathLower.endsWith(".m4a") -> "AAC"
            pathLower.endsWith(".mp3") -> "MP3"
            pathLower.endsWith(".ogg") -> "Vorbis"
            formatTag?.contains("FLAC", ignoreCase = true) == true -> "FLAC"
            formatTag?.contains("ALAC", ignoreCase = true) == true -> "ALAC"
            formatTag?.contains("WAV", ignoreCase = true) == true -> "WAV"
            mimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            mimeType?.contains("alac", ignoreCase = true) == true -> "ALAC"
            mimeType?.contains("opus", ignoreCase = true) == true -> "Opus"
            mimeType != null -> {
                val clean = AudioMetaUtils.mimeTypeToFormat(mimeType)
                clean.takeIf { it != "-" }?.uppercase(Locale.ROOT)
                    ?: mimeType.substringAfter("audio/").takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
            }
            else -> null
        }
    }

    val sampleRateText = sampleRate?.takeIf { it > 0 }?.let(::formatRate)
    val bitDepthText = bitDepth?.takeIf { it > 0 }?.let { "$it-bit" }
    val bitrateText = remember(bitrate) {
        when {
            bitrate == null || bitrate <= 0 -> null
            bitrate >= 1000 -> "${bitrate / 1000} kbps"
            else -> "$bitrate bps"
        }
    }
    val channels = when (channelCount) {
        1 -> stringResource(R.string.stream_mono)
        2 -> stringResource(R.string.stream_stereo)
        else -> channelCount?.takeIf { it > 0 }?.let { "$it ch" }
    }

    // Live audio route updates whenever an output connects or disconnects while the sheet is open.
    var audioRouteVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val am = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { audioRouteVersion++ }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { audioRouteVersion++ }
        }
        am?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { runCatching { am?.unregisterAudioDeviceCallback(callback) } }
    }

    val activeAudioOutput = remember(context, audioRouteVersion) {
        resolveActiveAudioDevice(context)
    }
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val nativeSampleRate = remember(audioManager, audioRouteVersion) {
        audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.takeIf { it > 0 }
    }
    val nativeRateText = nativeSampleRate?.let(::formatRate)

    val isFloatSupported = remember { HiFiCapabilityChecker.isSupported() }
    val isFloatActive = hiFiModeEnabled && isFloatSupported

    val resolvedProvider = remember(provider, song, formatTag) {
        when {
            song?.isLocal == true -> LOCAL_STORAGE_SOURCE
            !provider.isNullOrBlank() -> provider
            formatTag?.contains("QOBUZ", ignoreCase = true) == true -> "Qobuz MAX"
            formatTag?.contains("TIDAL", ignoreCase = true) == true -> "Tidal HiFi"
            formatTag?.contains("DEEZER", ignoreCase = true) == true -> "Deezer HiFi"
            song?.id?.startsWith("saavn_") == true -> "JioSaavn"
            song?.youtubeId != null || song?.id?.startsWith("youtube_") == true -> "YouTube Music"
            else -> null
        }
    }
    val localSource = resolvedProvider == LOCAL_STORAGE_SOURCE
    val providerName = resolvedProvider?.let { raw ->
        when (raw.uppercase(Locale.ROOT)) {
            "LOCAL STORAGE" -> "Local"
            "APPLE", "APPLE MUSIC" -> "Apple Music"
            "MONOCHROME" -> "Monochrome"
            "JIOSAAVN" -> "JioSaavn"
            "YOUTUBE" -> "YouTube"
            else -> raw
        }
    }

    val trackSizeText = remember(song, filePath, bitrate) {
        val path = filePath ?: song?.path
        if (!path.isNullOrBlank()) {
            val f = File(path)
            if (f.exists() && f.length() > 0L) {
                return@remember String.format(Locale.US, "%.1f MB", f.length() / (1024.0 * 1024.0))
            }
        }
        val durSec = when {
            (song?.duration ?: 0L) > 1000L -> song!!.duration / 1000.0
            (song?.duration ?: 0L) > 0L -> song!!.duration.toDouble()
            else -> 0.0
        }
        if (bitrate != null && bitrate > 0 && durSec > 0.0) {
            val bytes = (bitrate / 8.0) * durSec
            String.format(Locale.US, "≈ %.1f MB", bytes / (1024.0 * 1024.0))
        } else null
    }

    val localPath = (filePath ?: song?.path ?: song?.contentUriString)?.takeIf {
        it.startsWith("/") || it.startsWith("file:") || it.startsWith("content:")
    }

    val palette = rememberStreamPalette()
    val specPills = remember(palette, bitDepthText, sampleRateText, bitrateText, channels, trackSizeText) {
        buildList {
            bitDepthText?.let { add(StreamSpecPill(Icons.Rounded.HighQuality, it, palette.depth)) }
            sampleRateText?.let { add(StreamSpecPill(Icons.Rounded.Speed, it, palette.rate)) }
            bitrateText?.let { add(StreamSpecPill(Icons.Rounded.Equalizer, it, palette.bitrate)) }
            channels?.let { add(StreamSpecPill(Icons.Rounded.Headphones, it, palette.channels)) }
            trackSizeText?.let { add(StreamSpecPill(Icons.Rounded.Storage, it, palette.size)) }
        }
    }

    val isRateMatched = sampleRate != null && sampleRate > 0 && nativeSampleRate != null && sampleRate == nativeSampleRate
    val hifiStatusLabel = stringResource(
        when {
            isFloatActive -> R.string.stream_float_active
            isFloatSupported -> R.string.stream_float_supported
            else -> R.string.stream_float_off
        }
    )

    // Real, non-redundant pipeline stages (no invented specs, codec omitted inside rows).
    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val softBurst = MaterialShapes.SoftBurst.toShape()
    val clover4 = MaterialShapes.Clover4Leaf.toShape()
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val flower = MaterialShapes.Flower.toShape()

    val outputIcon = remember(activeAudioOutput) { outputIconFor(activeAudioOutput) }
    val pipelineStages = remember(
        providerName, trackSizeText, channels,
        activeDecoderInfo, sampleRate, sampleRateText,
        nativeSampleRate, nativeRateText, isRateMatched,
        hifiStatusLabel, activeAudioOutput, outputIcon,
        palette, localSource,
        cookie9, softBurst, clover4, cookie12, flower,
    ) {
        buildList {
            val sourceDetail = listOfNotNull(channels, trackSizeText).joinToString(" · ").takeIf { it.isNotBlank() }
            if (providerName != null || sourceDetail != null) {
                add(
                    PipelineStage(
                        label = "SOURCE",
                        primaryLine = providerName ?: "Stream",
                        secondaryLine = sourceDetail,
                        icon = if (localSource) Icons.Rounded.AudioFile else Icons.Rounded.GraphicEq,
                        shape = cookie9,
                        accent = palette.depth,
                    )
                )
            }
            if (activeDecoderInfo != null) {
                add(
                    PipelineStage(
                        label = "DECODER",
                        primaryLine = activeDecoderInfo.name,
                        secondaryLine = if (activeDecoderInfo.isHardware) "Hardware accelerated" else "Software decoder",
                        icon = Icons.Rounded.Memory,
                        shape = softBurst,
                        accent = palette.rate,
                    )
                )
            }
            if (sampleRateText != null || nativeRateText != null) {
                val resamplerText = when {
                    isRateMatched && nativeRateText != null -> "Direct match · $nativeRateText"
                    sampleRateText != null && nativeRateText != null -> "$sampleRateText → $nativeRateText"
                    else -> nativeRateText ?: sampleRateText.orEmpty()
                }
                add(
                    PipelineStage(
                        label = "RESAMPLER",
                        primaryLine = resamplerText,
                        secondaryLine = if (isRateMatched) "No sample-rate conversion" else null,
                        icon = Icons.Rounded.Tune,
                        shape = clover4,
                        accent = palette.bitrate,
                    )
                )
            }
            add(
                PipelineStage(
                    label = "ENGINE",
                    primaryLine = hifiStatusLabel,
                    secondaryLine = if (isFloatActive) "Float32 processing" else null,
                    icon = Icons.Rounded.AutoAwesome,
                    shape = cookie12,
                    accent = palette.channels,
                )
            )
            add(
                PipelineStage(
                    label = "OUTPUT",
                    primaryLine = activeAudioOutput,
                    secondaryLine = nativeRateText?.let { "System output · $it" },
                    icon = outputIcon,
                    shape = flower,
                    accent = palette.size,
                )
            )
        }
    }

    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header: title + single codec pill badge + close button (zero shadows).
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.stream_info_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                if (!codecName.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = codecName,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                FilledTonalIconButton(
                    onClick = {
                        scope.launch {
                            sheet.hide()
                            if (!sheet.isVisible) onDismiss()
                        }
                    },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                    ),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.stream_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Unified M3 Expressive Track + Source card with small rounded icon container & small pill button.
            if (song != null || providerName != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (song != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SmartImage(
                                    model = song.albumArtUriString,
                                    contentDescription = null,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.size(50.dp),
                                    contentScale = ContentScale.Crop,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = GoogleSansRounded,
                                        color = colors.onSecondaryContainer.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (song != null && (providerName != null || onSwitchSource != null)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.onSecondaryContainer.copy(alpha = 0.10f)),
                            )
                        }
                        if (providerName != null || onSwitchSource != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.surface,
                                    shadowElevation = 0.dp,
                                    tonalElevation = 0.dp,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ProviderMark(
                                            name = providerName.orEmpty(),
                                            local = localSource,
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.stream_provider),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = GoogleSansRounded,
                                        color = colors.onSecondaryContainer.copy(alpha = 0.72f),
                                    )
                                    Text(
                                        text = providerName ?: "Stream",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (onSwitchSource != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.primary,
                                        contentColor = colors.onPrimary,
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(CircleShape)
                                            .bounceClick(scaleDown = 0.94f) {
                                                scope.launch {
                                                    sheet.hide()
                                                    if (!sheet.isVisible) {
                                                        onDismiss()
                                                        onSwitchSource()
                                                    }
                                                }
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapHoriz,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.stream_change_source),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = GoogleSansRounded,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic compact round spec pills (only real available metrics).
            if (specPills.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    specPills.forEach { pill ->
                        Surface(
                            shape = CircleShape,
                            color = pill.accent.pill,
                            contentColor = pill.accent.onPill,
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = pill.icon,
                                    contentDescription = null,
                                    tint = pill.accent.onPill,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = pill.text,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Slow Gemini-inspired neural audio pipeline card.
            NeuralAudioPipelineCard(
                stages = pipelineStages,
                isRateMatched = isRateMatched,
                isReducedMotion = isReducedMotion,
            )

            // Copyable local/content URI path pill when present.
            if (localPath != null) {
                val copied = stringResource(R.string.stream_path_copied)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurfaceVariant,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .bounceClick(scaleDown = 0.98f) {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Path", localPath))
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = localPath,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.stream_copy_path),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        sheet.hide()
                        if (!sheet.isVisible) onDismiss()
                    }
                },
                shapes = ButtonDefaults.shapes(),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                    focusedElevation = 0.dp,
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.button.base,
                    contentColor = palette.button.label,
                ),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .meshGradient(palette.button)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Done",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/** The button clips these soft, overlapping reflections to its animated Material shape. */
private fun Modifier.meshGradient(finish: ButtonFinish) = drawWithCache {
    val base = Brush.horizontalGradient(
        0f to finish.highlight,
        0.38f to finish.base,
        0.85f to finish.highlight,
        1f to finish.base,
    )

    // Fractional centers and radii let the color fields extend past the capsule edges.
    fun reflection(color: Color, x: Float, y: Float, rx: Float, ry: Float): DrawScope.() -> Unit {
        val center = Offset(size.width * x, size.height * y)
        val radius = (size.width * rx).coerceAtLeast(1f)
        val ratio = size.height * ry / radius
        val brush = Brush.radialGradient(
            0f to color,
            0.20f to color.copy(alpha = 0.91f),
            0.55f to color.copy(alpha = 0.48f),
            0.82f to color.copy(alpha = 0.11f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        )
        return {
            scale(scaleX = 1f, scaleY = ratio, pivot = center) {
                drawCircle(brush, radius, center)
            }
        }
    }

    val reflections = listOf(
        reflection(finish.vivid, 0.37f, 1.06f, 0.34f, 0.62f),
        reflection(finish.vivid, 1.04f, 0.59f, 0.17f, 0.55f),
        reflection(finish.accent, 0.68f, 1.06f, 0.32f, 0.62f),
        reflection(finish.accent, 0.01f, 0.70f, 0.53f, 0.57f),
        reflection(finish.accent, 0.66f, -0.19f, 0.36f, 0.57f),
        reflection(finish.highlight, 0.68f, 0.37f, 0.40f, 0.43f),
        reflection(finish.highlight, 0.10f, 1.10f, 0.30f, 0.41f),
    )
    onDrawBehind {
        drawRect(base)
        reflections.forEach { drawReflection -> drawReflection() }
    }
}

/**
 * Gemini-calm neural signal path card: organic M3 Expressive icon nodes connected by a gradient
 * fiber line with two slow liquid-glowing droplets gliding downward in the draw phase only
 * (zero recompositions per frame, zero drop shadows).
 */
@Composable
private fun NeuralAudioPipelineCard(
    stages: List<PipelineStage>,
    isRateMatched: Boolean,
    isReducedMotion: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val transition = if (!isReducedMotion) rememberInfiniteTransition(label = "neuralPipeline") else null
    // Slow, serene Gemini-paced motion (5.2s flow cycle, 4.4s gentle glow breath).
    val flowPhase: State<Float> = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "neuralFlow",
    ) ?: remember { mutableFloatStateOf(0.28f) }

    val breathPhase: State<Float> = transition?.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "neuralBreath",
    ) ?: remember { mutableFloatStateOf(0.8f) }

    // Measured Y centers relative to the inner Column so the connecting fiber locks onto real rows.
    val nodeCenters = remember(stages.size) { Array(stages.size) { mutableFloatStateOf(-1f) } }
    val spinePrimary = stages.first().accent.signal

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "AUDIO PIPELINE",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.semantics { heading() },
                )
                Surface(
                    shape = CircleShape,
                    color = if (isRateMatched) colors.primaryContainer else colors.surfaceContainerHighest,
                    contentColor = if (isRateMatched) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .drawBehind {
                                    val pulse = breathPhase.value
                                    drawCircle(
                                        color = spinePrimary.copy(alpha = 0.28f * pulse),
                                        radius = size.minDimension * 0.95f * pulse,
                                    )
                                    drawCircle(
                                        color = if (isRateMatched) spinePrimary else colors.onSurfaceVariant,
                                        radius = size.minDimension / 2f,
                                    )
                                },
                        )
                        Text(
                            text = if (isRateMatched) "Live · Direct" else "Live",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithCache {
                        val startY = nodeCenters.first().floatValue
                        val endY = nodeCenters.last().floatValue
                        if (endY <= startY || nodeCenters.any { it.floatValue < 0f }) {
                            return@drawWithCache onDrawBehind {}
                        }
                        val inset = 21.dp.toPx()
                        val spineX = if (layoutDirection == LayoutDirection.Rtl) size.width - inset else inset
                        val lineSpan = endY - startY
                        val strokeWidth = 2.dp.toPx()
                        val tailLen = (lineSpan * 0.22f).coerceAtLeast(24.dp.toPx())
                        val stops = Array(stages.size) { i ->
                            (nodeCenters[i].floatValue - startY) / lineSpan to stages[i].accent.signal
                        }
                        val spine = Brush.verticalGradient(*stops, startY = startY, endY = endY)

                        onDrawBehind {
                            drawLine(
                                brush = spine,
                                start = Offset(spineX, startY),
                                end = Offset(spineX, endY),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round,
                                alpha = 0.42f,
                            )
                            repeat(2) { i ->
                                val t = (flowPhase.value + i * 0.5f) % 1f
                                val y = startY + t * lineSpan
                                val index = stops.indexOfFirst { it.first >= t }.coerceAtLeast(1)
                                val (from, first) = stops[index - 1]
                                val (to, last) = stops[index]
                                val tint = lerp(first, last, (t - from) / (to - from))
                                drawSignal(spineX, y, (y - tailLen).coerceAtLeast(startY), strokeWidth, tint, breathPhase.value)
                            }
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                stages.forEachIndexed { index, stage ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .onGloballyPositioned { coords ->
                                nodeCenters[index].floatValue = coords.positionInParent().y + coords.size.height / 2f
                            }
                            .semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .drawBehind {
                                    // Soft neural halo gently breathes and brightens as an orb glides past.
                                    val breath = breathPhase.value
                                    val startY = nodeCenters.first().floatValue.takeIf { it >= 0f }
                                    val endY = nodeCenters.last().floatValue.takeIf { it > 0f }
                                    val myY = nodeCenters[index].floatValue
                                    val proximity = if (startY != null && endY != null && endY > startY && myY >= 0f) {
                                        val span = endY - startY
                                        val myT = (myY - startY) / span
                                        val p = flowPhase.value
                                        val d1 = minOf(abs(p - myT), 1f - abs(p - myT))
                                        val p2 = (p + 0.5f) % 1f
                                        val d2 = minOf(abs(p2 - myT), 1f - abs(p2 - myT))
                                        val closest = minOf(d1, d2)
                                        (1f - (closest / 0.16f)).coerceIn(0f, 1f)
                                    } else 0f
                                    val haloAlpha = (0.25f + 0.34f * proximity) * breath
                                    val haloRadius = size.minDimension * (0.71f + 0.16f * proximity)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                stage.accent.signal.copy(alpha = haloAlpha),
                                                Color.Transparent,
                                            ),
                                            center = center,
                                            radius = haloRadius,
                                        ),
                                        radius = haloRadius,
                                        center = center,
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(stage.shape)
                                    .background(stage.accent.node),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = stage.icon,
                                    contentDescription = null,
                                    tint = stage.accent.onNode,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = stage.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = stage.primaryLine,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!stage.secondaryLine.isNullOrBlank()) {
                                Text(
                                    text = stage.secondaryLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = GoogleSansRounded,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSignal(
    x: Float,
    y: Float,
    tailY: Float,
    strokeWidth: Float,
    tint: Color,
    breath: Float,
) {
    // Fade the trail toward the preceding stage.
    if (y > tailY) {
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    tint.copy(alpha = 0.32f * breath),
                    tint.copy(alpha = 0.78f * breath),
                ),
                startY = tailY,
                endY = y,
            ),
            start = Offset(x, tailY),
            end = Offset(x, y),
            strokeWidth = strokeWidth * 1.45f,
            cap = StrokeCap.Round,
        )
    }

    // Keep the bright core sharp inside the glow.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                tint.copy(alpha = 0.42f * breath),
                tint.copy(alpha = 0.14f * breath),
                Color.Transparent,
            ),
            center = Offset(x, y),
            radius = 16.dp.toPx(),
        ),
        radius = 16.dp.toPx(),
        center = Offset(x, y),
    )
    drawCircle(
        color = tint.copy(alpha = 0.90f),
        radius = 4.5.dp.toPx(),
        center = Offset(x, y),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = 2.dp.toPx(),
        center = Offset(x, y),
    )
}

@Composable
private fun ProviderMark(name: String, local: Boolean) {
    val size = Modifier.size(26.dp)
    when {
        name.contains("Apple Music", true) -> AppleMusicIcon(size)
        name.contains("Saavn", true) -> Image(painterResource(R.drawable.ic_jiosaavn), null, size)
        name.contains("YouTube", true) -> Image(painterResource(R.drawable.ic_youtube_music), null, size)
        else -> Icon(
            imageVector = if (local) Icons.Rounded.AudioFile else Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun outputIconFor(outputLabel: String): ImageVector {
    val lower = outputLabel.lowercase(Locale.ROOT)
    return when {
        lower.contains("bluetooth") || lower.contains("hearing") -> Icons.Rounded.BluetoothAudio
        lower.contains("usb") -> Icons.Rounded.Usb
        lower.contains("headphone") || lower.contains("wired") || lower.contains("line") -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }
}

private fun formatRate(hz: Int): String = when {
    hz < 1000 -> "$hz Hz"
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> String.format(Locale.getDefault(), "%.1f kHz", hz / 1000.0)
}

private fun resolveActiveAudioDevice(context: Context): String {
    val audioManager = context.getSystemService(AudioManager::class.java)
        ?: return "Default Output"

    val routed: AudioDeviceInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            audioManager.getAudioDevicesForAttributes(attrs).firstOrNull()?.let { attr ->
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { dev ->
                    dev.type == attr.type && (attr.address.isEmpty() || dev.address == attr.address)
                }
            }
        }.getOrNull()
    } else null

    @Suppress("DEPRECATION")
    val legacyWired = runCatching { audioManager.isWiredHeadsetOn }.getOrDefault(false)
    @Suppress("DEPRECATION")
    val legacyA2dp = runCatching { audioManager.isBluetoothA2dpOn }.getOrDefault(false)
    val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val bestDevice = routed ?: devices.maxByOrNull { device ->
        when (device.type) {
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> 6
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_AUX_LINE -> 5
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID -> 4
            AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_DOCK -> 3
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 1
            else -> 0
        }
    }

    if (bestDevice == null || bestDevice.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
        if (legacyWired) return "Wired Headphones"
        if (legacyA2dp) return "Bluetooth"
        if (bestDevice == null) return "Default Audio Output"
    }

    val typeLabel = when (bestDevice.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing Aid"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB DAC / Audio"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_AUX_LINE -> "Line Out"
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI"
        AudioDeviceInfo.TYPE_DOCK -> "Dock"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Phone Earpiece"
        else -> "Audio Output"
    }

    val prodName = bestDevice.productName?.toString()?.takeIf { it.isNotBlank() }
    return if (prodName != null && prodName != typeLabel && !prodName.contains("speaker", ignoreCase = true)) {
        "$typeLabel ($prodName)"
    } else {
        typeLabel
    }
}
