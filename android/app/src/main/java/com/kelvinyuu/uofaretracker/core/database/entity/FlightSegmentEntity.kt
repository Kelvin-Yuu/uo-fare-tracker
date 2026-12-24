package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Individual flight leg belonging to a [BookingOrderEntity] (e.g. outbound HKG->KIX, return KIX->HKG).
 */
@Serializable
@Entity(
    tableName = "flight_segments",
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
        Index(value = ["departureEpochMs"]),
    ],
)
data class FlightSegmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val orderId: Long = 0L,
    val segmentIndex: Int = 0,
    val flightNumber: String,
    val originIata: String,
    val destinationIata: String,
    val departureEpochMs: Long,
    val arrivalEpochMs: Long,
    val originTimezone: String = "Asia/Hong_Kong",
    val destinationTimezone: String = "Asia/Hong_Kong",
    val departureTerminal: String? = null,
    val checkInReminderEnabled: Boolean = true,
    val reminder48hScheduled: Boolean = false,
    val reminder24hScheduled: Boolean = false,
)
