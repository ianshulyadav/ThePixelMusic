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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LibraryMusic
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
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.material.color.utilities.Hct
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.service.player.ActiveDecoderInfo
import com.unshoo.pixelmusic.data.service.player.HiFiCapabilityChecker
import com.unshoo.pixelmusic.presentation.screens.lossless.AppleMusicIcon
import com.unshoo.pixelmusic.presentation.viewmodel.LOCAL_STORAGE_SOURCE
import com.unshoo.pixelmusic.presentation.viewmodel.ThemeStateHolder
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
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
internal data class MeshColors(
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

private fun buttonMesh(primary: Hct, light: Boolean): MeshColors {
    // Rotate the color fields together, keeping monochrome themes neutral.
    fun tone(rotation: Double, chroma: Double, value: Double): Color {
        val saturation = if (primary.chroma < 8.0) primary.chroma else chroma
        return Color(Hct.from(primary.hue + rotation, saturation, value).toInt())
    }
    val lift = if (light) 0.0 else 4.0
    return MeshColors(
        base = tone(-4.0, 55.0, 71.0 + lift),
        vivid = tone(0.0, 74.0, 64.0 + lift),
        accent = tone(53.0, 51.0, 62.0 + lift),
        highlight = tone(-7.0, 34.0, 79.0 + lift),
        label = tone(0.0, 14.0, 13.0),
    )
}

@Composable
private fun rememberStreamPalette(): StreamPalette {
    val colors = MaterialTheme.colorScheme
    return remember(colors) {
        val light = colors.surface.luminance() > 0.5f
        val primary = Hct.fromInt(colors.primary.toArgb())
        val baseHue = if (primary.chroma < 8.0) 305.0 else primary.hue

        fun accent(rotation: Double): StageColors {
            val hue = baseHue + rotation
            fun tone(offset: Double, chroma: Double, value: Double) =
                Color(Hct.from(hue + offset, chroma, value).toInt())

            val node = MeshColors(
                base = tone(0.0, 38.0, if (light) 81.0 else 84.0),
                vivid = tone(0.0, 58.0, 72.0),
                accent = tone(50.0, 50.0, 76.0),
                highlight = tone(-12.0, 30.0, 91.0),
                label = tone(0.0, 52.0, if (light) 23.0 else 19.0),
            )
            return StageColors(node, tone(0.0, 52.0, if (light) 48.0 else 76.0))
        }

        StreamPalette(
            source = accent(0.0),
            decoder = accent(-55.0),
            resampler = accent(-144.0),
            engine = accent(100.0),
            output = accent(48.0),
            button = buttonMesh(primary, light),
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
private fun StreamInfoTheme(
    artwork: String?,
    themeStateHolder: ThemeStateHolder,
    content: @Composable () -> Unit,
) {
    // Scope collection to this artwork so a song change cannot reuse the previous cover's colors.
    val palette = key(artwork) {
        val schemes = remember(themeStateHolder, artwork) {
            themeStateHolder.getAlbumColorSchemeFlow(artwork.orEmpty())
        }
        schemes.collectAsStateWithLifecycle().value
    }
    val scheme = if (LocalPixelMusicDarkTheme.current) palette?.dark else palette?.light
    // Keep the native touch origin and clipping. Each button supplies its own contrasting ink.
    val touchRipple = remember {
        RippleConfiguration(
            rippleAlpha = RippleAlpha(
                pressedAlpha = 0.20f,
                focusedAlpha = 0.12f,
                hoveredAlpha = 0.08f,
                draggedAlpha = 0.16f,
            ),
        )
    }
    MaterialTheme(colorScheme = scheme ?: MaterialTheme.colorScheme) {
        CompositionLocalProvider(LocalRippleConfiguration provides touchRipple, content = content)
    }
}

@Composable
fun AudioFormatInfoSheet(
    themeStateHolder: ThemeStateHolder,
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
    onSelectSource: ((String?) -> Unit)? = null,
    onDismiss: () -> Unit
) = StreamInfoTheme(song?.albumArtUriString, themeStateHolder) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val mediaId = song?.takeUnless { it.isLocal }?.streamSourceMediaId()?.takeIf { it.isNotBlank() }
    val canSwitch = mediaId != null && onSelectSource != null
    var choosing by remember(song?.id, mediaId, canSwitch) { mutableStateOf(false) }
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

    val codecName = remember(mimeType, filePath, formatTag) {
        val pathLower = filePath?.lowercase(Locale.ROOT).orEmpty()
        when {
            mimeType?.contains("opus", ignoreCase = true) == true ||
                formatTag?.contains("opus", ignoreCase = true) == true -> "Opus"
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
            song?.isTelegram == true || song?.contentUriString?.startsWith("telegram://") == true ->
                if (!provider.isNullOrBlank() && provider != LOCAL_STORAGE_SOURCE && provider != "YouTube") provider else "Telegram"
            !provider.isNullOrBlank() -> provider
            song?.id?.startsWith("monochrome_") == true ||
                song?.contentUriString?.startsWith("monochrome://") == true -> "Monochrome"
            formatTag?.contains("QOBUZ", ignoreCase = true) == true -> "Qobuz MAX"
            formatTag?.contains("TIDAL", ignoreCase = true) == true -> "Tidal HiFi"
            formatTag?.contains("DEEZER", ignoreCase = true) == true -> "Deezer HiFi"
            song?.id?.startsWith("saavn_") == true -> "JioSaavn"
            song?.youtubeId != null || song?.id?.startsWith("youtube_") == true -> "YouTube Music"
            else -> null
        }
    }
    val source = remember(resolvedProvider) { StreamProvider.from(resolvedProvider) }
    val providerName = source?.displayName ?: resolvedProvider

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
        codecName?.takeIf { it.isNotBlank() }?.let {
            add(StreamSpecPill(Icons.Rounded.GraphicEq, it, MaterialShapes.SoftBurst.toShape()))
        }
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
    val pipelineLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales
    val pipelineStages = remember(
        pipelineLocale,
        providerName, trackSizeText, channels,
        activeDecoderInfo, sampleRate, sampleRateText,
        nativeSampleRate, nativeRateText, isRateMatched,
        hifiStatusLabel, activeAudioOutput, outputIcon,
        palette, source,
    ) {
        buildList {
            val sourceDetail = listOfNotNull(channels, trackSizeText).joinToString(" · ").takeIf { it.isNotBlank() }
            if (providerName != null || sourceDetail != null) {
                add(
                    PipelineStage(
                        label = context.getString(R.string.ui_label_source),
                        primaryLine = providerName ?: context.getString(R.string.ui_label_stream),
                        secondaryLine = sourceDetail,
                        icon = if (source == StreamProvider.LOCAL) Icons.Rounded.AudioFile else Icons.Rounded.GraphicEq,
                        morph = PipelineMorphs.source,
                        accent = palette.source,
                    )
                )
            }
            if (activeDecoderInfo != null) {
                add(
                    PipelineStage(
                        label = context.getString(R.string.ui_label_decoder),
                        primaryLine = activeDecoderInfo.name,
                        secondaryLine = if (activeDecoderInfo.isHardware) context.getString(R.string.ui_label_hardware_accelerated) else context.getString(R.string.ui_label_software_decoder),
                        icon = Icons.Rounded.Memory,
                        morph = PipelineMorphs.decoder,
                        accent = palette.decoder,
                    )
                )
            }
            if (sampleRateText != null || nativeRateText != null) {
                val resamplerText = when {
                    isRateMatched && nativeRateText != null -> context.getString(R.string.ui_label_direct_match_1_s, nativeRateText)
                    sampleRateText != null && nativeRateText != null -> "$sampleRateText → $nativeRateText"
                    else -> nativeRateText ?: sampleRateText.orEmpty()
                }
                add(
                    PipelineStage(
                        label = context.getString(R.string.ui_label_resampler),
                        primaryLine = resamplerText,
                        secondaryLine = if (isRateMatched) context.getString(R.string.ui_label_no_sample_rate_conversion) else null,
                        icon = Icons.Rounded.Tune,
                        morph = PipelineMorphs.resampler,
                        accent = palette.resampler,
                    )
                )
            }
            add(
                PipelineStage(
                    label = context.getString(R.string.ui_label_engine),
                    primaryLine = hifiStatusLabel,
                    secondaryLine = if (isFloatActive) context.getString(R.string.ui_label_float32_processing) else null,
                    icon = Icons.Rounded.AutoAwesome,
                    morph = PipelineMorphs.engine,
                    accent = palette.engine,
                )
            )
            add(
                PipelineStage(
                    label = context.getString(R.string.ui_label_output),
                    primaryLine = activeAudioOutput,
                    secondaryLine = nativeRateText?.let { context.getString(R.string.ui_label_system_output_1_s, it) },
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
            animation = tween(durationMillis = 5700, easing = LinearEasing),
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
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !choosing),
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        PlayerDialogBars()
        BackHandler(enabled = choosing) { choosing = false }
        val canScroll by remember(scrollState) {
            derivedStateOf { scrollState.maxValue in 1 until Int.MAX_VALUE }
        }
        // Disable overscroll so downward drags at the top hand off directly to the sheet without stalling.
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, enabled = canScroll)
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.stream_info_title),
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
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

            if (providerName != null || canSwitch) {
                StreamTrackCard(
                    providerName = providerName,
                    provider = source,
                    accent = palette.source.node,
                    choosing = choosing,
                    onSwitch = if (canSwitch) ({ choosing = !choosing }) else null,
                )
            }

            if (specPills.isNotEmpty()) StreamSpecs(specPills)

            StreamSourceCard(
                mediaId = mediaId,
                activeName = providerName,
                choosing = choosing,
                reducedMotion = isReducedMotion,
                onCancel = { choosing = false },
                onSelect = { id ->
                    if (choosing) {
                        choosing = false
                        onSelectSource?.invoke(id)
                    }
                },
                badge = { option, index, passage ->
                    val stage = pipelineStages[index % pipelineStages.size]
                    SourceOptionBadge(option, stage, passage)
                },
            ) {
                NeuralAudioPipelineCard(
                    stages = pipelineStages,
                    flowPhase = flowPhase,
                    transition = transition,
                    onSpanMeasured = { span.floatValue = it },
                    isReducedMotion = isReducedMotion,
                )
            }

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
                        text = stringResource(R.string.ui_label_done),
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
}

@Composable
private fun StreamTrackCard(
    providerName: String?,
    provider: StreamProvider?,
    accent: MeshColors,
    choosing: Boolean,
    onSwitch: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    // Standalone rounded provider card aligned with the pipeline's icon axis and text inset.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, RoundedCornerShape(24.dp))
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    lerp(colors.surfaceContainerHighest, colors.primary, 0.10f),
                    MaterialShapes.Cookie12Sided.toShape(),
                ),
            contentAlignment = Alignment.Center,
        ) {
            ProviderMark(provider, Modifier.size(24.dp), colors.onSurface)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 6.dp)) {
            Text(
                text = stringResource(R.string.stream_provider).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = providerName ?: stringResource(R.string.ui_label_stream),
                style = MaterialTheme.typography.titleSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onSwitch != null) SwitchSourceButton(accent, choosing, onSwitch)
    }
}

@Composable
private fun SwitchSourceButton(accent: MeshColors, choosing: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(start = 5.dp, top = 5.dp, end = 14.dp, bottom = 5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .pipelineNode(PipelineMorphs.source, accent.label) { PipelineMotion.REST }
                .meshGradient(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (choosing) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = accent.label,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(if (choosing) R.string.stream_back else R.string.stream_change_source),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StreamSpecs(pills: List<StreamSpecPill>) {
    val colors = MaterialTheme.colorScheme
    val compact = pills.size == 6
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        // Keep each icon and value together when the available width requires wrapping.
        maxItemsInEachRow = if (pills.size == 4) 2 else 3,
    ) {
        pills.forEach { pill ->
            Row(
                modifier = Modifier
                    .background(colors.surfaceContainerHigh, CircleShape)
                    .padding(start = 4.dp, end = if (compact) 9.dp else 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(colors.onSurfaceVariant.copy(alpha = 0.09f), pill.shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = pill.icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = pill.text,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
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
internal fun Modifier.meshGradient(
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

private val PipelineNodeRadius = 19.dp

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.ui_label_audio_pipeline),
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
                            fontSize = 13.sp,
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
                                fontSize = 11.5.sp,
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
private fun SourceOptionBadge(option: StreamSourceOption, stage: PipelineStage, passage: State<Float>) {
    val dark = LocalPixelMusicDarkTheme.current
    val pitch = Color(0xFF19191B)
    val fill = if (dark) pitch else Color.White
    val ink = if (dark) Color.White else pitch
    Box(
        modifier = Modifier.size(PipelineNodeRadius * 2)
            .pipelineNode(stage.morph, ink.copy(alpha = 0.35f)) { passage.value }
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        if (option.provider != null) {
            ProviderMark(option.provider, Modifier.size(22.dp), ink)
        } else {
            Icon(
                imageVector = if (option.id == null) Icons.Rounded.AutoAwesome else Icons.Rounded.Extension,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ProviderMark(provider: StreamProvider?, modifier: Modifier, tint: Color) {
    when (provider) {
        StreamProvider.APPLE -> AppleMusicIcon(modifier)
        StreamProvider.SAAVN -> Image(painterResource(R.drawable.ic_jiosaavn), null, modifier)
        StreamProvider.YOUTUBE -> Image(painterResource(R.drawable.ic_youtube_music), null, modifier)
        StreamProvider.MONOCHROME -> Icon(painterResource(R.drawable.ic_monochrome_provider), null, modifier, tint)
        StreamProvider.LOCAL -> Icon(Icons.Rounded.LibraryMusic, null, modifier, tint)
        StreamProvider.TELEGRAM -> Icon(painterResource(R.drawable.telegram), null, modifier, tint)
        null -> Icon(Icons.Rounded.GraphicEq, null, modifier, tint)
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

internal data class MixButtonStyle(val background: Modifier, val label: Color, val highlight: Color)

/** Shared mesh and contrast colors. Each sheet supplies its own shape and press feedback. */
@Composable
internal fun rememberMixButtonStyle(): MixButtonStyle {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    return remember(scheme.primary, light) {
        val finish = buttonMesh(Hct.fromInt(scheme.primary.toArgb()), light)
        val mesh = Modifier.meshGradient(finish)
        MixButtonStyle(
            background = if (light) mesh.background(Color.White.copy(alpha = 0.14f)) else mesh,
            label = finish.label,
            highlight = finish.highlight,
        )
    }
}

@Composable
internal fun PlayerMixPill(title: String, icon: ImageVector, onClick: () -> Unit) {
    val finish = rememberMixButtonStyle()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .optionPress(finish.label, onClick = onClick)
            .then(finish.background)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Box(
            modifier = Modifier.size(34.dp).pipelineNode(PipelineMorphs.source, finish.label) { PipelineMotion.REST }
                .background(finish.highlight.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = finish.label)
        }
        Text(title, color = finish.label, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
