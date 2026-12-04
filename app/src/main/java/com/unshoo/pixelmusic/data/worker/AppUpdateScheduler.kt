package com.unshoo.pixelmusic.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.unshoo.pixelmusic.BuildConfig
import com.unshoo.pixelmusic.data.model.update.AppReleaseAsset
import com.unshoo.pixelmusic.data.model.update.AppReleaseInfo
import com.unshoo.pixelmusic.data.model.update.UpdateCheckResult
import com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.repository.AppUpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val appUpdateRepository: AppUpdateRepository,
    private val notificationManager: AppUpdateNotificationManager
) {
    companion object {
        /** How often GitHub is asked for a new release (background worker and app start). */
        private const val CHECK_INTERVAL_HOURS = 6L
        private const val STARTUP_CHECK_MIN_INTERVAL_MS = CHECK_INTERVAL_HOURS * 60L * 60L * 1000L
    }

    /** Set once the startup popup was offered, so recreating the activity doesn't show it again. */
    @Volatile
    private var startupPopupOffered = false

    /**
     * Enqueues a periodic WorkManager task that checks for updates every [CHECK_INTERVAL_HOURS] hours.
     */
    fun schedulePeriodicCheck() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<AppUpdateWorker>(
            CHECK_INTERVAL_HOURS, TimeUnit.HOURS,
            1, TimeUnit.HOURS // Flex interval
        )
            .setConstraints(constraints)
            .addTag(AppUpdateWorker.WORK_TAG)
            .build()

        workManager.enqueueUniquePeriodicWork(
            AppUpdateWorker.PERIODIC_WORK_NAME,
            // UPDATE so installs that already scheduled the old 24h job move to the new interval.
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )
        Timber.d("AppUpdateScheduler: Periodic update check scheduled every ${CHECK_INTERVAL_HOURS}h.")
    }

    /**
     * Cancels the periodic background check.
     */
    fun cancelPeriodicCheck() {
        workManager.cancelUniqueWork(AppUpdateWorker.PERIODIC_WORK_NAME)
        Timber.d("AppUpdateScheduler: Periodic update check cancelled.")
    }

    /**
     * On app start, offers the update popup via [onUpdateAvailable] when a newer, not ignored
     * release exists. GitHub is only queried if the last check is older than
     * [CHECK_INTERVAL_HOURS] hours; otherwise the cached release decides. Runs on [scope].
     */
    fun checkOnStartupIfNeeded(
        scope: CoroutineScope,
        onUpdateAvailable: (AppReleaseInfo, AppReleaseAsset?) -> Unit,
    ) {
        if (startupPopupOffered) return
        scope.launch {
            try {
                val autoCheckEnabled = userPreferencesRepository.autoUpdateCheckEnabledFlow.first()
                if (!autoCheckEnabled) return@launch

                val lastCheck = userPreferencesRepository.lastUpdateCheckTimeFlow.first()
                val now = System.currentTimeMillis()
                val result = if (now - lastCheck < STARTUP_CHECK_MIN_INTERVAL_MS) {
                    Timber.d("AppUpdateScheduler: Checked recently, using cached release.")
                    appUpdateRepository.getCachedReleaseInfo()
                        ?.let { appUpdateRepository.processRelease(it, BuildConfig.VERSION_NAME) }
                } else {
                    Timber.d("AppUpdateScheduler: Performing startup update check...")
                    appUpdateRepository.checkForUpdate(force = false)
                }

                if (result is UpdateCheckResult.Available) {
                    val ignored = userPreferencesRepository.ignoredUpdateVersionFlow.first()
                    if (!ignored.equals(result.release.tagName, ignoreCase = true)) {
                        Timber.i("AppUpdateScheduler: Showing update popup for ${result.release.tagName}.")
                        startupPopupOffered = true
                        onUpdateAvailable(result.release, result.targetAsset)
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "AppUpdateScheduler: Startup update check failed (non-fatal)")
            }
        }
    }
}
