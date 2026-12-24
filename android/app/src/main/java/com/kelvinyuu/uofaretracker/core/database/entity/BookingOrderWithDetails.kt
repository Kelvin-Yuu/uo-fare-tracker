package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Embedded
import androidx.room.Relation
import kotlinx.serialization.Serializable

/**
 * Room relation aggregate combining a [BookingOrderEntity] with its linked
 * [FlightSegmentEntity] legs and [PassengerAllowanceEntity] rows.
 */
@Serializable
data class BookingOrderWithDetails(
    @Embedded
    val order: BookingOrderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "orderId",
    )
    val segments: List<FlightSegmentEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "orderId",
    )
    val passengers: List<PassengerAllowanceEntity> = emptyList(),
) {
    val sortedSegments: List<FlightSegmentEntity>
        get() = segments.sortedWith(compareBy({ it.segmentIndex }, { it.departureEpochMs }))

    val firstDepartureEpochMs: Long?
        get() = segments.minOfOrNull { it.departureEpochMs }

    val lastArrivalEpochMs: Long?
        get() = segments.maxOfOrNull { it.arrivalEpochMs }

    fun isUpcoming(nowEpochMs: Long): Boolean {
        val referenceEpoch = lastArrivalEpochMs ?: firstDepartureEpochMs ?: return false
        return referenceEpoch >= nowEpochMs
    }
}

/**
 * Projection returned by destination visit frequency analytics queries.
 */
data class DestinationVisitCount(
    val iata: String,
    val visitCount: Int,
)
