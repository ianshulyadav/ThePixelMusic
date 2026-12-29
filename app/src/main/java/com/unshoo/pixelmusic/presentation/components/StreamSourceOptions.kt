package com.unshoo.pixelmusic.presentation.components

import android.content.Context
import com.unshoo.pixelmusic.data.addons.InstalledAddon
import com.unshoo.pixelmusic.data.addons.UnifiedSongSourceOverride
import com.unshoo.pixelmusic.data.addons.UnifiedSourceId
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import com.unshoo.pixelmusic.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class StreamSourceOption(
    val id: String?,
    val title: String,
    val detail: String,
    val provider: StreamProvider? = null,
)

internal data class StreamSourceOptions(
    val entries: List<StreamSourceOption>,
    val pinnedId: String?,
    val playingId: String?,
)

internal fun Song.streamSourceMediaId(): String =
    youtubeId?.takeIf { it.isNotBlank() }
        ?: contentUriString.takeIf { it.startsWith("youtube://") }?.removePrefix("youtube://")
        ?: id.removePrefix("youtube_")

internal suspend fun loadStreamSources(context: Context, mediaId: String): StreamSourceOptions =
    withContext(Dispatchers.IO) {
        // Use one settings snapshot for the order, enabled flags, addons and saved choice.
        val settings = LosslessStreamResolver.readSettings(context)
        val enabled = buildSet {
            add(AudioSourceType.YOUTUBE)
            if (settings.localEnabled) add(AudioSourceType.LOCAL)
            if (settings.telegramEnabled) add(AudioSourceType.TELEGRAM)
            if (settings.saavnEnabled) add(AudioSourceType.JIOSAAVN)
            if (settings.losslessMasterEnabled) {
                if (settings.monochromeEnabled) add(AudioSourceType.MONOCHROME)
                if (settings.appleEnabled && settings.appleConfigured) add(AudioSourceType.APPLE)
            }
        }
        val entries = streamSourceEntries(
            settings.unifiedOrder,
            enabled,
            if (settings.addonsMasterEnabled) settings.installedAddons else emptyList(),
        )
        val pinned = UnifiedSongSourceOverride.get(settings.overrideRaw, mediaId)
        StreamSourceOptions(
            entries = entries,
            pinnedId = pinned?.takeIf { id -> entries.any { it.id == id } },
            playingId = LosslessStreamResolver.resultFor(mediaId)?.sourceId,
        )
    }

internal fun streamSourceEntries(
    order: List<String>,
    enabled: Set<AudioSourceType>,
    addons: List<InstalledAddon>,
): List<StreamSourceOption> {
    val installed = addons.associateBy { it.unifiedSourceId }
    return buildList {
        add(StreamSourceOption(null, "Automatic", "Use your preferred source order"))
        for (id in (order + UnifiedSourceId.YOUTUBE).distinct()) {
            if (UnifiedSourceId.isAddon(id)) {
                val addon = installed[id]?.takeIf { it.enabled } ?: continue
                add(StreamSourceOption(id, addon.name, addon.protocol.displayLabel))
                continue
            }
            val type = UnifiedSourceId.builtInTypeOrNull(id) ?: continue
            if (type !in enabled) continue
            val title = UnifiedSourceId.builtInTitle(type)
            val detail = when (type) {
                AudioSourceType.MONOCHROME -> "FLAC · up to 24-bit / 192 kHz"
                AudioSourceType.YOUTUBE -> "Opus / AAC"
                else -> UnifiedSourceId.builtInSubtitle(type)
            }
            add(StreamSourceOption(id, title, detail, StreamProvider.from(title)))
        }
    }
}

// The playback metadata may already describe a local match while a cached online result remains.
internal fun StreamSourceOptions.activeId(name: String?): String? {
    val label = name?.substringBefore('(')?.trim()?.takeIf { it.isNotEmpty() } ?: return playingId
    val provider = StreamProvider.from(label)
    if (provider == StreamProvider.LOCAL && entries.none { it.provider == StreamProvider.LOCAL }) return null
    return entries.firstOrNull {
        it.id != null && (it.title.equals(label, true) || (provider != null && it.provider == provider))
    }?.id ?: playingId
}
