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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.MutableCubic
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

@Immutable
private data class StageColors(
    val node: MeshColors,
    val signal: Color,
)

@Immutable
private data class MeshColors(
    val base: Color,
    val vivid: Color,
    val accent: Color,
    val highlight: Color,
    val label: Color,
)

@Immutable
private data class StreamPalette(
    val source: StageColors,
    val decoder: StageColors,
    val resampler: StageColors,
    val engine: StageColors,
    val output: StageColors,
    val button: MeshColors,
)

@Composable
private fun rememberStreamPalette(): StreamPalette {
    val colors = MaterialTheme.colorScheme
    return remember(colors) {
        val light = colors.surface.luminance() > 0.5f
        val primary = Hct.fromInt(colors.primary.toArgb())
        val baseHue = if (primary.chroma < 8.0) 305.0 else primary.hue

        fun accent(rotation: Double, darkNode: Color, darkIcon: Color): StageColors {
            val hue = if (light) baseHue + rotation else Hct.fromInt(darkNode.toArgb()).hue
            fun tone(offset: Double, chroma: Double, value: Double) =
                Color(Hct.from(hue + offset, chroma, value).toInt())

            val node = MeshColors(
                base = if (light) tone(0.0, 38.0, 81.0) else darkNode,
                vivid = tone(0.0, 58.0, 72.0),
                accent = tone(50.0, 50.0, 76.0),
                highlight = tone(-12.0, 30.0, 91.0),
                label = if (light) tone(0.0, 52.0, 23.0) else darkIcon,
            )
            return StageColors(node, if (light) tone(0.0, 52.0, 48.0) else darkNode)
        }

        // A warm primary gives coral and gold. Rotate both together for other
        // album colors and retain neutral tones for monochrome themes.
        fun finishColor(rotation: Double, chroma: Double, tone: Double): Color {
            val saturation = if (primary.chroma < 8.0) primary.chroma else chroma
            return Color(Hct.from(primary.hue + rotation, saturation, tone).toInt())
        }
        val lift = if (light) 0.0 else 4.0

        StreamPalette(
            source = accent(0.0, colors.primary, colors.onPrimary),
            decoder = accent(-55.0, colors.tertiary, colors.onTertiary),
            resampler = accent(-144.0, colors.secondary, colors.onSecondary),
            engine = accent(100.0, colors.primary, colors.onPrimary),
            output = accent(48.0, colors.tertiary, colors.onTertiary),
            button = MeshColors(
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
    val shape: Shape,
)

@Immutable
private data class PipelineStage(
    val label: String,
    val primaryLine: String,
    val secondaryLine: String?,
    val icon: ImageVector,
    val morph: Morph,
    val accent: StageColors,
)

private object PipelineMorphs {
    val source = Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf)
    val decoder = Morph(MaterialShapes.SoftBurst, MaterialShapes.Cookie6Sided)
    val resampler = Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Cookie9Sided)
    val engine = Morph(MaterialShapes.Cookie12Sided, MaterialShapes.Flower)
    val output = Morph(MaterialShapes.Flower, MaterialShapes.Cookie9Sided)
}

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

    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val clover4 = MaterialShapes.Clover4Leaf.toShape()
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val flower = MaterialShapes.Flower.toShape()

    val palette = rememberStreamPalette()
    val specPills = buildList {
        bitDepthText?.let { add(StreamSpecPill(Icons.Rounded.HighQuality, it, cookie9)) }
        sampleRateText?.let { add(StreamSpecPill(Icons.Rounded.Speed, it, CircleShape)) }
        bitrateText?.let { add(StreamSpecPill(Icons.Rounded.Equalizer, it, flower)) }
        channels?.let { add(StreamSpecPill(Icons.Rounded.Headphones, it, clover4)) }
        trackSizeText?.let { add(StreamSpecPill(Icons.Rounded.Storage, it, cookie12)) }
    }

    val isRateMatched = sampleRate != null && sampleRate > 0 && nativeSampleRate != null && sampleRate == nativeSampleRate
    val hifiStatusLabel = stringResource(
        when {
            isFloatActive -> R.string.stream_float_active
            isFloatSupported -> R.string.stream_float_supported
            else -> R.string.stream_float_off
        }
    )

    val outputIcon = remember(activeAudioOutput) { outputIconFor(activeAudioOutput) }
    val pipelineStages = remember(
        providerName, trackSizeText, channels,
        activeDecoderInfo, sampleRate, sampleRateText,
        nativeSampleRate, nativeRateText, isRateMatched,
        hifiStatusLabel, activeAudioOutput, outputIcon,
        palette, localSource,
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
                        morph = PipelineMorphs.source,
                        accent = palette.source,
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
                        morph = PipelineMorphs.decoder,
                        accent = palette.decoder,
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
                        morph = PipelineMorphs.resampler,
                        accent = palette.resampler,
                    )
                )
            }
            add(
                PipelineStage(
                    label = "ENGINE",
                    primaryLine = hifiStatusLabel,
                    secondaryLine = if (isFloatActive) "Float32 processing" else null,
                    icon = Icons.Rounded.AutoAwesome,
                    morph = PipelineMorphs.engine,
                    accent = palette.engine,
                )
            )
            add(
                PipelineStage(
                    label = "OUTPUT",
                    primaryLine = activeAudioOutput,
                    secondaryLine = nativeRateText?.let { "System output · $it" },
                    icon = outputIcon,
                    morph = PipelineMorphs.output,
                    accent = palette.output,
                )
            )
        }
    }

    val transition = if (!isReducedMotion) rememberInfiniteTransition(label = "neuralPipeline") else null
    val flowPhase: State<Float> = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "neuralFlow",
    ) ?: remember { mutableFloatStateOf(0.28f) }

    val span = remember(pipelineStages.size) { mutableFloatStateOf(0f) }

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

            if (specPills.isNotEmpty()) StreamSpecs(specPills)

            NeuralAudioPipelineCard(
                stages = pipelineStages,
                flowPhase = flowPhase,
                transition = transition,
                onSpanMeasured = { span.floatValue = it },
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
                        .meshGradient(palette.button) { radius ->
                            val length = span.floatValue
                            if (isReducedMotion || length <= 0f) 0f else
                                (PipelineMotion.signalY(flowPhase.value, 0f, length, radius) - length) / radius
                        }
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

@Composable
private fun StreamSpecs(pills: List<StreamSpecPill>) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        // Prefer 3 + 2 or 2 + 2, and let longer labels wrap to the next row as a unit.
        maxItemsInEachRow = if (pills.size == 4) 2 else 3,
    ) {
        pills.forEach { pill ->
            Row(
                modifier = Modifier
                    .background(colors.surfaceContainerHigh, CircleShape)
                    .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(colors.onSurfaceVariant.copy(alpha = 0.09f), pill.shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = pill.icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = pill.text,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.onSurface,
                )
            }
        }
    }
}

