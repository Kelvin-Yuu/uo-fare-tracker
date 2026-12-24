package com.kelvinyuu.uofaretracker.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.TripAnalyticsSummary
import com.kelvinyuu.uofaretracker.core.parser.ParsedBookingDraft
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.AirportRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TripsTab(val labelZh: String) {
    UPCOMING("即将出发"),
    ALL_HISTORY("全部/历史"),
}

data class TripsUiState(
    val selectedTab: TripsTab = TripsTab.UPCOMING,
    val upcomingTrips: List<BookingOrderWithDetails> = emptyList(),
    val allTrips: List<BookingOrderWithDetails> = emptyList(),
    val airports: List<AirportEntity> = emptyList(),
    val airportMap: Map<String, AirportEntity> = emptyMap(),
    val primaryCurrency: CurrencyCode = CurrencyCode.CNY,
    val ratesPerHkd: Map<CurrencyCode, Double> = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
    val selectedAnalyticsYear: Int = currentHktYear(),
    val availableAnalyticsYears: List<Int> = listOf(0, currentHktYear()),
    val analyticsSummary: TripAnalyticsSummary = TripAnalyticsSummary(
        year = currentHktYear(),
        totalOrders = 0,
        totalSegments = 0,
        totalSpendPrimaryCurrency = 0.0,
        avgSegmentCostPrimaryCurrency = 0.0,
        visitedAirports = emptyMap(),
        primaryCurrency = CurrencyCode.CNY,
    ),
)

private data class TripsAuxState(
    val selectedTab: TripsTab,
    val selectedAnalyticsYear: Int,
    val analyticsSummary: TripAnalyticsSummary,
)

private fun currentHktYear(): Int = LocalDate.now(ZoneId.of("Asia/Hong_Kong")).year

@HiltViewModel
class TripsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val airportRepository: AirportRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(TripsTab.UPCOMING)
    private val analyticsYearFlow = MutableStateFlow(currentHktYear())

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val analyticsSummaryFlow = analyticsYearFlow.flatMapLatest { year ->
        tripRepository.observeAnnualAnalytics(year)
    }

    private val auxStateFlow = combine(
        selectedTabFlow,
        analyticsYearFlow,
        analyticsSummaryFlow,
    ) { tab, year, summary ->
        TripsAuxState(
            selectedTab = tab,
            selectedAnalyticsYear = year,
            analyticsSummary = summary,
        )
    }

    val uiState: StateFlow<TripsUiState> = combine(
        tripRepository.observeAllTrips(),
        airportRepository.observeAirports(),
        exchangeRateRepository.observeEffectiveRates(),
        userPreferencesStore.preferencesFlow,
        auxStateFlow,
    ) { allOrders, airports, rates, prefs, aux ->
        val nowMs = System.currentTimeMillis()
        val upcoming = allOrders
            .filter { !it.order.isCancelled && it.isUpcoming(nowMs) }
            .sortedBy { it.firstDepartureEpochMs ?: Long.MAX_VALUE }

        val sortedAll = allOrders.sortedByDescending {
            it.firstDepartureEpochMs ?: it.order.createdAtEpochMs
        }

        val currentYear = currentHktYear()
        val yearsFromTrips = allOrders
            .flatMap { it.segments }
            .map { seg ->
                Instant.ofEpochMilli(seg.departureEpochMs).atZone(HKT_ZONE).year
            }
        val availableYears = buildList {
            add(0) // 0 represents all-time
            val distinctYears = (yearsFromTrips + listOf(currentYear, currentYear - 1))
                .distinct()
                .sortedDescending()
            addAll(distinctYears)
        }

        TripsUiState(
            selectedTab = aux.selectedTab,
            upcomingTrips = upcoming,
            allTrips = sortedAll,
            airports = airports,
            airportMap = airports.associateBy { it.iata },
            primaryCurrency = prefs.primaryCurrency,
            ratesPerHkd = rates,
            selectedAnalyticsYear = aux.selectedAnalyticsYear,
            availableAnalyticsYears = availableYears,
            analyticsSummary = aux.analyticsSummary,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TripsUiState(),
    )

    init {
        viewModelScope.launch {
            runCatching { airportRepository.ensureSeeded() }
            runCatching { exchangeRateRepository.refreshIfStale() }
        }
    }

    fun selectTab(tab: TripsTab) {
        selectedTabFlow.value = tab
    }

    fun setPrimaryCurrency(currency: CurrencyCode) {
        viewModelScope.launch {
            userPreferencesStore.setPrimaryCurrency(currency)
        }
    }

    fun selectAnalyticsYear(year: Int) {
        analyticsYearFlow.value = year
    }

    fun parseConfirmationText(rawText: String): ParsedBookingDraft {
        return tripRepository.parseConfirmationText(rawText)
    }

    fun saveTrip(
        order: BookingOrderEntity,
        segments: List<FlightSegmentEntity>,
        passengers: List<PassengerAllowanceEntity>,
    ) {
        viewModelScope.launch {
            try {
                val isEdit = order.id > 0L
                tripRepository.saveTrip(
                    order = order,
                    segments = segments,
                    passengers = passengers,
                )
                _snackbarMessages.tryEmit(
                    if (isEdit) "行程已更新，值机提醒已同步刷新" else "行程已保存，已自动设置值机与行李提醒",
                )
            } catch (e: Exception) {
                _snackbarMessages.tryEmit("保存行程失败：${e.localizedMessage ?: "请检查填写内容"}")
            }
        }
    }

    fun toggleOrderCheckInReminder(
        details: BookingOrderWithDetails,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            val updatedSegments = details.sortedSegments.map { segment ->
                segment.copy(checkInReminderEnabled = enabled)
            }
            tripRepository.saveTrip(
                order = details.order,
                segments = updatedSegments,
                passengers = details.passengers,
            )
            _snackbarMessages.tryEmit(
                if (enabled) "已开启 T-48h 值机与 T-24h 行李提醒" else "已关闭该行程的值机提醒",
            )
        }
    }

    fun markCalendarSynced(orderId: Long) {
        viewModelScope.launch {
            tripRepository.setCalendarSynced(orderId, synced = true)
        }
    }

    fun deleteTrip(orderId: Long) {
        viewModelScope.launch {
            tripRepository.deleteTrip(orderId)
            _snackbarMessages.tryEmit("已删除行程并取消关联提醒")
        }
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    companion object {
        val HKT_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
        const val MANAGE_BOOKING_URL = "https://mybooking.hkexpress.com/en-HK/manage-my-booking/my-trips"
        const val FLIGHT_STATUS_URL = "https://mybooking.hkexpress.com/en-HK/flight-status"
    }
}
