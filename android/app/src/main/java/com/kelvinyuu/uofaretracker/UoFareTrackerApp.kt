package com.kelvinyuu.uofaretracker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.kelvinyuu.uofaretracker.core.notification.NotificationChannelManager
import com.kelvinyuu.uofaretracker.worker.FareWatchWorker
import com.kelvinyuu.uofaretracker.worker.PromoSyncWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class UoFareTrackerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationChannelManager: NotificationChannelManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        notificationChannelManager.createAllChannels()
        val workManager = WorkManager.getInstance(this)
        PromoSyncWorker.schedulePeriodicSync(workManager)
        FareWatchWorker.schedulePeriodicWatch(workManager)
    }
}
