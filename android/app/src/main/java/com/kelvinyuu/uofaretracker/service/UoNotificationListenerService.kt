package com.kelvinyuu.uofaretracker.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.core.parser.NotificationPromoFilter
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Listens to incoming notifications from HK Express, WeChat, and Xiaohongshu
 * when explicitly enabled by the user, extracts relevant promo/alert drafts via
 * [NotificationPromoFilter], persists them to [PromoRepository], and dispatches
 * a secondary alert when matched against watched airports.
 */
@AndroidEntryPoint
class UoNotificationListenerService : NotificationListenerService() {

    @Inject
    lateinit var userPreferencesStore: UserPreferencesStore

    @Inject
    lateinit var promoRepository: PromoRepository

    @Inject
    lateinit var notificationDispatcher: UoNotificationDispatcher

    @Inject
    lateinit var webParser: HkExpressWebParser

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (!NotificationPromoFilter.isMonitoredPackage(pkg)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        serviceScope.launch {
            val prefs = userPreferencesStore.getSnapshot()
            if (!prefs.notificationListenerEnabled) return@launch

            val draft = NotificationPromoFilter.filterAndBuildDraft(
                packageName = pkg,
                title = title,
                text = text,
                bigText = bigText,
                includePartnerOffers = prefs.includePartnerOffers,
                postedAtEpochMs = postedAt,
                parser = webParser,
            ) ?: return@launch

            val now = System.currentTimeMillis()
            val dealId = promoRepository.addManualDeal(draft, nowEpochMs = now)
            if (dealId <= 0L) return@launch

            val persisted = promoRepository.getDealById(dealId)
            val isNewlyInserted = persisted != null && persisted.discoveredAtEpochMs == now
            if (!isNewlyInserted) return@launch

            if (NotificationPromoFilter.shouldSendSecondaryAlert(
                    draft = draft,
                    watchedAirports = prefs.watchedAirportIatas,
                    alertEnabled = prefs.notificationListenerAlertEnabled,
                )
            ) {
                notificationDispatcher.postNewDealNotification(
                    dealId = dealId,
                    title = draft.title,
                    summary = draft.summary,
                    priceLabel = draft.minPriceLabel,
                    url = draft.url,
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
