package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.data.addons.AddonProtocol
import com.unshoo.pixelmusic.data.addons.InstalledAddon
import com.unshoo.pixelmusic.data.addons.UnifiedSourceId
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamSourceOptionsTest {
    private val addon = InstalledAddon("example", AddonProtocol.HTTP_ADDON, "Example")
    private val enabled = setOf(AudioSourceType.YOUTUBE, AudioSourceType.MONOCHROME)
    private val order = listOf(
        UnifiedSourceId.APPLE, addon.unifiedSourceId, UnifiedSourceId.MONOCHROME,
        UnifiedSourceId.JIOSAAVN, UnifiedSourceId.YOUTUBE, UnifiedSourceId.YOUTUBE,
    )

    @Test
    fun automaticComesFirstAndEnabledSourcesRetainPriority() {
        val options = streamSourceEntries(order, enabled, listOf(addon))
        assertEquals(listOf("Automatic", "Example", "Monochrome", "YouTube"), options.map { it.title })
        assertNull(options.first().id)
        assertEquals(addon.unifiedSourceId, options[1].id)
    }

    @Test
    fun skipsDisabledOrRemovedAddonsAndKeepsYouTubeFallback() {
        for (addons in listOf(emptyList(), listOf(addon.copy(enabled = false)))) {
            val options = streamSourceEntries(order.take(2), enabled, addons)
            assertEquals(listOf(null, UnifiedSourceId.YOUTUBE), options.map { it.id })
        }
    }

    @Test
    fun automaticCanBeSelectedWhileOneSourceIsPlaying() {
        val menu = StreamSourceOptions(streamSourceEntries(order, enabled, listOf(addon)), null, UnifiedSourceId.YOUTUBE)
        assertNull(menu.pinnedId)
        assertEquals(UnifiedSourceId.MONOCHROME, menu.activeId("Monochrome (FLAC)"))
        assertEquals(addon.unifiedSourceId, menu.activeId("Example (FLAC)"))
        assertEquals(UnifiedSourceId.YOUTUBE, menu.activeId(null))
        assertNull(menu.activeId("Local"))
    }

    @Test
    fun pinIsIndependentOfPlaybackAndLabels() {
        val options = streamSourceEntries(order, enabled + AudioSourceType.APPLE + AudioSourceType.JIOSAAVN, emptyList())
        val menu = StreamSourceOptions(options, UnifiedSourceId.APPLE, null)
        assertEquals(UnifiedSourceId.JIOSAAVN, menu.activeId("JioSaavn"))
        assertEquals(UnifiedSourceId.APPLE, menu.pinnedId)
        assertEquals(UnifiedSourceId.YOUTUBE, menu.activeId("YouTube Music"))
    }

    @Test
    fun includesEnabledLocalAndTelegramInConfiguredFallbackOrder() {
        val customOrder = listOf(
            UnifiedSourceId.TELEGRAM,
            UnifiedSourceId.LOCAL,
            UnifiedSourceId.MONOCHROME,
            UnifiedSourceId.YOUTUBE,
        )
        val options = streamSourceEntries(
            customOrder,
            setOf(AudioSourceType.LOCAL, AudioSourceType.TELEGRAM, AudioSourceType.MONOCHROME, AudioSourceType.YOUTUBE),
            emptyList(),
        )
        assertEquals(
            listOf(null, UnifiedSourceId.TELEGRAM, UnifiedSourceId.LOCAL, UnifiedSourceId.MONOCHROME, UnifiedSourceId.YOUTUBE),
            options.map { it.id },
        )
        assertEquals(StreamProvider.TELEGRAM, options[1].provider)
        assertEquals(StreamProvider.LOCAL, options[2].provider)
        val menu = StreamSourceOptions(options, null, UnifiedSourceId.YOUTUBE)
        assertEquals(UnifiedSourceId.TELEGRAM, menu.activeId("Telegram"))
        assertEquals(UnifiedSourceId.LOCAL, menu.activeId("Local"))
    }
}
