package com.kelvinyuu.uofaretracker.core.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules and cancels exact (or graceful inexact fallback) alarms via [AlarmManager]
 * for flash-sale countdown alerts (T-15m, T-2m) and booked flight check-in reminders (T-48h, T-24h).
 */
@Singleton
class ExactAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /**
     * Schedules two flash-sale alarms (default T-15m and T-2m before [saleStartEpochMillis]).
     * Returns the list of epoch millis actually scheduled in the future.
     */
    fun scheduleFlashSaleAlarms(
        dealId: Long,
        title: String,
        summary: String,
        url: String?,
        saleStartEpochMillis: Long,
        firstLeadMinutes: Int = DEFAULT_FLASH_LEAD_FIRST_MINUTES,
        secondLeadMinutes: Int = DEFAULT_FLASH_LEAD_SECOND_MINUTES,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): List<Long> {
        val scheduled = mutableListOf<Long>()
        val leads = listOf(
            0 to firstLeadMinutes.coerceAtLeast(1),
            1 to secondLeadMinutes.coerceAtLeast(1),
        ).distinctBy { it.second }

        for ((slot, leadMinutes) in leads) {
            val triggerAt = saleStartEpochMillis - TimeUnit.MINUTES.toMillis(leadMinutes.toLong())
            if (triggerAt <= nowEpochMillis) continue
            val intent = buildAlarmIntent(
                alarmType = ALARM_TYPE_FLASH_SALE,
                targetId = dealId,
                secondaryId = -1L,
                title = title,
                body = summary,
                url = url,
                leadMinutes = leadMinutes,
            )
            val pendingIntent = buildBroadcastPendingIntent(
                requestCode = flashSaleRequestCode(dealId, slot),
                intent = intent,
            )
            if (scheduleAt(triggerAt, pendingIntent)) {
                scheduled.add(triggerAt)
            }
        }
        return scheduled
    }

    fun cancelFlashSaleAlarms(dealId: Long) {
        val manager = alarmManager ?: return
        for (slot in 0..1) {
            val intent = buildBaseReceiverIntent()
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                flashSaleRequestCode(dealId, slot),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pendingIntent != null) {
                manager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    /**
     * Schedules T-48h online check-in alarm (only when [supportsOnlineCheckIn] is true)
     * and T-24h pre-departure baggage/terminal check alarm.
     * Returns the list of epoch millis actually scheduled in the future.
     */
    fun scheduleTripCheckInReminders(
        segmentId: Long,
        orderId: Long,
        pnr: String,
        flightNumber: String,
        originIata: String,
        destinationIata: String,
        departureEpochMillis: Long,
        supportsOnlineCheckIn: Boolean,
        terminalHint: String? = null,
        baggageWarning: String? = null,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ): List<Long> {
        val scheduled = mutableListOf<Long>()
        val routeLabel = "${originIata.uppercase()} → ${destinationIata.uppercase()}"

        if (supportsOnlineCheckIn) {
            val t48Trigger = departureEpochMillis - TimeUnit.HOURS.toMillis(48)
            if (t48Trigger > nowEpochMillis) {
                val guidance = buildString {
                    append("网上值机已开放，请尽快前往 mybooking.hkexpress.com 完成值机并保存登机牌。")
                    if (!terminalHint.isNullOrBlank()) {
                        append("\n值机提示：").append(terminalHint)
                    }
                }
                val intent = buildAlarmIntent(
                    alarmType = ALARM_TYPE_TRIP_CHECKIN,
                    targetId = segmentId,
                    secondaryId = orderId,
                    title = "$flightNumber $routeLabel",
                    body = guidance,
                    url = UoNotificationDispatcher.MY_BOOKING_URL,
                    leadMinutes = 48 * 60,
                    pnr = pnr,
                    flightNumber = flightNumber,
                    routeLabel = routeLabel,
                )
                val pendingIntent = buildBroadcastPendingIntent(
                    requestCode = tripReminderRequestCode(segmentId, slot = 0),
                    intent = intent,
                )
                if (scheduleAt(t48Trigger, pendingIntent)) {
                    scheduled.add(t48Trigger)
                }
            }
        } else {
            // Ensure any stale T-48h alarm is removed if origin does not support online check-in.
            cancelTripReminderSlot(segmentId, slot = 0)
        }

        val t24Trigger = departureEpochMillis - TimeUnit.HOURS.toMillis(24)
        if (t24Trigger > nowEpochMillis) {
            val guidance = buildString {
                if (!supportsOnlineCheckIn) {
                    append("${originIata.uppercase()} 机场暂不支持网上值机，请提前至少 2.5 小时到机场柜台办理值机。")
                } else {
                    append("航班将于 24 小时后起飞，请复查随身/托运行李重量与尺寸（起飞前 60 分钟截办值机）。")
                }
                if (!terminalHint.isNullOrBlank()) {
                    append("\n值机位置：").append(terminalHint)
                }
                if (!baggageWarning.isNullOrBlank()) {
                    append("\n行李提示：").append(baggageWarning)
                }
            }
            val intent = buildAlarmIntent(
                alarmType = ALARM_TYPE_TRIP_CHECKIN,
                targetId = segmentId,
                secondaryId = orderId,
                title = "$flightNumber $routeLabel",
                body = guidance,
                url = UoNotificationDispatcher.MY_BOOKING_URL,
                leadMinutes = 24 * 60,
                pnr = pnr,
                flightNumber = flightNumber,
                routeLabel = routeLabel,
            )
            val pendingIntent = buildBroadcastPendingIntent(
                requestCode = tripReminderRequestCode(segmentId, slot = 1),
                intent = intent,
            )
            if (scheduleAt(t24Trigger, pendingIntent)) {
                scheduled.add(t24Trigger)
            }
        }

        return scheduled
    }

    fun cancelTripCheckInReminders(segmentId: Long) {
        cancelTripReminderSlot(segmentId, slot = 0)
        cancelTripReminderSlot(segmentId, slot = 1)
    }

    private fun cancelTripReminderSlot(segmentId: Long, slot: Int) {
        val manager = alarmManager ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            tripReminderRequestCode(segmentId, slot),
            buildBaseReceiverIntent(),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            manager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleAt(triggerAtMillis: Long, pendingIntent: PendingIntent): Boolean {
        val manager = alarmManager ?: return false
        return try {
            if (canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            true
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            true
        }
    }

    private fun buildBaseReceiverIntent(): Intent =
        Intent().apply {
            setClassName(context.packageName, ALARM_RECEIVER_CLASS_NAME)
        }

    private fun buildAlarmIntent(
        alarmType: String,
        targetId: Long,
        secondaryId: Long,
        title: String,
        body: String,
        url: String?,
        leadMinutes: Int,
        pnr: String = "",
        flightNumber: String = "",
        routeLabel: String = "",
    ): Intent = buildBaseReceiverIntent().apply {
        putExtra(EXTRA_ALARM_TYPE, alarmType)
        putExtra(EXTRA_TARGET_ID, targetId)
        putExtra(EXTRA_SECONDARY_ID, secondaryId)
        putExtra(EXTRA_TITLE, title)
        putExtra(EXTRA_BODY, body)
        putExtra(EXTRA_URL, url.orEmpty())
        putExtra(EXTRA_LEAD_MINUTES, leadMinutes)
        putExtra(EXTRA_PNR, pnr)
        putExtra(EXTRA_FLIGHT_NUMBER, flightNumber)
        putExtra(EXTRA_ROUTE_LABEL, routeLabel)
    }

    private fun buildBroadcastPendingIntent(requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun flashSaleRequestCode(dealId: Long, slot: Int): Int =
        REQUEST_CODE_FLASH_BASE + ((Math.floorMod(dealId, 40_000L)).toInt() * 2) + slot

    private fun tripReminderRequestCode(segmentId: Long, slot: Int): Int =
        REQUEST_CODE_TRIP_BASE + ((Math.floorMod(segmentId, 40_000L)).toInt() * 2) + slot

    companion object {
        const val ALARM_RECEIVER_CLASS_NAME = "com.kelvinyuu.uofaretracker.worker.AlarmReceiver"

        const val ALARM_TYPE_FLASH_SALE = "FLASH_SALE"
        const val ALARM_TYPE_TRIP_CHECKIN = "TRIP_CHECKIN"

        const val EXTRA_ALARM_TYPE = "uo_alarm_type"
        const val EXTRA_TARGET_ID = "uo_target_id"
        const val EXTRA_SECONDARY_ID = "uo_secondary_id"
        const val EXTRA_TITLE = "uo_title"
        const val EXTRA_BODY = "uo_body"
        const val EXTRA_URL = "uo_url"
        const val EXTRA_LEAD_MINUTES = "uo_lead_minutes"
        const val EXTRA_PNR = "uo_pnr"
        const val EXTRA_FLIGHT_NUMBER = "uo_flight_number"
        const val EXTRA_ROUTE_LABEL = "uo_route_label"

        const val DEFAULT_FLASH_LEAD_FIRST_MINUTES = 15
        const val DEFAULT_FLASH_LEAD_SECOND_MINUTES = 2

        private const val REQUEST_CODE_FLASH_BASE = 100_000
        private const val REQUEST_CODE_TRIP_BASE = 200_000
    }
}
