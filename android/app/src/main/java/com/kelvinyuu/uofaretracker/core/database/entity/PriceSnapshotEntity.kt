package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.Serializable

/**
 * Historical observed fare price point linked to a [WatchedRouteEntity].
 */
@Serializable
@Entity(
    tableName = "price_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = WatchedRouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routeId"]),
        Index(value = ["capturedAtEpochMs"]),
    ],
)
data class PriceSnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val routeId: Long,
    val providerName: String,
    val priceMinor: Long,
    val currencyCode: CurrencyCode,
    val fareTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val departDateIso: String? = null,
    val returnDateIso: String? = null,
    val flightNumber: String? = null,
    val bookingUrl: String? = null,
    val capturedAtEpochMs: Long,
    val isManualEntry: Boolean = false,
    val note: String? = null,
) {
    val priceMajor: Double
        get() = priceMinor / 100.0
}
