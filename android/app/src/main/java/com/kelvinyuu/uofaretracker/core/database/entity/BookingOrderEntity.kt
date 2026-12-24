package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.BookingChannel
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import kotlinx.serialization.Serializable

/**
 * Top-level booked HK Express order anchored on a 6-character PNR.
 * Normalized with child [FlightSegmentEntity] rows (outbound/return/multi-leg)
 * and [PassengerAllowanceEntity] rows (per-passenger fare tier, bags, and seat).
 */
@Serializable
@Entity(
    tableName = "booking_orders",
    indices = [
        Index(value = ["pnr"]),
        Index(value = ["createdAtEpochMs"]),
    ],
)
data class BookingOrderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val pnr: String,
    val bookingChannel: BookingChannel = BookingChannel.OFFICIAL_WEB,
    val totalPaidMinor: Long = 0L,
    val currencyCode: CurrencyCode = CurrencyCode.CNY,
    val bookedAtEpochMs: Long? = null,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val notes: String = "",
    val isCancelled: Boolean = false,
    val calendarSynced: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    val totalPaidMajor: Double
        get() = totalPaidMinor / 100.0
}
