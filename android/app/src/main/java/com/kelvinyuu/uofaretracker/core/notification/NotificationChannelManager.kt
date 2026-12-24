package com.kelvinyuu.uofaretracker.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registers all notification channels required by UO Fare Tracker on Android O+.
 */
@Singleton
class NotificationChannelManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun createAllChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_FLASH_SALE_ALARM,
                "抢票开售闹钟",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "香港快运闪促/特价机票开售前提醒（默认 T-15 分钟与 T-2 分钟）"
                enableVibration(true)
                enableLights(true)
            },
            NotificationChannel(
                CHANNEL_PRICE_DROP_ALERT,
                "目标价降价提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "关注航线触发目标价、显著降幅或历史新低时推送提醒"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_TRIP_CHECKIN,
                "行程值机与行李提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "出发前 T-48 小时网上值机开放、T-24 小时行李额度及 HKG T2 值机提醒"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_PROMO_FEED,
                "特价与新航线动态",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "官方闪促、新航线开航及重要出行公告更新"
            },
        )

        manager.createNotificationChannels(channels)
    }

    companion object {
        const val CHANNEL_FLASH_SALE_ALARM = "uo_flash_sale_alarm"
        const val CHANNEL_PRICE_DROP_ALERT = "uo_price_drop_alert"
        const val CHANNEL_TRIP_CHECKIN = "uo_trip_checkin"
        const val CHANNEL_PROMO_FEED = "uo_promo_feed"
    }
}
