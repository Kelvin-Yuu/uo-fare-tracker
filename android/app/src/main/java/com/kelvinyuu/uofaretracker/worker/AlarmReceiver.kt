package com.kelvinyuu.uofaretracker.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.notification.NotificationChannelManager
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Receives scheduled flash-sale and check-in alarms from [android.app.AlarmManager]
 * and dispatches rich local notifications.
 */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var notificationChannelManager: NotificationChannelManager

    @Inject
    lateinit var notificationDispatcher: UoNotificationDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        notificationChannelManager.createAllChannels()

        val alarmType = intent.getStringExtra(ExactAlarmScheduler.EXTRA_ALARM_TYPE) ?: return
        val targetId = intent.getLongExtra(ExactAlarmScheduler.EXTRA_TARGET_ID, -1L)
        if (targetId < 0L) return

        val title = intent.getStringExtra(ExactAlarmScheduler.EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(ExactAlarmScheduler.EXTRA_BODY).orEmpty()
        val url = intent.getStringExtra(ExactAlarmScheduler.EXTRA_URL)?.ifBlank { null }
        val leadMinutes = intent.getIntExtra(ExactAlarmScheduler.EXTRA_LEAD_MINUTES, 0)

        when (alarmType) {
            ExactAlarmScheduler.ALARM_TYPE_FLASH_SALE -> {
                notificationDispatcher.postFlashSaleAlarm(
                    dealId = targetId,
                    title = title.ifBlank { "香港快运限时闪促" },
                    minutesBeforeStart = leadMinutes,
                    summary = body,
                    url = url,
                )
            }
            ExactAlarmScheduler.ALARM_TYPE_TRIP_CHECKIN -> {
                val orderId = intent.getLongExtra(ExactAlarmScheduler.EXTRA_SECONDARY_ID, -1L)
                val pnr = intent.getStringExtra(ExactAlarmScheduler.EXTRA_PNR).orEmpty()
                val flightNumber = intent.getStringExtra(ExactAlarmScheduler.EXTRA_FLIGHT_NUMBER).orEmpty()
                val routeLabel = intent.getStringExtra(ExactAlarmScheduler.EXTRA_ROUTE_LABEL).orEmpty()
                val hoursBefore = (leadMinutes / 60).coerceAtLeast(1)

                notificationDispatcher.postCheckInReminder(
                    segmentId = targetId,
                    orderId = orderId,
                    pnr = pnr,
                    flightNumber = flightNumber.ifBlank { "UO" },
                    routeLabel = routeLabel.ifBlank { title },
                    hoursBeforeDeparture = hoursBefore,
                    guidance = body,
                )
            }
        }
    }
}
