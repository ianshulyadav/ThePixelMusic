package com.unshoo.pixelmusic.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class UserPreferencesRepositoryTest {

    // Android DataStore 1.0 uses File.renameTo, which cannot replace an existing
    // destination on Windows. Use the real store for the disk round trip below.
    private fun TestScope.testPreferences(directory: java.nio.file.Path): DataStore<Preferences> {
        if (java.io.File.separatorChar != '\\') {
            return PreferenceDataStoreFactory.create(scope = backgroundScope) {
                directory.resolve("settings.preferences_pb").toFile()
            }
        }
        return object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                return transform(data.value).also { data.value = it }
            }
        }
    }

    @Test
    fun `clearPreferencesExceptKeys preserves initial setup completion`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            repository.setInitialSetupDone(true)
            repository.setNavBarStyle("compact")

            repository.clearPreferencesExceptKeys(emptySet())

            assertTrue(repository.initialSetupDoneFlow.first())
            assertEquals(NavBarStyle.DEFAULT, repository.navBarStyleFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `importPreferencesFromBackup clearExisting preserves initial setup completion`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            repository.setInitialSetupDone(true)
            repository.setNavBarStyle("compact")

            repository.importPreferencesFromBackup(
                entries = listOf(
                    PreferenceBackupEntry(
                        key = "nav_bar_style",
                        type = "string",
                        stringValue = "restored"
                    )
                ),
                clearExisting = true
            )

            assertTrue(repository.initialSetupDoneFlow.first())
            assertEquals("restored", repository.navBarStyleFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `navBarCornerRadiusFlow clamps values outside the supported UI range`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            repository.setNavBarCornerRadius(-1)
            assertEquals(MIN_NAV_BAR_CORNER_RADIUS, repository.navBarCornerRadiusFlow.first())

            repository.setNavBarCornerRadius(999)
            assertEquals(MAX_NAV_BAR_CORNER_RADIUS, repository.navBarCornerRadiusFlow.first())

            repository.importPreferencesFromBackup(
                entries = listOf(
                    PreferenceBackupEntry(
                        key = "nav_bar_corner_radius",
                        type = "int",
                        intValue = -1
                    )
                ),
                clearExisting = false
            )
            assertEquals(MIN_NAV_BAR_CORNER_RADIUS, repository.navBarCornerRadiusFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `setPerformanceModeEnabled preserves unrelated preferences and dynamically overrides loading tweaks`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            repository.setAudioOffloadEnabled(false)
            repository.setAlbumArtQuality(AlbumArtQuality.HIGH)
            repository.setAlbumArtCacheLimitMb(300)
            repository.setShowPlayerFileInfo(true)

            val baselineTweaks = repository.fullPlayerLoadingTweaksFlow.first()
            assertEquals(98, baselineTweaks.contentAppearThresholdPercent)
            assertEquals(0, baselineTweaks.contentCloseThresholdPercent)

            repository.setPerformanceModeEnabled(true)

            assertTrue(repository.performanceModeEnabledFlow.first())
            // User's unrelated saved preferences stay untouched
            assertFalse(repository.audioOffloadEnabledFlow.first())
            assertEquals(AlbumArtQuality.HIGH, repository.albumArtQualityFlow.first())
            assertEquals(300, repository.albumArtCacheLimitMbFlow.first())
            assertTrue(repository.showPlayerFileInfoFlow.first())

            // Deferred loading tweaks dynamically engage while Performance Mode is on
            val perfTweaks = repository.fullPlayerLoadingTweaksFlow.first()
            assertTrue(perfTweaks.delayAll)
            assertTrue(perfTweaks.transparentPlaceholders)
            assertEquals(100, perfTweaks.contentAppearThresholdPercent)
            assertEquals(10, perfTweaks.contentCloseThresholdPercent)

            // Disabling restores the user's saved baseline tweaks cleanly
            repository.setPerformanceModeEnabled(false)
            assertFalse(repository.performanceModeEnabledFlow.first())
            assertEquals(baselineTweaks, repository.fullPlayerLoadingTweaksFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `Telegram artwork defaults to online and remembers the selected source`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val file = tempDir.resolve("settings.preferences_pb").toFile()
            val job = SupervisorJob(backgroundScope.coroutineContext[Job])
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(backgroundScope.coroutineContext + job)) { file }
            val repository = UserPreferencesRepository(dataStore = store, json = Json)
            assertTrue(repository.telegramUseOnlineAlbumArtFlow.first())
            repository.setTelegramUseOnlineAlbumArt(false)
            job.cancelAndJoin()

            val reopened = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
            val restored = UserPreferencesRepository(dataStore = reopened, json = Json)
            assertFalse(restored.telegramUseOnlineAlbumArtFlow.first())
            assertTrue(restored.exportPreferencesForBackup().any {
                it.key == "telegram_use_online_album_art" && it.booleanValue == false
            })
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `showScrollbarFlow defaults to true and persists toggled state`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            assertTrue(repository.showScrollbarFlow.first())

            repository.setShowScrollbar(false)
            assertFalse(repository.showScrollbarFlow.first())

            repository.setShowScrollbar(true)
            assertTrue(repository.showScrollbarFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `seekerAnimation preferences default disabled at default duration and clamp bounds`() = runTest {
        val tempDir = Files.createTempDirectory("user-preferences-repository-test")
        try {
            val repository = UserPreferencesRepository(
                dataStore = testPreferences(tempDir),
                json = Json
            )

            assertFalse(repository.seekerAnimationEnabledFlow.first())
            assertEquals(DEFAULT_SEEKER_ANIMATION_DURATION_MS, repository.seekerAnimationDurationMsFlow.first())

            repository.setSeekerAnimationEnabled(true)
            assertTrue(repository.seekerAnimationEnabledFlow.first())

            repository.setSeekerAnimationEnabled(false)
            assertFalse(repository.seekerAnimationEnabledFlow.first())

            repository.setSeekerAnimationDurationMs(50)
            assertEquals(MIN_SEEKER_ANIMATION_DURATION_MS, repository.seekerAnimationDurationMsFlow.first())

            repository.setSeekerAnimationDurationMs(5000)
            assertEquals(MAX_SEEKER_ANIMATION_DURATION_MS, repository.seekerAnimationDurationMsFlow.first())

            repository.setSeekerAnimationDurationMs(750)
            assertEquals(750, repository.seekerAnimationDurationMsFlow.first())
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