private data class HalftoneDot(val point: Offset, val radius: Float, val delay: Float)

private fun Modifier.pipelineNode(
    morph: Morph,
    color: Color,
    passage: (radius: Float) -> Float,
) = drawWithCache {
    val cubic = MutableCubic()
    fun Path.buildOutline(progress: Float) {
        rewind()
        var first = true
        morph.forEachCubic(progress, cubic) {
            if (first) {
                moveTo(it.anchor0X * size.width, it.anchor0Y * size.height)
                first = false
            }
            cubicTo(
                it.control0X * size.width, it.control0Y * size.height,
                it.control1X * size.width, it.control1Y * size.height,
                it.anchor1X * size.width, it.anchor1Y * size.height,
            )
        }
        close()
    }

    val dots = mutableListOf<HalftoneDot>()
    val step = 2.6.dp.toPx()
    val radius = size.minDimension / 2f
    val midpoint = Offset(size.width / 2f, size.height / 2f)
    val maxDot = 0.88.dp.toPx()
    for (row in 0..(size.height / step).toInt()) {
        val y = row * step
        var x = (row % 2) * step / 2f
        while (x < size.width) {
            val point = Offset(x, y)
            val relative = (point - midpoint) / radius
            val strength = ((relative.getDistance() - 0.45f) / 0.48f).coerceIn(0f, 1f)
            if (strength > 0f) {
                dots += HalftoneDot(point, maxDot * strength, PipelineMotion.delay(relative.x, relative.y))
            }
            x += step
        }
    }

    fun Path.halftone(offset: Float) {
        rewind()
        dots.forEach { dot ->
            val wave = PipelineMotion.ripple(offset, dot.delay)
            val drift = Offset((dot.point.x - midpoint.x) * 0.12f, radius * 0.08f) * wave
            addOval(Rect(dot.point + drift, dot.radius * (1f + 0.3f * wave)))
        }
    }

    val outline = Path().apply { buildOutline(0f) }
    val pattern = Path().apply { halftone(PipelineMotion.REST) }
    var wasMoving = false
    onDrawWithContent {
        val offset = passage(radius)
        val moving = offset != PipelineMotion.REST
        if (moving || wasMoving) {
            outline.buildOutline(PipelineMotion.morphProgress(offset))
            pattern.halftone(offset)
        }
        wasMoving = moving
        clipPath(outline) {
            this@onDrawWithContent.drawContent()
            drawPath(pattern, color, alpha = 0.23f)
        }
    }
}

