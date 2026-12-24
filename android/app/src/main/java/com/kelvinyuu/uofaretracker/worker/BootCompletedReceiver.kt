package com.kelvinyuu.uofaretracker.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import com.kelvinyuu.uofaretracker.core.notification.NotificationChannelManager
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import com.kelvinyuu.uofaretracker.data.repository.TripRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-schedules all active flash-sale countdown alarms, booked trip check-in reminders,
 * and periodic WorkManager polling after device reboot or app update.
 */
@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject
    lateinit var notificationChannelManager: NotificationChannelManager

    @Inject
    lateinit var promoRepository: PromoRepository

    @Inject
    lateinit var tripRepository: TripRepository

    @Inject
    lateinit var userPreferencesStore: UserPreferencesStore

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                notificationChannelManager.createAllChannels()
                promoRepository.rescheduleAllActiveFlashSaleAlarms()
                tripRepository.rescheduleAllUpcomingTripReminders()

                val prefs = userPreferencesStore.getSnapshot()
                PromoSyncWorker.schedulePeriodicSync(
                    workManager = WorkManager.getInstance(context.applicationContext),
                    intervalMinutes = prefs.pollIntervalMinutes.toLong(),
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
