package com.kelvinyuu.uofaretracker.core.notification

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kelvinyuu.uofaretracker.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dispatches local notifications for new flight promos, flash-sale countdown alarms,
 * price-drop alerts, and T-48h/T-24h trip check-in reminders.
 */
@Singleton
class UoNotificationDispatcher @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postNewDealNotification(
        dealId: Long,
        title: String,
        summary: String,
        priceLabel: String? = null,
        url: String? = null,
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val contentTitle = if (!priceLabel.isNullOrBlank()) {
            "$priceLabel · $title"
        } else {
            title
        }
        val contentText = summary.ifBlank { "点击查看香港快运最新优惠详情" }
        val notificationId = NOTIF_ID_DEAL_BASE + (dealId % 50_000).toInt()
        val contentIntent = buildMainActivityPendingIntent(
            requestCode = notificationId,
            route = ROUTE_DEALS,
            extraDealId = dealId,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_PROMO_FEED)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        addOpenUrlActionIfValid(builder, url, notificationId + 50_000, "前往官网")

        return notifySafely(notificationId, builder)
    }

    fun postFlashSaleAlarm(
        dealId: Long,
        title: String,
        minutesBeforeStart: Int,
        summary: String = "",
        url: String? = null,
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val leadLabel = when {
            minutesBeforeStart <= 0 -> "即将开售"
            minutesBeforeStart < 60 -> "还有 $minutesBeforeStart 分钟开售"
            else -> "还有 ${minutesBeforeStart / 60} 小时开售"
        }
        val contentTitle = "抢票提醒（$leadLabel）：$title"
        val contentText = summary.ifBlank { "请提前打开香港快运官网或小程序并准备好乘机人信息" }
        val notificationId = NOTIF_ID_FLASH_BASE + ((dealId % 20_000).toInt() * 2) +
            if (minutesBeforeStart <= 5) 1 else 0
        val contentIntent = buildMainActivityPendingIntent(
            requestCode = notificationId,
            route = ROUTE_DEALS,
            extraDealId = dealId,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_FLASH_SALE_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        addOpenUrlActionIfValid(builder, url, notificationId + 50_000, "直达抢票")

        return notifySafely(notificationId, builder)
    }

    fun postPriceDropAlert(
        routeId: Long,
        routeLabel: String,
        currentPriceText: String,
        reason: String,
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val notificationId = NOTIF_ID_PRICE_BASE + (routeId % 20_000).toInt()
        val contentIntent = buildMainActivityPendingIntent(
            requestCode = notificationId,
            route = ROUTE_TRACKER,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_PRICE_DROP_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$routeLabel 发现低价 $currentPriceText")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        return notifySafely(notificationId, builder)
    }

    fun postCheckInReminder(
        segmentId: Long,
        orderId: Long,
        pnr: String,
        flightNumber: String,
        routeLabel: String,
        hoursBeforeDeparture: Int,
        guidance: String,
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val stageLabel = when {
            hoursBeforeDeparture >= 40 -> "T-48h 网上值机开放"
            else -> "T-24h 出发前检查"
        }
        val contentTitle = "$stageLabel · $flightNumber ($routeLabel)"
        val body = buildString {
            if (pnr.isNotBlank()) {
                append("预订参考号 PNR: $pnr")
                if (guidance.isNotBlank()) append("\n")
            }
            append(guidance.ifBlank { "请核对登机行李尺寸/托运额度，并留意航班最新状态。" })
        }
        val notificationId = NOTIF_ID_CHECKIN_BASE + ((segmentId % 20_000).toInt() * 2) +
            if (hoursBeforeDeparture < 40) 1 else 0
        val contentIntent = buildMainActivityPendingIntent(
            requestCode = notificationId,
            route = ROUTE_TRIPS,
            extraOrderId = orderId,
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_TRIP_CHECKIN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(contentTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        addOpenUrlActionIfValid(
            builder = builder,
            url = MY_BOOKING_URL,
            requestCode = notificationId + 50_000,
            actionTitle = "管理预订/值机",
        )

        return notifySafely(notificationId, builder)
    }

    private fun addOpenUrlActionIfValid(
        builder: NotificationCompat.Builder,
        url: String?,
        requestCode: Int,
        actionTitle: String,
    ) {
        if (url.isNullOrBlank()) return
        val normalized = url.trim()
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) return
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(0, actionTitle, pendingIntent)
    }

    private fun buildMainActivityPendingIntent(
        requestCode: Int,
        route: String? = null,
        extraDealId: Long? = null,
        extraOrderId: Long? = null,
    ): PendingIntent {
        val intent = Intent().apply {
            setClassName(context.packageName, MAIN_ACTIVITY_CLASS_NAME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            route?.let { putExtra(EXTRA_NAV_ROUTE, it) }
            extraDealId?.let { putExtra(EXTRA_DEAL_ID, it) }
            extraOrderId?.let { putExtra(EXTRA_ORDER_ID, it) }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notifySafely(
        notificationId: Int,
        builder: NotificationCompat.Builder,
    ): Boolean {
        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        const val MAIN_ACTIVITY_CLASS_NAME = "com.kelvinyuu.uofaretracker.MainActivity"
        const val MY_BOOKING_URL = "https://mybooking.hkexpress.com/"

        const val EXTRA_NAV_ROUTE = "extra_nav_route"
        const val EXTRA_DEAL_ID = "extra_deal_id"
        const val EXTRA_ORDER_ID = "extra_order_id"

        const val ROUTE_DEALS = "deals"
        const val ROUTE_TRIPS = "trips"
        const val ROUTE_TRACKER = "tracker"

        private const val NOTIF_ID_DEAL_BASE = 10_000
        private const val NOTIF_ID_FLASH_BASE = 100_000
        private const val NOTIF_ID_PRICE_BASE = 200_000
        private const val NOTIF_ID_CHECKIN_BASE = 300_000
    }
}
