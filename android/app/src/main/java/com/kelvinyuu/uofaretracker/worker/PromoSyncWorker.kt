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
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Background [CoroutineWorker] polling enabled HK Express promo/announcement sources
 * and refreshing daily HKD exchange rates.
 */
@HiltWorker
class PromoSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val promoRepository: PromoRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Refresh cached FX rates opportunistically (offline fallback is safe)
        runCatching { exchangeRateRepository.refreshIfStale() }

        val summary = runCatching {
            promoRepository.syncAllEnabledSources(notifyNewDeals = true)
        }.getOrElse {
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }

        val allFailed = summary.sourcesChecked > 0 &&
            summary.sourcesSucceeded == 0 &&
            summary.sourcesFailed > 0

        return if (allFailed && runAttemptCount < MAX_RETRY_ATTEMPTS) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "uo_promo_periodic_sync"
        const val UNIQUE_ONE_TIME_WORK_NAME = "uo_promo_one_time_sync"
        private const val DEFAULT_INTERVAL_MINUTES = 60L
        private const val MIN_INTERVAL_MINUTES = 15L
        private const val MAX_RETRY_ATTEMPTS = 3

        fun schedulePeriodicSync(
            workManager: WorkManager,
            intervalMinutes: Long = DEFAULT_INTERVAL_MINUTES,
            replaceExisting: Boolean = false,
        ) {
            val safeMinutes = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<PromoSyncWorker>(
                safeMinutes,
                TimeUnit.MINUTES,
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

        fun enqueueOneTimeSync(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<PromoSyncWorker>()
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
