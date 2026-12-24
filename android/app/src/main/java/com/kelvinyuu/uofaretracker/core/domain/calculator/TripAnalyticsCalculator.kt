package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.TripAnalyticsSummary
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Lightweight domain projection of a booked trip used for annual spend and destination analytics.
 */
data class TripAnalyticsRecord(
    val totalPaidMinor: Long,
    val currencyCode: CurrencyCode,
    val isCancelled: Boolean,
    val segmentDeparturesEpochMs: List<Long>,
    val segmentDestinationIatas: List<String>,
)

/**
 * Pure Kotlin aggregator computing [TripAnalyticsSummary] converted into the user's primary currency.
 */
object TripAnalyticsCalculator {

    private val HKT_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")

    /**
     * Computes flight spend, average cost per segment, order/segment totals, and visited destination
     * counts (excluding HKG return legs) for [year] (or all years when [year] == 0).
     */
    fun summarize(
        records: List<TripAnalyticsRecord>,
        year: Int,
        primaryCurrency: CurrencyCode = CurrencyCode.CNY,
        rates: Map<CurrencyCode, Double> = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
    ): TripAnalyticsSummary {
        val activeRecords = records.filterNot { it.isCancelled }
        val matchingRecords = if (year <= 0) {
            activeRecords
        } else {
            activeRecords.filter { record ->
                record.segmentDeparturesEpochMs.any { epochMs ->
                    Instant.ofEpochMilli(epochMs).atZone(HKT_ZONE).year == year
                }
            }
        }

        var totalSegments = 0
        var totalSpendPrimary = 0.0
        val destinationCounts = linkedMapOf<String, Int>()

        for (record in matchingRecords) {
            totalSegments += record.segmentDestinationIatas.size
            val paidMajor = record.totalPaidMinor / 100.0
            totalSpendPrimary += ExchangeRateConverter.convert(
                amount = paidMajor,
                from = record.currencyCode,
                to = primaryCurrency,
                rates = rates,
            )

            for (rawDest in record.segmentDestinationIatas) {
                val iata = rawDest.trim().uppercase(Locale.US)
                if (iata.length == 3 && iata != "HKG") {
                    destinationCounts[iata] = (destinationCounts[iata] ?: 0) + 1
                }
            }
        }

        val sortedDestinations = destinationCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .associate { it.key to it.value }

        val avgSegmentCost = if (totalSegments > 0) totalSpendPrimary / totalSegments else 0.0

        return TripAnalyticsSummary(
            year = year,
            totalOrders = matchingRecords.size,
            totalSegments = totalSegments,
            totalSpendPrimaryCurrency = totalSpendPrimary,
            avgSegmentCostPrimaryCurrency = avgSegmentCost,
            visitedAirports = sortedDestinations,
            primaryCurrency = primaryCurrency,
        )
    }
}
