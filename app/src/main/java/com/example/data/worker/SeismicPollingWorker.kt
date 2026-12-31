package com.example.data.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.model.DataSourceState
import com.example.data.repository.SeismicRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Real Android background scheduler worker (WorkManager).
 * Periodically polls official BMKG & USGS endpoints, deduplicates events,
 * persists records to Firestore, and dispatches Android system notifications
 * even when the app UI is not currently open.
 */
class SeismicPollingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return Result.success()

        return try {
            val repo = SeismicRepository(applicationContext)
            val settingsResult = repo.ensureDefaultSettings(currentUser.uid)
            val settings = settingsResult.getOrNull() ?: return Result.retry()

            val outcome = repo.syncAndProcessEarthquakes(
                context = applicationContext,
                uid = currentUser.uid,
                settings = settings,
                allowRealNotifications = true
            )
            Log.d(
                TAG,
                "Background poll complete: state=${outcome.overallState}, " +
                    "synced=${outcome.syncedEventsCount}, new=${outcome.newEventsCount}, " +
                    "notified=${outcome.notificationsSentCount}"
            )
            if (outcome.overallState == DataSourceState.OFFLINE) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background seismic poll failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "SeismicPollingWorker"
        private const val UNIQUE_WORK_NAME = "quake_alert_periodic_polling"

        fun schedulePeriodicPolling(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            // Android WorkManager enforces a 15-minute minimum for periodic background tasks
            val request = PeriodicWorkRequestBuilder<SeismicPollingWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            try {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (e: IllegalStateException) {
                Log.w(TAG, "WorkManager not initialized in current environment; skipping periodic schedule", e)
            }
        }
    }
}
