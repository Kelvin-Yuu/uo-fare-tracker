package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Aggregated flight spend and visited destination statistics for a given year
 * (or [year] == 0 for all-time totals), expressed in the user's primary display currency.
 */
@Serializable
data class TripAnalyticsSummary(
    val year: Int,
    val totalOrders: Int,
    val totalSegments: Int,
    val totalSpendPrimaryCurrency: Double,
    val avgSegmentCostPrimaryCurrency: Double,
    val visitedAirports: Map<String, Int>,
    val primaryCurrency: CurrencyCode = CurrencyCode.CNY,
)
