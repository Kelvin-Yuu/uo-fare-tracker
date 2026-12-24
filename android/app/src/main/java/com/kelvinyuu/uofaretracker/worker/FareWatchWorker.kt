package com.kelvinyuu.uofaretracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kelvinyuu.uofaretracker.data.repository.FareWatchRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class FareWatchWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val fareWatchRepository: FareWatchRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val summary = runCatching {
            fareWatchRepository.checkAllEnabledRoutes(notifyOnDrop = true)
        }.getOrElse {
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }

        val allFailed = summary.totalChecked > 0 &&
            summary.succeeded == 0 &&
            summary.failed > 0 &&
            summary.quotaLimitedCount == 0

        return if (allFailed && runAttemptCount < MAX_RETRY_ATTEMPTS) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "uo_fare_watch_periodic"
        const val UNIQUE_ONE_TIME_WORK_NAME = "uo_fare_watch_one_time"
        private const val DEFAULT_INTERVAL_HOURS = 6L
        private const val MAX_RETRY_ATTEMPTS = 3

        fun schedulePeriodicWatch(
            workManager: WorkManager,
            intervalHours: Long = DEFAULT_INTERVAL_HOURS,
            replaceExisting: Boolean = false,
        ) {
            val safeHours = intervalHours.coerceAtLeast(1L)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<FareWatchWorker>(
                safeHours,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            val policy = if (replaceExisting) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

            workManager.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                policy,
                request,
            )
        }

        fun enqueueOneTimeWatch(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<FareWatchWorker>()
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniqueWork(
                UNIQUE_ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
