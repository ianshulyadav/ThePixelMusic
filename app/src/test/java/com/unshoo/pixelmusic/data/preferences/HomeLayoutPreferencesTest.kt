package com.unshoo.pixelmusic.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class HomeLayoutPreferencesTest {
    @Test
    fun unrecognizedMixStylesUseClassic() {
        assertEquals(YourMixStyle.CLASSIC, YourMixStyle.fromKey(null))
        assertEquals(YourMixStyle.CLASSIC, YourMixStyle.fromKey("future_layout"))
    }

    @Test
    fun mixLayoutPersistsIndependentlyOfSectionOrderAndResets(@TempDir folder: File) = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(folder, "home.preferences_pb")
        }
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        mockkStatic(Context::dataStore)
        try {
            every { context.dataStore } returns store
            val prefs = HomeLayoutPreferences
            assertEquals(YourMixStyle.CLASSIC, prefs.configFlow(context).first().yourMixStyle)
            val sections = listOf(HomeSectionId.YOUR_MIX, HomeSectionId.QUICK_PICKS)
            prefs.setSections(context, sections)
            for (style in listOf(YourMixStyle.MODERN, YourMixStyle.CAROUSEL)) {
                prefs.setYourMixStyle(context, style)
                val config = prefs.configFlow(context).first()
                assertEquals(style, config.yourMixStyle)
                assertEquals(sections, config.sections)
            }
            prefs.reset(context)
            assertEquals(HomeLayoutConfig(), prefs.configFlow(context).first())
        } finally {
            unmockkStatic(Context::dataStore)
        }
    }
}
