package com.kelvinyuu.uofaretracker.data.repository

import com.kelvinyuu.uofaretracker.core.database.dao.ExchangeRateDao
import com.kelvinyuu.uofaretracker.core.database.entity.ExchangeRateEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.network.ExchangeRateApi
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferences
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class ExchangeRatesSnapshot(
    val ratesPerHkd: Map<CurrencyCode, Double>,
    val updatedAtEpochMs: Long,
    val sourceLabel: String,
    val isManualOverride: Boolean,
)

/**
 * Caches HKD -> CNY / MOP exchange rates in [ExchangeRateDao], refreshes daily via
 * [ExchangeRateApi], and honors user manual overrides in [UserPreferencesStore].
 */
@Singleton
class ExchangeRateRepository @Inject constructor(
    private val exchangeRateDao: ExchangeRateDao,
    private val exchangeRateApi: ExchangeRateApi,
    private val userPreferencesStore: UserPreferencesStore,
) {
    fun observeRatesSnapshot(): Flow<ExchangeRatesSnapshot> = combine(
        exchangeRateDao.observeAll(),
        userPreferencesStore.preferencesFlow,
    ) { dbRates, prefs ->
        resolveSnapshot(dbRates, prefs)
    }

    fun observeEffectiveRates(): Flow<Map<CurrencyCode, Double>> =
        observeRatesSnapshot().map { it.ratesPerHkd }

    suspend fun getEffectiveRates(): Map<CurrencyCode, Double> =
        observeEffectiveRates().first()

    suspend fun getRatesSnapshot(): ExchangeRatesSnapshot =
        observeRatesSnapshot().first()

    suspend fun refreshIfStale(
        maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS,
        force: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ExchangeRatesSnapshot {
        val lastUpdated = exchangeRateDao.getLastUpdatedAtEpochMs()
        val isStale = lastUpdated == null || (nowEpochMs - lastUpdated) >= maxAgeMillis

        if (force || isStale) {
            val response = exchangeRateApi.fetchHkdRates()
            val shouldPersist = !response.isFallback || lastUpdated == null
            if (shouldPersist) {
                val source = if (response.isFallback) SOURCE_FALLBACK else SOURCE_OPEN_ER_API
                val entities = listOf(
                    ExchangeRateEntity(
                        currencyCode = CurrencyCode.HKD,
                        ratePerHkd = 1.0,
                        source = source,
                        updatedAtEpochMs = response.updatedAtEpochMillis,
                    ),
                    ExchangeRateEntity(
                        currencyCode = CurrencyCode.CNY,
                        ratePerHkd = response.cnyPerHkd,
                        source = source,
                        updatedAtEpochMs = response.updatedAtEpochMillis,
                    ),
                    ExchangeRateEntity(
                        currencyCode = CurrencyCode.MOP,
                        ratePerHkd = response.mopPerHkd,
                        source = source,
                        updatedAtEpochMs = response.updatedAtEpochMillis,
                    ),
                )
                exchangeRateDao.upsertAll(entities)
            }
        }

        return resolveSnapshot(
            dbRates = exchangeRateDao.getAll(),
            prefs = userPreferencesStore.getSnapshot(),
        )
    }

    suspend fun setManualOverride(cnyPerHkd: Double?, mopPerHkd: Double?) {
        userPreferencesStore.setManualExchangeRates(cnyPerHkd, mopPerHkd)
    }

    suspend fun clearManualOverride() {
        userPreferencesStore.clearManualExchangeRates()
    }

    private fun resolveSnapshot(
        dbRates: List<ExchangeRateEntity>,
        prefs: UserPreferences,
    ): ExchangeRatesSnapshot {
        val dbMap = dbRates.associateBy { it.currencyCode }
        val dbCny = dbMap[CurrencyCode.CNY]?.ratePerHkd
        val dbMop = dbMap[CurrencyCode.MOP]?.ratePerHkd

        val manualCny = prefs.manualCnyPerHkd
        val manualMop = prefs.manualMopPerHkd
        val hasManualOverride = manualCny != null || manualMop != null

        val effectiveRates = ExchangeRateConverter.buildRatesMap(
            cnyPerHkd = manualCny ?: dbCny,
            mopPerHkd = manualMop ?: dbMop,
        )

        val latestUpdated = dbRates.maxOfOrNull { it.updatedAtEpochMs } ?: 0L
        val dbSource = dbMap[CurrencyCode.CNY]?.source
            ?: dbMap[CurrencyCode.MOP]?.source
            ?: SOURCE_FALLBACK

        return ExchangeRatesSnapshot(
            ratesPerHkd = effectiveRates,
            updatedAtEpochMs = latestUpdated,
            sourceLabel = if (hasManualOverride) SOURCE_MANUAL else dbSource,
            isManualOverride = hasManualOverride,
        )
    }

    companion object {
        val DEFAULT_MAX_AGE_MILLIS: Long = TimeUnit.HOURS.toMillis(24)
        const val SOURCE_OPEN_ER_API = "open.er-api.com"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_FALLBACK = "default"
    }
}
