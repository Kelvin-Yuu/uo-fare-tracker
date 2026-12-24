package com.kelvinyuu.uofaretracker.core.preferences

import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode

/**
 * User-configurable preferences persisted in Jetpack DataStore.
 */
data class UserPreferences(
    val primaryCurrency: CurrencyCode = CurrencyCode.CNY,
    val language: AppLanguage = AppLanguage.ZH_HANS,
    val includePartnerOffers: Boolean = false,
    val watchedAirportIatas: Set<String> = emptySet(),
    val flashSaleLeadMinutesFirst: Int = 15,
    val flashSaleLeadMinutesSecond: Int = 2,
    val manualCnyPerHkd: Double? = null,
    val manualMopPerHkd: Double? = null,
    val notificationListenerEnabled: Boolean = false,
    val notificationListenerAlertEnabled: Boolean = true,
    val aiProviderProtocol: AiProviderProtocol = AiProviderProtocol.GEMINI,
    val pollIntervalMinutes: Int = 60,
    val serpApiMonthlyQuotaLimit: Int = 220,
    val serpApiUsedCount: Int = 0,
    val parserSchemaVersion: Int = 1,
    val cloudSyncEnabled: Boolean = false,
    val cloudFareProxyEnabled: Boolean = false,
)
