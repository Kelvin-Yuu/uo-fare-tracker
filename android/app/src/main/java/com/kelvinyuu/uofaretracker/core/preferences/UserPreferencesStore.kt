package com.kelvinyuu.uofaretracker.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "uo_user_preferences",
)

/**
 * Typed reactive DataStore wrapper managing [UserPreferences].
 *
 * Annotated with [@Singleton] and [@Inject] so Hilt provides it directly without duplicate
 * `@Provides` bindings, while keeping a [DataStore]-backed constructor for isolated testing.
 */
@Singleton
class UserPreferencesStore(
    private val dataStore: DataStore<Preferences>,
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context.userPreferencesDataStore)

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> mapPreferences(prefs) }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setPrimaryCurrency(currency: CurrencyCode) {
        dataStore.edit { it[KEY_PRIMARY_CURRENCY] = currency.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setIncludePartnerOffers(include: Boolean) {
        dataStore.edit { it[KEY_INCLUDE_PARTNER_OFFERS] = include }
    }

    suspend fun setWatchedAirportIatas(iatas: Set<String>) {
        val normalized = iatas.map { it.trim().uppercase(Locale.US) }
            .filter { it.length == 3 }
            .toSet()
        dataStore.edit { it[KEY_WATCHED_AIRPORT_IATAS] = normalized }
    }

    suspend fun toggleWatchedAirport(iata: String) {
        val normalized = iata.trim().uppercase(Locale.US)
        if (normalized.length != 3) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_WATCHED_AIRPORT_IATAS].orEmpty().toMutableSet()
            if (!current.add(normalized)) {
                current.remove(normalized)
            }
            prefs[KEY_WATCHED_AIRPORT_IATAS] = current
        }
    }

    suspend fun setFlashSaleLeadMinutes(firstMinutes: Int, secondMinutes: Int) {
        val safeFirst = firstMinutes.coerceIn(1, 240)
        val safeSecond = secondMinutes.coerceIn(0, safeFirst)
        dataStore.edit { prefs ->
            prefs[KEY_FLASH_SALE_LEAD_FIRST] = safeFirst
            prefs[KEY_FLASH_SALE_LEAD_SECOND] = safeSecond
        }
    }

    suspend fun setManualExchangeRates(cnyPerHkd: Double?, mopPerHkd: Double?) {
        dataStore.edit { prefs ->
            if (cnyPerHkd != null && cnyPerHkd.isFinite() && cnyPerHkd > 0.0) {
                prefs[KEY_MANUAL_CNY_PER_HKD] = cnyPerHkd
            } else {
                prefs.remove(KEY_MANUAL_CNY_PER_HKD)
            }
            if (mopPerHkd != null && mopPerHkd.isFinite() && mopPerHkd > 0.0) {
                prefs[KEY_MANUAL_MOP_PER_HKD] = mopPerHkd
            } else {
                prefs.remove(KEY_MANUAL_MOP_PER_HKD)
            }
        }
    }

    suspend fun clearManualExchangeRates() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_MANUAL_CNY_PER_HKD)
            prefs.remove(KEY_MANUAL_MOP_PER_HKD)
        }
    }

    suspend fun setNotificationListenerEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATION_LISTENER_ENABLED] = enabled }
    }

    suspend fun setNotificationListenerAlertEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATION_LISTENER_ALERT_ENABLED] = enabled }
    }

    suspend fun setAiProviderProtocol(protocol: AiProviderProtocol) {
        dataStore.edit { it[KEY_AI_PROVIDER_PROTOCOL] = protocol.name }
    }

    suspend fun setPollIntervalMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceAtLeast(15)
        dataStore.edit { it[KEY_POLL_INTERVAL_MINUTES] = safeMinutes }
    }

    suspend fun setSerpApiQuotaLimit(limit: Int) {
        dataStore.edit { it[KEY_SERP_API_QUOTA_LIMIT] = limit.coerceAtLeast(0) }
    }

    suspend fun setSerpApiUsedCount(usedCount: Int) {
        dataStore.edit { it[KEY_SERP_API_USED_COUNT] = usedCount.coerceAtLeast(0) }
    }

    suspend fun incrementSerpApiUsedCount(delta: Int = 1) {
        if (delta <= 0) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_SERP_API_USED_COUNT] ?: 0
            prefs[KEY_SERP_API_USED_COUNT] = current + delta
        }
    }

    suspend fun resetSerpApiUsedCount() {
        setSerpApiUsedCount(0)
    }

    suspend fun setParserSchemaVersion(version: Int) {
        dataStore.edit { it[KEY_PARSER_SCHEMA_VERSION] = version }
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CLOUD_SYNC_ENABLED] = enabled }
    }

    suspend fun setCloudFareProxyEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CLOUD_FARE_PROXY_ENABLED] = enabled }
    }

    private fun mapPreferences(prefs: Preferences): UserPreferences {
        return UserPreferences(
            primaryCurrency = CurrencyCode.fromNameOrDefault(
                prefs[KEY_PRIMARY_CURRENCY],
                CurrencyCode.CNY,
            ),
            language = AppLanguage.fromNameOrDefault(
                prefs[KEY_LANGUAGE],
                AppLanguage.ZH_HANS,
            ),
            includePartnerOffers = prefs[KEY_INCLUDE_PARTNER_OFFERS] ?: false,
            watchedAirportIatas = prefs[KEY_WATCHED_AIRPORT_IATAS] ?: emptySet(),
            flashSaleLeadMinutesFirst = prefs[KEY_FLASH_SALE_LEAD_FIRST] ?: 15,
            flashSaleLeadMinutesSecond = prefs[KEY_FLASH_SALE_LEAD_SECOND] ?: 2,
            manualCnyPerHkd = prefs[KEY_MANUAL_CNY_PER_HKD]?.takeIf { it.isFinite() && it > 0.0 },
            manualMopPerHkd = prefs[KEY_MANUAL_MOP_PER_HKD]?.takeIf { it.isFinite() && it > 0.0 },
            notificationListenerEnabled = prefs[KEY_NOTIFICATION_LISTENER_ENABLED] ?: false,
            notificationListenerAlertEnabled = prefs[KEY_NOTIFICATION_LISTENER_ALERT_ENABLED] ?: true,
            aiProviderProtocol = AiProviderProtocol.fromNameOrDefault(
                prefs[KEY_AI_PROVIDER_PROTOCOL],
                AiProviderProtocol.GEMINI,
            ),
            pollIntervalMinutes = prefs[KEY_POLL_INTERVAL_MINUTES] ?: 60,
            serpApiMonthlyQuotaLimit = prefs[KEY_SERP_API_QUOTA_LIMIT] ?: 220,
            serpApiUsedCount = prefs[KEY_SERP_API_USED_COUNT] ?: 0,
            parserSchemaVersion = prefs[KEY_PARSER_SCHEMA_VERSION] ?: 1,
            cloudSyncEnabled = prefs[KEY_CLOUD_SYNC_ENABLED] ?: false,
            cloudFareProxyEnabled = prefs[KEY_CLOUD_FARE_PROXY_ENABLED] ?: false,
        )
    }

    private companion object {
        val KEY_PRIMARY_CURRENCY = stringPreferencesKey("primary_currency")
        val KEY_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_INCLUDE_PARTNER_OFFERS = booleanPreferencesKey("include_partner_offers")
        val KEY_WATCHED_AIRPORT_IATAS = stringSetPreferencesKey("watched_airport_iatas")
        val KEY_FLASH_SALE_LEAD_FIRST = intPreferencesKey("flash_sale_lead_minutes_first")
        val KEY_FLASH_SALE_LEAD_SECOND = intPreferencesKey("flash_sale_lead_minutes_second")
        val KEY_MANUAL_CNY_PER_HKD = doublePreferencesKey("manual_cny_per_hkd")
        val KEY_MANUAL_MOP_PER_HKD = doublePreferencesKey("manual_mop_per_hkd")
        val KEY_NOTIFICATION_LISTENER_ENABLED = booleanPreferencesKey("notification_listener_enabled")
        val KEY_NOTIFICATION_LISTENER_ALERT_ENABLED = booleanPreferencesKey("notification_listener_alert_enabled")
        val KEY_AI_PROVIDER_PROTOCOL = stringPreferencesKey("ai_provider_protocol")
        val KEY_POLL_INTERVAL_MINUTES = intPreferencesKey("poll_interval_minutes")
        val KEY_SERP_API_QUOTA_LIMIT = intPreferencesKey("serp_api_monthly_quota_limit")
        val KEY_SERP_API_USED_COUNT = intPreferencesKey("serp_api_used_count")
        val KEY_PARSER_SCHEMA_VERSION = intPreferencesKey("parser_schema_version")
        val KEY_CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val KEY_CLOUD_FARE_PROXY_ENABLED = booleanPreferencesKey("cloud_fare_proxy_enabled")
    }
}
