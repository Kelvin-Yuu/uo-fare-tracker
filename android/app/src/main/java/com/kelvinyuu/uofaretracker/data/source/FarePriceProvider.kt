package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier

data class FareQuote(
    val providerName: String,
    val priceMinor: Long,
    val currencyCode: CurrencyCode,
    val fareTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val departDateIso: String? = null,
    val returnDateIso: String? = null,
    val flightNumber: String? = null,
    val bookingUrl: String? = null,
)

sealed interface FareProviderResult {
    data class Success(val quote: FareQuote) : FareProviderResult

    data class Unavailable(
        val reason: String,
        val quotaLimited: Boolean = false,
    ) : FareProviderResult

    data class Error(
        val message: String,
        val quotaLimited: Boolean = false,
    ) : FareProviderResult
}

interface FarePriceProvider {
    val option: FareProviderOption

    suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): FareProviderResult
}
