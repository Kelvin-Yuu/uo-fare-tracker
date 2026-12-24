package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import kotlinx.serialization.Serializable

/**
 * User-monitored route for flight fare price tracking (M2/M3 multi-provider tracking).
 * Monetary amounts are stored in integer minor units (cents/fen) paired with [currencyCode].
 */
@Serializable
@Entity(
    tableName = "watched_routes",
    indices = [
        Index(value = ["originIata", "destinationIata"]),
    ],
)
data class WatchedRouteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originIata: String = "HKG",
    val destinationIata: String,
    val isRoundTrip: Boolean = true,
    val isFlexibleDate: Boolean = false,
    val departDateIso: String? = null,
    val returnDateIso: String? = null,
    val flexibleMonthIso: String? = null,
    val targetPriceMinor: Long,
    val currencyCode: CurrencyCode = CurrencyCode.CNY,
    val preferredTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val providerPreference: String = "AUTO",
    val enabled: Boolean = true,
    val lastCheckedAtEpochMs: Long? = null,
    val lowestObservedMinor: Long? = null,
    val lowestObservedCurrency: CurrencyCode? = null,
    val createdAtEpochMs: Long = 0L,
    val tripType: WatchTripType = WatchTripType.ROUND_TRIP,
    val outboundFlightNumber: String? = null,
    val returnFlightNumber: String? = null,
    val legsJson: String? = null,
) {
    val targetPriceMajor: Double
        get() = targetPriceMinor / 100.0
}
