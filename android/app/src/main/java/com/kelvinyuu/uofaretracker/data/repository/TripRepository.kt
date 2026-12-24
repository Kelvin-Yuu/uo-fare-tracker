package com.kelvinyuu.uofaretracker.data.repository

import com.kelvinyuu.uofaretracker.core.database.dao.BookingDao
import com.kelvinyuu.uofaretracker.core.database.dao.FeedSourceDao
import com.kelvinyuu.uofaretracker.core.database.dao.WatchedRouteDao
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.CheckInReminderCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.TripAnalyticsCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.TripAnalyticsRecord
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.TripAnalyticsSummary
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.parser.BackupImportResult
import com.kelvinyuu.uofaretracker.core.parser.BackupJsonSerializer
import com.kelvinyuu.uofaretracker.core.parser.BookingConfirmationTextParser
import com.kelvinyuu.uofaretracker.core.parser.ParsedBookingDraft
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Manages booked HK Express trips ([BookingOrderWithDetails]), schedules/cancels T-48h & T-24h
 * check-in reminders via [ExactAlarmScheduler], computes annual spend/destination analytics in
 * the user's primary currency, and handles personal JSON backup/restore.
 */
@Singleton
class TripRepository @Inject constructor(
    private val bookingDao: BookingDao,
    private val feedSourceDao: FeedSourceDao,
    private val watchedRouteDao: WatchedRouteDao,
    private val airportRepository: AirportRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
    private val exactAlarmScheduler: ExactAlarmScheduler,
    private val backupJsonSerializer: BackupJsonSerializer,
    private val bookingConfirmationTextParser: BookingConfirmationTextParser,
) {
    fun observeAllTrips(): Flow<List<BookingOrderWithDetails>> =
        bookingDao.observeAllOrdersWithDetails()

    fun observeActiveTrips(): Flow<List<BookingOrderWithDetails>> =
        bookingDao.observeActiveOrdersWithDetails()

    fun observeTrip(orderId: Long): Flow<BookingOrderWithDetails?> =
        bookingDao.observeOrderWithDetails(orderId)

    suspend fun getTrip(orderId: Long): BookingOrderWithDetails? =
        bookingDao.getOrderWithDetails(orderId)

    suspend fun getTripByPnr(pnr: String): BookingOrderWithDetails? =
        bookingDao.getOrderByPnr(pnr.trim().uppercase(Locale.US))

    fun parseConfirmationText(rawText: String): ParsedBookingDraft =
        bookingConfirmationTextParser.parse(rawText)

    /**
     * Atomically creates or updates a multi-segment, multi-passenger booking order,
     * enriches HKG terminal hints & timezones from [AirportRepository], and schedules
     * T-48h / T-24h check-in reminders.
     */
    suspend fun saveTrip(
        order: BookingOrderEntity,
        segments: List<FlightSegmentEntity>,
        passengers: List<PassengerAllowanceEntity>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        // Cancel previous segment alarms before replacing segments on edit
        if (order.id > 0L) {
            bookingDao.getSegmentsForOrder(order.id).forEach { oldSeg ->
                exactAlarmScheduler.cancelTripCheckInReminders(oldSeg.id)
            }
        }

        val iatas = segments.flatMap { listOf(it.originIata, it.destinationIata) }
        val airportMap = airportRepository.getByIatas(iatas)

        val normalizedOrder = order.copy(
            pnr = order.pnr.trim().uppercase(Locale.US),
            createdAtEpochMs = if (order.createdAtEpochMs > 0L) order.createdAtEpochMs else nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
        )

        val enrichedSegments = segments.mapIndexed { idx, seg ->
            val origin = seg.originIata.trim().uppercase(Locale.US)
            val dest = seg.destinationIata.trim().uppercase(Locale.US)
            val originAirport = airportMap[origin]
            val destAirport = airportMap[dest]
            val terminal = seg.departureTerminal?.takeIf { it.isNotBlank() }
                ?: originAirport?.departureTerminalHint?.takeIf { it.isNotBlank() }
                ?: if (origin == "HKG") CheckInReminderCalculator.HKG_TERMINAL_GUIDANCE_ZH else null
            seg.copy(
                segmentIndex = idx,
                flightNumber = seg.flightNumber.trim().uppercase(Locale.US),
                originIata = origin,
                destinationIata = dest,
                originTimezone = originAirport?.timezone ?: seg.originTimezone,
                destinationTimezone = destAirport?.timezone ?: seg.destinationTimezone,
                departureTerminal = terminal,
            )
        }

        val savedOrderId = bookingDao.saveOrderWithDetails(
            order = normalizedOrder,
            segments = enrichedSegments,
            passengers = passengers,
        )

        if (!normalizedOrder.isCancelled) {
            val savedDetails = bookingDao.getOrderWithDetails(savedOrderId)
            if (savedDetails != null) {
                scheduleRemindersForOrder(savedDetails, nowEpochMs)
            }
        }

        return savedOrderId
    }

    suspend fun deleteTrip(orderId: Long) {
        bookingDao.getSegmentsForOrder(orderId).forEach { segment ->
            exactAlarmScheduler.cancelTripCheckInReminders(segment.id)
        }
        bookingDao.deleteOrderById(orderId)
    }

    suspend fun setOrderCancelled(
        orderId: Long,
        cancelled: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        bookingDao.setOrderCancelled(orderId, cancelled, nowEpochMs)
        val details = bookingDao.getOrderWithDetails(orderId) ?: return
        if (cancelled) {
            details.segments.forEach { seg ->
                exactAlarmScheduler.cancelTripCheckInReminders(seg.id)
                bookingDao.updateSegmentReminderFlags(seg.id, scheduled48h = false, scheduled24h = false)
            }
        } else {
            scheduleRemindersForOrder(details, nowEpochMs)
        }
    }

    suspend fun setCalendarSynced(
        orderId: Long,
        synced: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        bookingDao.setCalendarSynced(orderId, synced, nowEpochMs)
    }

    suspend fun rescheduleAllUpcomingTripReminders(
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Int {
        val upcomingSegments = bookingDao.getUpcomingSegmentsForReminders(nowEpochMs)
        if (upcomingSegments.isEmpty()) return 0

        val orderCache = mutableMapOf<Long, BookingOrderWithDetails?>()
        var rescheduledSegments = 0
        for (segment in upcomingSegments) {
            val details = orderCache.getOrPut(segment.orderId) {
                bookingDao.getOrderWithDetails(segment.orderId)
            } ?: continue
            if (details.order.isCancelled) continue

            val scheduledTimes = scheduleReminderForSegment(
                order = details.order,
                segment = segment,
                passengers = details.passengers,
                nowEpochMs = nowEpochMs,
            )
            if (scheduledTimes.isNotEmpty()) {
                rescheduledSegments++
            }
        }
        return rescheduledSegments
    }

    /**
     * Reactive analytics summary for [year] (or `year == 0` for all-time totals),
     * automatically recalculating when bookings, primary currency, or FX rates change.
     */
    fun observeAnnualAnalytics(year: Int): Flow<TripAnalyticsSummary> = combine(
        bookingDao.observeActiveOrdersWithDetails(),
        userPreferencesStore.preferencesFlow,
        exchangeRateRepository.observeEffectiveRates(),
    ) { orders, prefs, rates ->
        buildAnalyticsSummary(
            year = year,
            activeOrders = orders,
            primaryCurrency = prefs.primaryCurrency,
            rates = rates,
        )
    }

    suspend fun computeAnnualAnalytics(year: Int): TripAnalyticsSummary {
        val activeOrders = bookingDao.getAllOrdersWithDetails().filterNot { it.order.isCancelled }
        val prefs = userPreferencesStore.getSnapshot()
        val rates = exchangeRateRepository.getEffectiveRates()
        return buildAnalyticsSummary(
            year = year,
            activeOrders = activeOrders,
            primaryCurrency = prefs.primaryCurrency,
            rates = rates,
        )
    }

    suspend fun exportBackupJson(exportedAtEpochMs: Long = System.currentTimeMillis()): String {
        val allDetails = bookingDao.getAllOrdersWithDetails()
        val orders = allDetails.map { it.order }
        val segments = allDetails.flatMap { it.segments }
        val passengers = allDetails.flatMap { it.passengers }
        val feedSources = feedSourceDao.getAll()
        val watchedRoutes = watchedRouteDao.getAllRoutes()

        return backupJsonSerializer.export(
            orders = orders,
            segments = segments,
            passengers = passengers,
            feedSources = feedSources,
            watchedRoutes = watchedRoutes,
            exportedAtEpochMs = exportedAtEpochMs,
        )
    }

    suspend fun importBackupJson(
        rawJson: String,
        replaceExisting: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): BackupImportResult {
        val parsed = backupJsonSerializer.import(rawJson)
        if (parsed !is BackupImportResult.Success) {
            return parsed
        }
        val payload = parsed.payload

        if (replaceExisting) {
            bookingDao.getAllOrdersWithDetails().forEach { details ->
                details.segments.forEach { seg ->
                    exactAlarmScheduler.cancelTripCheckInReminders(seg.id)
                }
            }
            bookingDao.deleteAllOrders()
            feedSourceDao.deleteAll()
            watchedRouteDao.deleteAllRoutes()
        }

        val segmentsByOldOrderId = payload.segments.groupBy { it.orderId }
        val passengersByOldOrderId = payload.passengers.groupBy { it.orderId }

        for (order in payload.orders) {
            val childSegments = segmentsByOldOrderId[order.id].orEmpty()
            val childPassengers = passengersByOldOrderId[order.id].orEmpty()
            saveTrip(
                order = order.copy(id = 0L),
                segments = childSegments,
                passengers = childPassengers,
                nowEpochMs = nowEpochMs,
            )
        }

        if (payload.feedSources.isNotEmpty()) {
            val existingUrls = feedSourceDao.getAll().map { it.url.trim().lowercase(Locale.US) }.toSet()
            val sourcesToInsert = payload.feedSources
                .filter { replaceExisting || it.url.trim().lowercase(Locale.US) !in existingUrls }
                .map { it.copy(id = 0L) }
            if (sourcesToInsert.isNotEmpty()) {
                feedSourceDao.insertAll(sourcesToInsert)
            }
        }

        if (payload.watchedRoutes.isNotEmpty()) {
            watchedRouteDao.upsertRoutes(payload.watchedRoutes.map { it.copy(id = 0L) })
        }

        return parsed
    }

    private suspend fun scheduleRemindersForOrder(
        details: BookingOrderWithDetails,
        nowEpochMs: Long,
    ) {
        for (segment in details.segments) {
            if (!segment.checkInReminderEnabled) {
                exactAlarmScheduler.cancelTripCheckInReminders(segment.id)
                bookingDao.updateSegmentReminderFlags(segment.id, scheduled48h = false, scheduled24h = false)
                continue
            }
            scheduleReminderForSegment(
                order = details.order,
                segment = segment,
                passengers = details.passengers,
                nowEpochMs = nowEpochMs,
            )
        }
    }

    private suspend fun scheduleReminderForSegment(
        order: BookingOrderEntity,
        segment: FlightSegmentEntity,
        passengers: List<PassengerAllowanceEntity>,
        nowEpochMs: Long,
    ): List<Long> {
        val originAirport = airportRepository.getByIata(segment.originIata)
        val timeline = CheckInReminderCalculator.calculate(
            originIata = segment.originIata,
            departureEpochMs = segment.departureEpochMs,
            supportsOnlineCheckInOverride = originAirport?.supportsOnlineCheckIn,
        )
        val relevantPassengers = passengers.filter { it.segmentId == null || it.segmentId == segment.id }
        val baggageWarning = relevantPassengers
            .firstOrNull { !it.hasCabinBag }
            ?.fareTier
            ?.baggageWarningZh
            ?: relevantPassengers.firstOrNull()?.fareTier?.baggageWarningZh

        val scheduledTimes = exactAlarmScheduler.scheduleTripCheckInReminders(
            segmentId = segment.id,
            orderId = order.id,
            pnr = order.pnr,
            flightNumber = segment.flightNumber,
            originIata = segment.originIata,
            destinationIata = segment.destinationIata,
            departureEpochMillis = segment.departureEpochMs,
            supportsOnlineCheckIn = timeline.supportsOnlineCheckIn,
            terminalHint = segment.departureTerminal ?: timeline.terminalGuidanceZh,
            baggageWarning = baggageWarning,
            nowEpochMillis = nowEpochMs,
        )

        val scheduled48h = timeline.supportsOnlineCheckIn &&
            timeline.onlineCheckInOpenEpochMs != null &&
            scheduledTimes.any { it == timeline.onlineCheckInOpenEpochMs }
        val scheduled24h = scheduledTimes.any { it == timeline.baggageAndTerminalCheckEpochMs }

        bookingDao.updateSegmentReminderFlags(
            segmentId = segment.id,
            scheduled48h = scheduled48h,
            scheduled24h = scheduled24h,
        )
        return scheduledTimes
    }

    internal fun buildAnalyticsSummary(
        year: Int,
        activeOrders: List<BookingOrderWithDetails>,
        primaryCurrency: CurrencyCode,
        rates: Map<CurrencyCode, Double>,
    ): TripAnalyticsSummary {
        val records = activeOrders.map { details ->
            TripAnalyticsRecord(
                totalPaidMinor = details.order.totalPaidMinor,
                currencyCode = details.order.currencyCode,
                isCancelled = details.order.isCancelled,
                segmentDeparturesEpochMs = details.segments.map { it.departureEpochMs },
                segmentDestinationIatas = details.segments.map { it.destinationIata },
            )
        }
        return TripAnalyticsCalculator.summarize(
            records = records,
            year = year,
            primaryCurrency = primaryCurrency,
            rates = rates,
        )
    }
}