/** Draw the same smooth color fields within the button and each clipped pipeline node. */
private fun Modifier.meshGradient(
    finish: MeshColors,
    waveDistance: ((Float) -> Float)? = null,
) = drawWithCache {
    val nodeRadius = PipelineNodeRadius.toPx()
    val rtl = layoutDirection == LayoutDirection.Rtl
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
            val wave = if (waveDistance == null) 0f else PipelineMotion.waterWave(
                waveDistance(nodeRadius), if (rtl) 1f - x else x,
            )
            translate(left = size.width * wave * (if (rtl) -0.055f else 0.055f), top = size.height * wave * 0.32f) {
                scale(scaleX = 1f, scaleY = ratio, pivot = center) {
                    drawCircle(brush, radius, center)
                }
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

private val PipelineNodeRadius = 20.dp

/** Read the shared flow phase only while drawing, keeping the labels and icons still. */
@Composable
private fun NeuralAudioPipelineCard(
    stages: List<PipelineStage>,
    flowPhase: State<Float>,
    transition: androidx.compose.animation.core.InfiniteTransition?,
    onSpanMeasured: (Float) -> Unit,
    isReducedMotion: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val rotation = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(32000, easing = LinearEasing)),
        label = "pipelineRotation",
    )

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
            Text(
                text = "AUDIO PIPELINE",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )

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
                        val radius = PipelineNodeRadius.toPx()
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
                            val y = PipelineMotion.signalY(flowPhase.value, startY, endY, radius)
                            if (y in startY..endY) {
                                val t = (y - startY) / lineSpan
                                val index = stops.indexOfFirst { it.first >= t }.coerceAtLeast(1)
                                val (from, first) = stops[index - 1]
                                val (to, last) = stops[index]
                                val tint = lerp(first, last, (t - from) / (to - from))
                                drawSignal(spineX, y, (y - radius).coerceAtLeast(startY), strokeWidth, tint, breathPhase.value)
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
                                val start = nodeCenters.first().floatValue
                                val end = nodeCenters.last().floatValue
                                if (start >= 0f && end > start) onSpanMeasured(end - start)
                            }
                            .semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Spacer(
                                Modifier
                                    .size(PipelineNodeRadius * 2)
                                    .graphicsLayer {
                                        rotationZ = (rotation?.value ?: 0f) * (if (index % 2 == 0) 1f else -1f)
                                    }
                                    .pipelineNode(stage.morph, stage.accent.node.label) { radius ->
                                        if (isReducedMotion) PipelineMotion.REST else PipelineMotion.passage(
                                            flowPhase.value,
                                            nodeCenters.first().floatValue,
                                            nodeCenters.last().floatValue,
                                            nodeCenters[index].floatValue,
                                            radius,
                                        )
                                    }
                                    .meshGradient(stage.accent.node)
                            )
                            Icon(
                                imageVector = stage.icon,
                                contentDescription = null,
                                tint = stage.accent.node.label,
                                modifier = Modifier.size(20.dp),
                            )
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
            strokeWidth = strokeWidth * 1.2f,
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
            radius = 8.dp.toPx(),
        ),
        radius = 8.dp.toPx(),
        center = Offset(x, y),
    )
    drawCircle(
        color = tint.copy(alpha = 0.90f),
        radius = 2.7.dp.toPx(),
        center = Offset(x, y),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = 1.1.dp.toPx(),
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
