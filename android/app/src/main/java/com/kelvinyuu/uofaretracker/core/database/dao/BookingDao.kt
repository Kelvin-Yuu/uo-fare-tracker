package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.core.database.entity.DestinationVisitCount
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookingDao {

    @Transaction
    @Query("SELECT * FROM booking_orders ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeAllOrdersWithDetails(): Flow<List<BookingOrderWithDetails>>

    @Transaction
    @Query("SELECT * FROM booking_orders WHERE isCancelled = 0 ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeActiveOrdersWithDetails(): Flow<List<BookingOrderWithDetails>>

    @Transaction
    @Query("SELECT * FROM booking_orders ORDER BY createdAtEpochMs DESC, id DESC")
    suspend fun getAllOrdersWithDetails(): List<BookingOrderWithDetails>

    @Transaction
    @Query("SELECT * FROM booking_orders WHERE id = :orderId LIMIT 1")
    fun observeOrderWithDetails(orderId: Long): Flow<BookingOrderWithDetails?>

    @Transaction
    @Query("SELECT * FROM booking_orders WHERE id = :orderId LIMIT 1")
    suspend fun getOrderWithDetails(orderId: Long): BookingOrderWithDetails?

    @Transaction
    @Query("SELECT * FROM booking_orders WHERE pnr = :pnr LIMIT 1")
    suspend fun getOrderByPnr(pnr: String): BookingOrderWithDetails?

    @Transaction
    @Query(
        """
        SELECT DISTINCT o.*
        FROM booking_orders o
        INNER JOIN flight_segments s ON o.id = s.orderId
        WHERE o.isCancelled = 0
          AND s.departureEpochMs >= :startEpochMs
          AND s.departureEpochMs < :endEpochMs
        ORDER BY o.createdAtEpochMs DESC
        """
    )
    suspend fun getActiveOrdersInTimeRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): List<BookingOrderWithDetails>

    @Query(
        """
        SELECT s.destinationIata AS iata, COUNT(*) AS visitCount
        FROM flight_segments s
        INNER JOIN booking_orders o ON o.id = s.orderId
        WHERE o.isCancelled = 0
          AND s.destinationIata != 'HKG'
          AND s.departureEpochMs >= :startEpochMs
          AND s.departureEpochMs < :endEpochMs
        GROUP BY s.destinationIata
        ORDER BY visitCount DESC
        """
    )
    suspend fun getVisitedDestinationCounts(
        startEpochMs: Long,
        endEpochMs: Long,
    ): List<DestinationVisitCount>

    @Query(
        """
        SELECT s.*
        FROM flight_segments s
        INNER JOIN booking_orders o ON o.id = s.orderId
        WHERE o.isCancelled = 0
          AND s.checkInReminderEnabled = 1
          AND s.departureEpochMs > :nowEpochMs
        ORDER BY s.departureEpochMs ASC
        """
    )
    suspend fun getUpcomingSegmentsForReminders(nowEpochMs: Long): List<FlightSegmentEntity>

    @Query("SELECT * FROM flight_segments WHERE orderId = :orderId ORDER BY segmentIndex ASC, departureEpochMs ASC")
    suspend fun getSegmentsForOrder(orderId: Long): List<FlightSegmentEntity>

    @Query("SELECT * FROM flight_segments WHERE id = :segmentId LIMIT 1")
    suspend fun getSegmentById(segmentId: Long): FlightSegmentEntity?

    @Query(
        """
        UPDATE flight_segments
        SET reminder48hScheduled = :scheduled48h,
            reminder24hScheduled = :scheduled24h
        WHERE id = :segmentId
        """
    )
    suspend fun updateSegmentReminderFlags(
        segmentId: Long,
        scheduled48h: Boolean,
        scheduled24h: Boolean,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: BookingOrderEntity): Long

    @Update
    suspend fun updateOrder(order: BookingOrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<FlightSegmentEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPassengers(passengers: List<PassengerAllowanceEntity>): List<Long>

    @Query("DELETE FROM flight_segments WHERE orderId = :orderId")
    suspend fun deleteSegmentsForOrder(orderId: Long)

    @Query("DELETE FROM passenger_allowances WHERE orderId = :orderId")
    suspend fun deletePassengersForOrder(orderId: Long)

    @Query("DELETE FROM booking_orders WHERE id = :orderId")
    suspend fun deleteOrderById(orderId: Long)

    @Query("DELETE FROM booking_orders")
    suspend fun deleteAllOrders()

    @Query("UPDATE booking_orders SET calendarSynced = :synced, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :orderId")
    suspend fun setCalendarSynced(orderId: Long, synced: Boolean, updatedAtEpochMs: Long)

    @Query("UPDATE booking_orders SET isCancelled = :cancelled, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :orderId")
    suspend fun setOrderCancelled(orderId: Long, cancelled: Boolean, updatedAtEpochMs: Long)

    /**
     * Atomically creates or updates a [BookingOrderEntity] together with its normalized
     * [FlightSegmentEntity] legs and [PassengerAllowanceEntity] allowances.
     */
    @Transaction
    suspend fun saveOrderWithDetails(
        order: BookingOrderEntity,
        segments: List<FlightSegmentEntity>,
        passengers: List<PassengerAllowanceEntity>,
    ): Long {
        val orderId = if (order.id > 0L) {
            updateOrder(order)
            deleteSegmentsForOrder(order.id)
            deletePassengersForOrder(order.id)
            order.id
        } else {
            insertOrder(order)
        }

        val insertedSegmentIds = if (segments.isNotEmpty()) {
            insertSegments(
                segments.mapIndexed { index, segment ->
                    segment.copy(
                        id = 0L,
                        orderId = orderId,
                        segmentIndex = index,
                    )
                }
            )
        } else {
            emptyList()
        }

        val oldToNewSegmentId = segments.mapIndexedNotNull { index, segment ->
            if (segment.id > 0L && index < insertedSegmentIds.size) {
                segment.id to insertedSegmentIds[index]
            } else {
                null
            }
        }.toMap()

        if (passengers.isNotEmpty()) {
            insertPassengers(
                passengers.map { passenger ->
                    val mappedSegmentId = passenger.segmentId?.let { oldToNewSegmentId[it] }
                    passenger.copy(
                        id = 0L,
                        orderId = orderId,
                        segmentId = mappedSegmentId,
                    )
                }
            )
        }

        return orderId
    }
}
