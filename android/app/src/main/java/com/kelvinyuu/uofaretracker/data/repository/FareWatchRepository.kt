package com.kelvinyuu.uofaretracker.data.repository

import com.kelvinyuu.uofaretracker.core.database.dao.WatchedRouteDao
import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.calculator.OtaDeepLinkBuilder
import com.kelvinyuu.uofaretracker.core.domain.calculator.PriceDropReason
import com.kelvinyuu.uofaretracker.core.domain.calculator.RoutePriceSummary
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher
import com.kelvinyuu.uofaretracker.data.source.DemoMockFareProvider
import com.kelvinyuu.uofaretracker.data.source.FareProviderResult
import com.kelvinyuu.uofaretracker.data.source.FareProviderRouter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class WatchedRouteWithSnapshots(
    val route: WatchedRouteEntity,
    val snapshots: List<PriceSnapshotEntity>,
    val summary: RoutePriceSummary,
)

data class FareCheckResult(
    val routeId: Long,
    val succeeded: Boolean,
    val providerUsed: String,
    val priceHkd: Double? = null,
    val triggeredAlert: Boolean = false,
    val errorMessage: String? = null,
    val quotaLimited: Boolean = false,
)

data class FareBatchCheckSummary(
    val totalChecked: Int,
    val succeeded: Int,
    val failed: Int,
    val alertsSent: Int,
    val quotaLimitedCount: Int,
)

