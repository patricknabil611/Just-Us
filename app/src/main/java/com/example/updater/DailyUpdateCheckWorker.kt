package com.example.updater

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.data.preferences.UserPreferencesRepository
import com.example.notifications.JustUsNotificationHelper
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Optional daily background worker that queries GitHub Releases over a connected network
 * and posts a local notification when a newer Just Us version is available.
 */
class DailyUpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val prefs = runCatching { prefsRepo.userPreferences.first() }.getOrNull()
        if (prefs != null && !prefs.dailyBackgroundUpdateCheck) {
            UpdateWorkScheduler.cancelDailyCheck(applicationContext)
            return Result.success()
        }

        val checkResult = GitHubReleasesClient.checkLatestRelease(
            installedVersionName = BuildConfig.VERSION_NAME,
        )

        val now = System.currentTimeMillis()
        when (checkResult) {
            is UpdateCheckResult.UpdateAvailable -> {
                prefsRepo.setLastUpdateCheckAtMillis(now)
                val tag = checkResult.release.displayVersion
                val alreadyNotified = prefs?.lastNotifiedUpdateTag.equals(tag, ignoreCase = true)
                if (!alreadyNotified) {
                    JustUsNotificationHelper.postAppUpdateNotification(
                        context = applicationContext,
                        versionLabel = tag,
                        releaseSummary = checkResult.release.body
                            .lineSequence()
                            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("#").trim() }
                            .firstOrNull { it.isNotBlank() },
                    )
                    prefsRepo.setLastNotifiedUpdateTag(tag)
                }
                return Result.success()
            }
            is UpdateCheckResult.UpToDate -> {
                prefsRepo.setLastUpdateCheckAtMillis(now)
                return Result.success()
            }
            is UpdateCheckResult.Failure -> {
                return when (checkResult.reason) {
                    UpdateFailureReason.NoInternet -> Result.retry()
                    else -> Result.success()
                }
            }
        }
    }
}

/**
 * Schedules or cancels the optional daily WorkManager background update check.
 */
object UpdateWorkScheduler {

    fun syncSchedule(context: Context, enabled: Boolean) {
        if (enabled) {
            scheduleDailyCheck(context)
        } else {
            cancelDailyCheck(context)
        }
    }

    fun scheduleDailyCheck(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<DailyUpdateCheckWorker>(
            UpdaterConfig.DAILY_WORK_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UpdaterConfig.DAILY_UPDATE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancelDailyCheck(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(UpdaterConfig.DAILY_UPDATE_WORK_NAME)
    }
}
