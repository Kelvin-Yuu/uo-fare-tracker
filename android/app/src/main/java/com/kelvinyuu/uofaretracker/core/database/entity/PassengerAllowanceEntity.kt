package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.Serializable

/**
 * Per-passenger baggage allowance, fare tier, and seat assignment under a [BookingOrderEntity].
 * When [segmentId] is null, the allowance applies across all segments of the order; otherwise it
 * overrides allowances for that specific [FlightSegmentEntity].
 */
@Serializable
@Entity(
    tableName = "passenger_allowances",
    foreignKeys = [
        ForeignKey(
            entity = BookingOrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["segmentId"]),
    ],
)
data class PassengerAllowanceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val orderId: Long = 0L,
    val segmentId: Long? = null,
    val passengerName: String,
    val fareTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val hasCabinBag: Boolean = fareTier.includesCabinBag,
    val checkedBagKg: Int = fareTier.checkedBagKg,
    val seatNumber: String? = null,
    val specialNote: String? = null,
)
