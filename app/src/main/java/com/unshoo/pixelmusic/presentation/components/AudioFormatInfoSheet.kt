@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.components

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.service.player.ActiveDecoderInfo
import com.unshoo.pixelmusic.data.service.player.HiFiCapabilityChecker
import com.unshoo.pixelmusic.presentation.screens.lossless.AppleMusicIcon
import com.unshoo.pixelmusic.utils.AudioMetaUtils
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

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

    val resolvedFormatTag = remember(mimeType, bitrate, sampleRate, bitDepth, formatTag, filePath) {
        AudioMetaUtils.formatAudioMetaLabel(
            mimeType = mimeType,
            bitrate = bitrate,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            formatTag = formatTag,
            filePath = filePath
        )
    }

    val codecName = remember(mimeType, filePath, formatTag) {
        val pathLower = filePath?.lowercase(Locale.ROOT).orEmpty()
        when {
            pathLower.endsWith(".flac") -> "FLAC"
            pathLower.endsWith(".alac") -> "ALAC"
            pathLower.endsWith(".wav") -> "WAV"
            pathLower.endsWith(".aiff") || pathLower.endsWith(".aif") -> "AIFF"
            pathLower.endsWith(".opus") -> "Opus"
            pathLower.endsWith(".m4a") -> "AAC / M4A"
            pathLower.endsWith(".mp3") -> "MP3"
            pathLower.endsWith(".ogg") -> "Ogg Vorbis"
            formatTag?.contains("FLAC", ignoreCase = true) == true -> "FLAC"
            formatTag?.contains("ALAC", ignoreCase = true) == true -> "ALAC"
            formatTag?.contains("WAV", ignoreCase = true) == true -> "WAV"
            mimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            mimeType?.contains("alac", ignoreCase = true) == true -> "ALAC"
            mimeType?.contains("opus", ignoreCase = true) == true -> "Opus"
            mimeType != null -> {
                val clean = AudioMetaUtils.mimeTypeToFormat(mimeType)
                if (clean != "-") clean.uppercase(Locale.ROOT) else mimeType.substringAfter("audio/").uppercase(Locale.ROOT)
            }
            else -> "Unknown"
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

    // Live: re-resolve whenever an output is plugged in or removed while the sheet is open.
    var audioRouteVersion by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(context) {
        val am = context.getSystemService(AudioManager::class.java)
        val callback = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { audioRouteVersion++ }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { audioRouteVersion++ }
        }
        am?.registerAudioDeviceCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { runCatching { am?.unregisterAudioDeviceCallback(callback) } }
    }
    val activeAudioOutput = remember(context, audioRouteVersion) {
        resolveActiveAudioDevice(context)
    }

    val isFloatSupported = remember {
        HiFiCapabilityChecker.isSupported()
    }
    val isFloatActive = hiFiModeEnabled && isFloatSupported

    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val nativeSampleRate = remember(audioManager, audioRouteVersion) {
        audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.takeIf { it > 0 }
    }

    val resolvedProvider = remember(provider, song, filePath, formatTag) {
        when {
            !provider.isNullOrBlank() -> provider
            formatTag?.contains("QOBUZ", ignoreCase = true) == true -> "Qobuz MAX"
            formatTag?.contains("TIDAL", ignoreCase = true) == true -> "Tidal HiFi"
            formatTag?.contains("DEEZER", ignoreCase = true) == true -> "Deezer HiFi"
            song?.isLocal == true -> "Local Storage"
            song?.id?.startsWith("saavn_") == true -> "JioSaavn"
            song?.youtubeId != null || song?.id?.startsWith("youtube_") == true -> "YouTube Music"
            else -> "Online Stream"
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

    val colors = MaterialTheme.colorScheme
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val localPath = (filePath ?: song?.path ?: song?.contentUriString)?.takeIf {
        it.startsWith("/") || it.startsWith("file:") || it.startsWith("content:")
    }
    val providerName = when (resolvedProvider.uppercase(Locale.ROOT)) {
        "APPLE", "APPLE MUSIC" -> "Apple Music"
        "MONOCHROME" -> "Monochrome"
        "JIOSAAVN" -> "JioSaavn"
        "YOUTUBE" -> "YouTube"
        else -> resolvedProvider
    }
    val channels = when (channelCount) {
        1 -> stringResource(R.string.stream_mono)
        2 -> stringResource(R.string.stream_stereo)
        else -> channelCount?.takeIf { it > 0 }?.toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = colors.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scrollState)
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.stream_info_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                FilledTonalIconButton(onClick = {
                    scope.launch {
                        sheet.hide()
                        if (!sheet.isVisible) onDismiss()
                    }
                }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.stream_close))
                }
            }
            if (song != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SmartImage(
                        model = song.albumArtUriString, contentDescription = null,
                        shape = MaterialTheme.shapes.large, modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Crop,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.secondaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ProviderMark(providerName, song?.isLocal == true)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.stream_provider), style = MaterialTheme.typography.labelMedium)
                            Text(providerName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (onSwitchSource != null) {
                        Button(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                scope.launch {
                                    sheet.hide()
                                    if (!sheet.isVisible) {
                                        onDismiss()
                                        onSwitchSource()
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.stream_change_source))
                        }
                    }
                }
            }

            InfoHeading(Icons.Rounded.GraphicEq, stringResource(R.string.stream_format))
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(codecName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (!resolvedFormatTag.isNullOrBlank() && !resolvedFormatTag.equals(codecName, true)) {
                        Surface(shape = MaterialTheme.shapes.large, color = colors.tertiaryContainer) {
                            Text(resolvedFormatTag, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    FormatSpecRow(stringResource(R.string.stream_depth), bitDepthText)
                    FormatSpecRow(stringResource(R.string.stream_rate), sampleRateText)
                    FormatSpecRow(stringResource(R.string.stream_bitrate), bitrateText)
                    FormatSpecRow(stringResource(R.string.stream_channels), channels)
                    FormatSpecRow(stringResource(R.string.stream_size), trackSizeText)
                }
            }

            InfoHeading(Icons.Rounded.Headphones, stringResource(R.string.stream_output))
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormatSpecRow(stringResource(R.string.stream_device), activeAudioOutput)
                    FormatSpecRow(stringResource(R.string.stream_output_rate), nativeSampleRate?.let(::formatRate))
                    FormatSpecRow(stringResource(R.string.stream_hifi), stringResource(
                        when {
                            isFloatActive -> R.string.stream_float_active
                            isFloatSupported -> R.string.stream_float_supported
                            else -> R.string.stream_float_off
                        }
                    ))
                    FormatSpecRow(stringResource(R.string.stream_decoder), activeDecoderInfo?.name)
                }
            }

            if (localPath != null) {
                val copied = stringResource(R.string.stream_path_copied)
                Surface(
                    onClick = {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Path", localPath))
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh,
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(localPath, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Icon(Icons.Rounded.ContentCopy, stringResource(R.string.stream_copy_path))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderMark(name: String, local: Boolean) {
    val size = Modifier.size(52.dp)
    when {
        name.contains("Apple Music", true) -> AppleMusicIcon(size)
        name.contains("Saavn", true) -> Image(painterResource(R.drawable.ic_jiosaavn), null, size)
        name.contains("YouTube", true) -> Image(painterResource(R.drawable.ic_youtube_music), null, size)
        else -> Surface(size, shape = MaterialShapes.Cookie12Sided.toShape(), color = MaterialTheme.colorScheme.primary) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (local) Icons.Rounded.AudioFile else Icons.Rounded.GraphicEq, null, Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun InfoHeading(icon: ImageVector, text: String) {
    Row(Modifier.semantics { heading() }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FormatSpecRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.45f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.55f), style = MaterialTheme.typography.titleSmall)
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

    // Android 13+: ask the audio policy where media is actually routed right now.
    val routed: AudioDeviceInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            val attrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            audioManager.getAudioDevicesForAttributes(attrs).firstOrNull()?.let { attr ->
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { dev ->
                    dev.type == attr.type && (attr.address.isEmpty() || dev.address == attr.address)
                }
            }
        }.getOrNull()
    } else null

    // Older Android (and fallback): the output Android routes media to is the most "external"
    // one that is connected. Covers every wired/USB/Bluetooth/line type, not just the common ones,
    // and also trusts the legacy wired/A2DP flags, which some OEM builds (e.g. MIUI) report even
    // when the wired jack is not listed as a separate device.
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
    val fullName = if (prodName != null && prodName != typeLabel && !prodName.contains("speaker", ignoreCase = true)) {
        "$typeLabel ($prodName)"
    } else {
        typeLabel
    }

    return fullName
}