@Singleton
class FareWatchRepository @Inject constructor(
    private val watchedRouteDao: WatchedRouteDao,
    private val fareProviderRouter: FareProviderRouter,
    private val demoMockFareProvider: DemoMockFareProvider,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val notificationDispatcher: UoNotificationDispatcher,
) {

    fun observeWatchedRoutesWithSnapshots(): Flow<List<WatchedRouteWithSnapshots>> = combine(
        watchedRouteDao.observeAllRoutes(),
        watchedRouteDao.observeAllSnapshots(),
        exchangeRateRepository.observeEffectiveRates(),
    ) { routes, allSnapshots, rates ->
        val grouped = allSnapshots.groupBy { it.routeId }
        routes.map { route ->
            val snapshots = grouped[route.id].orEmpty()
            val summary = FarePriceAnalyzer.analyze(
                route = route,
                snapshots = snapshots,
                ratesPerHkd = rates,
            )
            WatchedRouteWithSnapshots(
                route = route,
                snapshots = snapshots,
                summary = summary,
            )
        }
    }

    suspend fun saveRoute(route: WatchedRouteEntity): Long {
        val normalized = route.copy(
            originIata = route.originIata.trim().uppercase(),
            destinationIata = route.destinationIata.trim().uppercase(),
            outboundFlightNumber = FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber),
            returnFlightNumber = FarePriceAnalyzer.normalizeFlightNumber(route.returnFlightNumber),
            createdAtEpochMs = if (route.createdAtEpochMs == 0L) System.currentTimeMillis() else route.createdAtEpochMs,
        )
        return watchedRouteDao.upsertRoute(normalized)
    }

    suspend fun deleteRoute(routeId: Long) {
        watchedRouteDao.deleteRouteById(routeId)
    }

    suspend fun setRouteEnabled(routeId: Long, enabled: Boolean) {
        watchedRouteDao.setRouteEnabled(routeId, enabled)
    }

    suspend fun recordManualSnapshot(
        routeId: Long,
        priceMajor: Double,
        currency: CurrencyCode,
        platform: OtaPlatform,
        fareTier: UoFareTier,
        flightNumber: String? = null,
        note: String? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        val route = watchedRouteDao.getRouteById(routeId)
        val priceMinor = (priceMajor * 100.0).roundToLong().coerceAtLeast(0L)
        val snapshot = PriceSnapshotEntity(
            routeId = routeId,
            providerName = platform.id,
            priceMinor = priceMinor,
            currencyCode = currency,
            fareTier = fareTier,
            departDateIso = route?.departDateIso,
            returnDateIso = route?.returnDateIso,
            flightNumber = FarePriceAnalyzer.normalizeFlightNumber(flightNumber),
            bookingUrl = route?.let { OtaDeepLinkBuilder.buildUrl(platform, it) },
            capturedAtEpochMs = nowEpochMs,
            isManualEntry = true,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
        )
        val insertedId = watchedRouteDao.insertSnapshot(snapshot)

        if (route != null) {
            val rates = exchangeRateRepository.getEffectiveRates()
            updateLowestObservedIfBetter(route, priceMinor, currency, nowEpochMs, rates)
        }
        return insertedId
    }

    suspend fun checkRouteNow(
        routeId: Long,
        notifyOnDrop: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): FareCheckResult {
        val route = watchedRouteDao.getRouteById(routeId)
            ?: return FareCheckResult(
                routeId = routeId,
                succeeded = false,
                providerUsed = "NONE",
                errorMessage = "Route not found",
            )

        return when (val result = fareProviderRouter.fetchFare(route, nowEpochMs)) {
            is FareProviderResult.Success -> {
                val quote = result.quote
                val snapshot = PriceSnapshotEntity(
                    routeId = route.id,
                    providerName = quote.providerName,
                    priceMinor = quote.priceMinor,
                    currencyCode = quote.currencyCode,
                    fareTier = quote.fareTier,
                    departDateIso = quote.departDateIso,
                    returnDateIso = quote.returnDateIso,
                    flightNumber = quote.flightNumber,
                    bookingUrl = quote.bookingUrl,
                    capturedAtEpochMs = nowEpochMs,
                    isManualEntry = false,
                )
                watchedRouteDao.insertSnapshot(snapshot)

                val rates = exchangeRateRepository.getEffectiveRates()
                updateLowestObservedIfBetter(route, quote.priceMinor, quote.currencyCode, nowEpochMs, rates)

                val allSnapshots = watchedRouteDao.getSnapshotsForRoute(route.id)
                val summary = FarePriceAnalyzer.analyze(route, allSnapshots, rates)
                val latestPriceHkd = summary.latestPriceHkd

                var alertSent = false
                if (notifyOnDrop && summary.triggeredReasons.isNotEmpty() && latestPriceHkd != null) {
                    val routeLabel = "${AirportGroupCatalog.displayCode(route.originIata)} -> ${
                        AirportGroupCatalog.displayCode(route.destinationIata)
                    }"
                    val priceText = CurrencyCode.HKD.format(latestPriceHkd)
                    val reasonText = buildReasonSummary(summary.triggeredReasons)
                    alertSent = notificationDispatcher.postPriceDropAlert(
                        routeId = route.id,
                        routeLabel = routeLabel,
                        currentPriceText = priceText,
                        reason = reasonText,
                    )
                }

                FareCheckResult(
                    routeId = route.id,
                    succeeded = true,
                    providerUsed = quote.providerName,
                    priceHkd = latestPriceHkd,
                    triggeredAlert = alertSent,
                )
            }

            is FareProviderResult.Unavailable -> FareCheckResult(
                routeId = route.id,
                succeeded = false,
                providerUsed = route.providerPreference,
                errorMessage = result.reason,
                quotaLimited = result.quotaLimited,
            )

            is FareProviderResult.Error -> FareCheckResult(
                routeId = route.id,
                succeeded = false,
                providerUsed = route.providerPreference,
                errorMessage = result.message,
                quotaLimited = result.quotaLimited,
            )
        }
    }

    suspend fun checkAllEnabledRoutes(
        notifyOnDrop: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): FareBatchCheckSummary {
        val enabledRoutes = watchedRouteDao.getEnabledRoutes()
        var succeeded = 0
        var failed = 0
        var alertsSent = 0
        var quotaLimitedCount = 0

        for (route in enabledRoutes) {
            val res = checkRouteNow(
                routeId = route.id,
                notifyOnDrop = notifyOnDrop,
                nowEpochMs = nowEpochMs,
            )
            if (res.succeeded) {
                succeeded++
                if (res.triggeredAlert) alertsSent++
            } else {
                failed++
                if (res.quotaLimited) quotaLimitedCount++
            }
        }

        return FareBatchCheckSummary(
            totalChecked = enabledRoutes.size,
            succeeded = succeeded,
            failed = failed,
            alertsSent = alertsSent,
            quotaLimitedCount = quotaLimitedCount,
        )
    }

    suspend fun seedDemoRoutes(nowEpochMs: Long = System.currentTimeMillis()): Int {
        clearDemoRoutes()
        val demoItems = demoMockFareProvider.buildDemoRoutesWithSnapshots(nowEpochMs)
        var count = 0
        for ((route, snapshots) in demoItems) {
            val insertedRouteId = watchedRouteDao.upsertRoute(route)
            val boundSnapshots = snapshots.map { it.copy(routeId = insertedRouteId) }
            watchedRouteDao.insertSnapshots(boundSnapshots)
            count++
        }
        return count
    }

    suspend fun clearDemoRoutes(): Int {
        return watchedRouteDao.deleteRoutesByProvider(FareProviderOption.DEMO_MOCK.code)
    }

    private suspend fun updateLowestObservedIfBetter(
        route: WatchedRouteEntity,
        newPriceMinor: Long,
        newCurrency: CurrencyCode,
        checkedAtEpochMs: Long,
        rates: Map<CurrencyCode, Double>,
    ) {
        val currentLowestMinor = route.lowestObservedMinor
        val currentLowestCurrency = route.lowestObservedCurrency
        val newHkd = ExchangeRateConverter.convert(
            amount = newPriceMinor / 100.0,
            from = newCurrency,
            to = CurrencyCode.HKD,
            rates = rates,
        )
        val currentHkd = if (currentLowestMinor != null && currentLowestCurrency != null) {
            ExchangeRateConverter.convert(
                amount = currentLowestMinor / 100.0,
                from = currentLowestCurrency,
                to = CurrencyCode.HKD,
                rates = rates,
            )
        } else {
            Double.MAX_VALUE
        }

        if (newHkd < currentHkd) {
            watchedRouteDao.updateLowestObserved(
                id = route.id,
                lowestMinor = newPriceMinor,
                currency = newCurrency,
                checkedAtEpochMs = checkedAtEpochMs,
            )
        } else {
            watchedRouteDao.updateLowestObserved(
                id = route.id,
                lowestMinor = currentLowestMinor ?: newPriceMinor,
                currency = currentLowestCurrency ?: newCurrency,
                checkedAtEpochMs = checkedAtEpochMs,
            )
        }
    }

    private fun buildReasonSummary(reasons: List<PriceDropReason>): String {
        return reasons.joinToString(" · ") { reason ->
            when (reason) {
                PriceDropReason.HIT_TARGET -> "已达目标价"
                PriceDropReason.DROP_15_PERCENT_VS_AVG -> "低于均价 15%+"
                PriceDropReason.NEW_HISTORICAL_LOW -> "创历史新低"
            }
        }
    }
}
