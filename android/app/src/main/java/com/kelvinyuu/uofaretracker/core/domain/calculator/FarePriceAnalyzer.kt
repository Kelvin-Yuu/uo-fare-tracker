package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import java.util.Locale
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class PriceDropReason {
    HIT_TARGET,
    DROP_15_PERCENT_VS_AVG,
    NEW_HISTORICAL_LOW,
}

data class RoutePriceSummary(
    val routeId: Long,
    val latestPriceHkd: Double?,
    val latestSnapshot: PriceSnapshotEntity?,
    val averagePriceHkd: Double?,
    val historicalLowestHkd: Double?,
    val targetPriceHkd: Double,
    val dropPercentVsAverage: Double?,
    val isHitTarget: Boolean,
    val isNewHistoricalLow: Boolean,
    val triggeredReasons: List<PriceDropReason>,
    val trendPointsHkd: List<Pair<Long, Double>>,
)

object FarePriceAnalyzer {

    const val DROP_ALERT_THRESHOLD_PERCENT = 15.0

    private val legsSerializer = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun analyze(
        route: WatchedRouteEntity,
        snapshots: List<PriceSnapshotEntity>,
        ratesPerHkd: Map<CurrencyCode, Double> = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
    ): RoutePriceSummary {
        val targetPriceHkd = ExchangeRateConverter.convert(
            amount = route.targetPriceMajor,
            from = route.currencyCode,
            to = CurrencyCode.HKD,
            rates = ratesPerHkd,
        )

        if (snapshots.isEmpty()) {
            return RoutePriceSummary(
                routeId = route.id,
                latestPriceHkd = null,
                latestSnapshot = null,
                averagePriceHkd = null,
                historicalLowestHkd = null,
                targetPriceHkd = targetPriceHkd,
                dropPercentVsAverage = null,
                isHitTarget = false,
                isNewHistoricalLow = false,
                triggeredReasons = emptyList(),
                trendPointsHkd = emptyList(),
            )
        }

        val sorted = snapshots.sortedWith(
            compareBy<PriceSnapshotEntity> { it.capturedAtEpochMs }.thenBy { it.id },
        )
        val trendPointsHkd = sorted.map { snapshot ->
            val priceHkd = ExchangeRateConverter.convert(
                amount = snapshot.priceMajor,
                from = snapshot.currencyCode,
                to = CurrencyCode.HKD,
                rates = ratesPerHkd,
            )
            snapshot.capturedAtEpochMs to priceHkd
        }

        val latestSnapshot = sorted.last()
        val latestPriceHkd = trendPointsHkd.last().second
        val pricesHkd = trendPointsHkd.map { it.second }
        val averagePriceHkd = pricesHkd.average()
        val historicalLowestHkd = pricesHkd.minOrNull() ?: latestPriceHkd

        val dropPercentVsAverage = if (averagePriceHkd > 0.0) {
            ((averagePriceHkd - latestPriceHkd) / averagePriceHkd) * 100.0
        } else {
            null
        }

        val isHitTarget = latestPriceHkd <= targetPriceHkd
        val isNewHistoricalLow = sorted.size >= 2 && latestPriceHkd < pricesHkd.dropLast(1).min()

        val reasons = buildList {
            if (isHitTarget) add(PriceDropReason.HIT_TARGET)
            if (dropPercentVsAverage != null && dropPercentVsAverage >= DROP_ALERT_THRESHOLD_PERCENT) {
                add(PriceDropReason.DROP_15_PERCENT_VS_AVG)
            }
            if (isNewHistoricalLow) add(PriceDropReason.NEW_HISTORICAL_LOW)
        }

        return RoutePriceSummary(
            routeId = route.id,
            latestPriceHkd = latestPriceHkd,
            latestSnapshot = latestSnapshot,
            averagePriceHkd = averagePriceHkd,
            historicalLowestHkd = historicalLowestHkd,
            targetPriceHkd = targetPriceHkd,
            dropPercentVsAverage = dropPercentVsAverage,
            isHitTarget = isHitTarget,
            isNewHistoricalLow = isNewHistoricalLow,
            triggeredReasons = reasons,
            trendPointsHkd = trendPointsHkd,
        )
    }

    fun normalizeFlightNumber(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(Regex("\\s+"), "").uppercase(Locale.US)
        return cleaned.ifEmpty { null }
    }

    fun parseLegs(legsJson: String?): List<WatchedRouteLeg> {
        if (legsJson.isNullOrBlank()) return emptyList()
        return runCatching {
            legsSerializer.decodeFromString<List<WatchedRouteLeg>>(legsJson)
        }.getOrDefault(emptyList())
    }

    fun encodeLegs(legs: List<WatchedRouteLeg>): String? {
        if (legs.isEmpty()) return null
        return legsSerializer.encodeToString(legs)
    }
}
