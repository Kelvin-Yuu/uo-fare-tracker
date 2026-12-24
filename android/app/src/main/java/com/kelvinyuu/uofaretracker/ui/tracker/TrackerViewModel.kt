package com.kelvinyuu.uofaretracker.ui.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccCostBreakdown
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccFeePreset
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccTotalCostCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.TierCostComparison
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.AirportRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
import com.kelvinyuu.uofaretracker.data.repository.FareWatchRepository
import com.kelvinyuu.uofaretracker.data.repository.WatchedRouteWithSnapshots
import com.kelvinyuu.uofaretracker.ui.common.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TrackerTabMode {
    WATCHLIST,
    CALCULATOR,
}

private data class WatchControlState(
    val activeTab: TrackerTabMode = TrackerTabMode.WATCHLIST,
    val isCheckingPrices: Boolean = false,
    val checkingRouteId: Long? = null,
)

private data class CalculatorDraft(
    val originIata: String = DEFAULT_ORIGIN_IATA,
    val destinationIata: String = DEFAULT_DESTINATION_IATA,
    val isRoundTrip: Boolean = true,
    val baseFareInput: String = DEFAULT_BASE_FARE_INPUT,
    val inputCurrency: CurrencyCode = CurrencyCode.HKD,
    val selectedTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val extraCheckedBagKg: Int = 0,
    val includeSeatSelection: Boolean = false,
    val hkDepartureTaxInput: String = DEFAULT_HK_DEP_TAX_STR,
    val hkSecurityAndConstructionFeeInput: String = DEFAULT_HK_SEC_FEE_STR,
    val destinationTaxInput: String = DEFAULT_DEST_TAX_STR,
    val extraBag20KgInput: String = DEFAULT_BAG_20_STR,
    val extraBag32KgInput: String = DEFAULT_BAG_32_STR,
    val seatFeeInput: String = DEFAULT_SEAT_FEE_STR,
    val liteUpgradeInput: String = DEFAULT_LITE_UPGRADE_STR,
    val essentialUpgradeInput: String = DEFAULT_ESSENTIAL_UPGRADE_STR,
    val maxUpgradeInput: String = DEFAULT_MAX_UPGRADE_STR,
    val hasManualTaxOverride: Boolean = false,
    val isFeeEditorExpanded: Boolean = false,
) {
    companion object {
        const val DEFAULT_ORIGIN_IATA = "HKG"
        const val DEFAULT_DESTINATION_IATA = "NRT"
        const val DEFAULT_BASE_FARE_INPUT = "188"
        const val DEFAULT_HK_DEP_TAX_STR = "120"
        const val DEFAULT_HK_SEC_FEE_STR = "155"
        const val DEFAULT_DEST_TAX_STR = "180"
        const val DEFAULT_BAG_20_STR = "290"
        const val DEFAULT_BAG_32_STR = "380"
        const val DEFAULT_SEAT_FEE_STR = "60"
        const val DEFAULT_LITE_UPGRADE_STR = "60"
        const val DEFAULT_ESSENTIAL_UPGRADE_STR = "190"
        const val DEFAULT_MAX_UPGRADE_STR = "360"
    }
}

data class TrackerUiState(
    val airports: List<AirportEntity> = emptyList(),
    val originIata: String = CalculatorDraft.DEFAULT_ORIGIN_IATA,
    val destinationIata: String = CalculatorDraft.DEFAULT_DESTINATION_IATA,
    val isRoundTrip: Boolean = true,
    val baseFareInput: String = CalculatorDraft.DEFAULT_BASE_FARE_INPUT,
    val inputCurrency: CurrencyCode = CurrencyCode.HKD,
    val selectedTier: UoFareTier = UoFareTier.ULTRA_LITE,
    val extraCheckedBagKg: Int = 0,
    val includeSeatSelection: Boolean = false,
    val hkDepartureTaxInput: String = CalculatorDraft.DEFAULT_HK_DEP_TAX_STR,
    val hkSecurityAndConstructionFeeInput: String = CalculatorDraft.DEFAULT_HK_SEC_FEE_STR,
    val destinationTaxInput: String = CalculatorDraft.DEFAULT_DEST_TAX_STR,
    val extraBag20KgInput: String = CalculatorDraft.DEFAULT_BAG_20_STR,
    val extraBag32KgInput: String = CalculatorDraft.DEFAULT_BAG_32_STR,
    val seatFeeInput: String = CalculatorDraft.DEFAULT_SEAT_FEE_STR,
    val liteUpgradeInput: String = CalculatorDraft.DEFAULT_LITE_UPGRADE_STR,
    val essentialUpgradeInput: String = CalculatorDraft.DEFAULT_ESSENTIAL_UPGRADE_STR,
    val maxUpgradeInput: String = CalculatorDraft.DEFAULT_MAX_UPGRADE_STR,
    val isFeeEditorExpanded: Boolean = false,
    val primaryCurrency: CurrencyCode = CurrencyCode.CNY,
    val ratesSnapshot: ExchangeRatesSnapshot = ExchangeRatesSnapshot(
        ratesPerHkd = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
        updatedAtEpochMs = 0L,
        sourceLabel = ExchangeRateRepository.SOURCE_FALLBACK,
        isManualOverride = false,
    ),
    val breakdown: LccCostBreakdown = LccTotalCostCalculator.calculate(
        baseFareHkd = 188.0,
        tripSegments = 2,
    ),
    val watchedRoutes: List<WatchedRouteWithSnapshots> = emptyList(),
    val isCheckingPrices: Boolean = false,
    val checkingRouteId: Long? = null,
    val activeTab: TrackerTabMode = TrackerTabMode.WATCHLIST,
    val hasDemoRoutes: Boolean = false,
) {
    val originAirport: AirportEntity?
        get() = airports.firstOrNull { it.iata.equals(originIata, ignoreCase = true) }

    val destinationAirport: AirportEntity?
        get() = airports.firstOrNull { it.iata.equals(destinationIata, ignoreCase = true) }

    val tripSegments: Int
        get() = if (isRoundTrip) 2 else 1

    val effectiveCheckedBagKg: Int
        get() = selectedTier.checkedBagKg + extraCheckedBagKg
}

@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val airportRepository: AirportRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
    private val fareWatchRepository: FareWatchRepository,
) : ViewModel() {

    private val draftFlow = MutableStateFlow(CalculatorDraft())
    private val watchControlFlow = MutableStateFlow(WatchControlState())

    private val _messages = Channel<UiText>(Channel.BUFFERED)
    val messages: Flow<UiText> = _messages.receiveAsFlow()

    val uiState: StateFlow<TrackerUiState> = combine(
        combine(draftFlow, watchControlFlow, ::Pair),
        airportRepository.observeAirports(),
        exchangeRateRepository.observeRatesSnapshot(),
        userPreferencesStore.preferencesFlow,
        fareWatchRepository.observeWatchedRoutesWithSnapshots(),
    ) { (draft, watchControl), airports, ratesSnapshot, prefs, watchedRoutes ->
        buildUiState(
            draft = draft,
            watchControl = watchControl,
            airports = airports,
            ratesSnapshot = ratesSnapshot,
            primaryCurrency = prefs.primaryCurrency,
            watchedRoutes = watchedRoutes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackerUiState(),
    )

    init {
        viewModelScope.launch {
            runCatching { airportRepository.ensureSeeded() }
        }
        viewModelScope.launch {
            runCatching { exchangeRateRepository.refreshIfStale() }
        }
    }

    fun selectOrigin(iata: String) {
        val normalized = iata.trim().uppercase()
        if (normalized.isEmpty()) return
        draftFlow.update { current ->
            val nextDest = if (normalized == current.destinationIata) {
                current.originIata
            } else {
                current.destinationIata
            }
            current.copy(
                originIata = normalized,
                destinationIata = nextDest,
            ).withSmartDefaultTaxesIfNotManual()
        }
    }

    fun selectDestination(iata: String) {
        val normalized = iata.trim().uppercase()
        if (normalized.isEmpty()) return
        draftFlow.update { current ->
            val nextOrigin = if (normalized == current.originIata) {
                current.destinationIata
            } else {
                current.originIata
            }
            current.copy(
                originIata = nextOrigin,
                destinationIata = normalized,
            ).withSmartDefaultTaxesIfNotManual()
        }
    }

    fun swapRoute() {
        draftFlow.update { current ->
            current.copy(
                originIata = current.destinationIata,
                destinationIata = current.originIata,
            ).withSmartDefaultTaxesIfNotManual()
        }
    }

    fun setRoundTrip(roundTrip: Boolean) {
        draftFlow.update { current ->
            if (current.isRoundTrip == roundTrip) return@update current
            current.copy(isRoundTrip = roundTrip).withSmartDefaultTaxesIfNotManual()
        }
    }

    fun updateBaseFareInput(raw: String) {
        val sanitized = sanitizeDecimalInput(raw)
        draftFlow.update { it.copy(baseFareInput = sanitized) }
    }

    fun selectInputCurrency(currency: CurrencyCode) {
        draftFlow.update { it.copy(inputCurrency = currency) }
    }

    fun setPrimaryCurrency(currency: CurrencyCode) {
        viewModelScope.launch {
            userPreferencesStore.setPrimaryCurrency(currency)
        }
    }

    fun selectTier(tier: UoFareTier) {
        draftFlow.update { it.copy(selectedTier = tier) }
    }

    fun applyComparisonTier(comparison: TierCostComparison) {
        val normalizedExtraKg = when {
            comparison.extraCheckedBagNeededKg <= 0 -> 0
            comparison.extraCheckedBagNeededKg <= 20 -> 20
            else -> 32
        }
        draftFlow.update {
            it.copy(
                selectedTier = comparison.tier,
                extraCheckedBagKg = normalizedExtraKg,
            )
        }
    }

    fun selectExtraCheckedBagKg(kg: Int) {
        draftFlow.update { it.copy(extraCheckedBagKg = kg.coerceAtLeast(0)) }
    }

    fun setIncludeSeatSelection(include: Boolean) {
        draftFlow.update { it.copy(includeSeatSelection = include) }
    }

    fun toggleFeeEditorExpanded() {
        draftFlow.update { it.copy(isFeeEditorExpanded = !it.isFeeEditorExpanded) }
    }

    fun updateHkDepartureTaxInput(raw: String) {
        draftFlow.update {
            it.copy(
                hkDepartureTaxInput = sanitizeDecimalInput(raw),
                hasManualTaxOverride = true,
            )
        }
    }

    fun updateHkSecurityFeeInput(raw: String) {
        draftFlow.update {
            it.copy(
                hkSecurityAndConstructionFeeInput = sanitizeDecimalInput(raw),
                hasManualTaxOverride = true,
            )
        }
    }

    fun updateDestinationTaxInput(raw: String) {
        draftFlow.update {
            it.copy(
                destinationTaxInput = sanitizeDecimalInput(raw),
                hasManualTaxOverride = true,
            )
        }
    }

    fun updateExtraBag20KgInput(raw: String) {
        draftFlow.update { it.copy(extraBag20KgInput = sanitizeDecimalInput(raw)) }
    }

    fun updateExtraBag32KgInput(raw: String) {
        draftFlow.update { it.copy(extraBag32KgInput = sanitizeDecimalInput(raw)) }
    }

    fun updateSeatFeeInput(raw: String) {
        draftFlow.update { it.copy(seatFeeInput = sanitizeDecimalInput(raw)) }
    }

    fun updateLiteUpgradeInput(raw: String) {
        draftFlow.update { it.copy(liteUpgradeInput = sanitizeDecimalInput(raw)) }
    }

    fun updateEssentialUpgradeInput(raw: String) {
        draftFlow.update { it.copy(essentialUpgradeInput = sanitizeDecimalInput(raw)) }
    }

    fun updateMaxUpgradeInput(raw: String) {
        draftFlow.update { it.copy(maxUpgradeInput = sanitizeDecimalInput(raw)) }
    }

    fun selectTab(tab: TrackerTabMode) {
        watchControlFlow.update { it.copy(activeTab = tab) }
    }

    fun saveWatchedRoute(route: WatchedRouteEntity) {
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.saveRoute(route)
            }.onSuccess {
                _messages.send(UiText.StringResource(R.string.watch_msg_route_saved))
            }.onFailure { error ->
                _messages.send(
                    UiText.StringResource(
                        R.string.watch_msg_check_failed,
                        error.message ?: "",
                    ),
                )
            }
        }
    }

    fun deleteWatchedRoute(routeId: Long) {
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.deleteRoute(routeId)
            }.onSuccess {
                _messages.send(UiText.StringResource(R.string.watch_msg_route_deleted))
            }
        }
    }

    fun setRouteEnabled(routeId: Long, enabled: Boolean) {
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.setRouteEnabled(routeId, enabled)
            }.onSuccess {
                _messages.send(
                    UiText.StringResource(
                        if (enabled) R.string.watch_msg_route_enabled else R.string.watch_msg_route_paused,
                    ),
                )
            }
        }
    }

    fun checkRouteNow(routeId: Long) {
        if (watchControlFlow.value.isCheckingPrices) return
        viewModelScope.launch {
            watchControlFlow.update {
                it.copy(isCheckingPrices = true, checkingRouteId = routeId)
            }
            try {
                val result = fareWatchRepository.checkRouteNow(routeId)
                when {
                    result.quotaLimited -> {
                        _messages.send(UiText.StringResource(R.string.watch_msg_check_quota))
                    }
                    result.succeeded -> {
                        val state = uiState.value
                        val primary = state.primaryCurrency
                        val priceHkd = result.priceHkd ?: 0.0
                        val converted = ExchangeRateConverter.convert(
                            amount = priceHkd,
                            from = CurrencyCode.HKD,
                            to = primary,
                            rates = state.ratesSnapshot.ratesPerHkd,
                        )
                        val formattedPrice = primary.format(converted, decimals = 0)
                        _messages.send(
                            UiText.StringResource(
                                R.string.watch_msg_check_success,
                                result.providerUsed,
                                formattedPrice,
                            ),
                        )
                    }
                    else -> {
                        _messages.send(
                            UiText.StringResource(
                                R.string.watch_msg_check_failed,
                                result.errorMessage ?: "",
                            ),
                        )
                    }
                }
            } finally {
                watchControlFlow.update {
                    it.copy(isCheckingPrices = false, checkingRouteId = null)
                }
            }
        }
    }

    fun checkAllEnabledRoutes() {
        if (watchControlFlow.value.isCheckingPrices) return
        viewModelScope.launch {
            watchControlFlow.update {
                it.copy(isCheckingPrices = true, checkingRouteId = null)
            }
            try {
                val summary = fareWatchRepository.checkAllEnabledRoutes()
                _messages.send(
                    UiText.StringResource(
                        R.string.watch_msg_batch_done,
                        summary.succeeded,
                        summary.totalChecked,
                        summary.alertsSent,
                    ),
                )
            } catch (e: Exception) {
                _messages.send(
                    UiText.StringResource(
                        R.string.watch_msg_check_failed,
                        e.message ?: "",
                    ),
                )
            } finally {
                watchControlFlow.update {
                    it.copy(isCheckingPrices = false, checkingRouteId = null)
                }
            }
        }
    }

    fun recordManualSnapshot(
        routeId: Long,
        priceMajor: Double,
        currency: CurrencyCode,
        platform: OtaPlatform,
        fareTier: UoFareTier,
        flightNumber: String?,
        note: String?,
    ) {
        if (!priceMajor.isFinite() || priceMajor <= 0.0) {
            viewModelScope.launch {
                _messages.send(UiText.StringResource(R.string.watch_msg_invalid_price))
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.recordManualSnapshot(
                    routeId = routeId,
                    priceMajor = priceMajor,
                    currency = currency,
                    platform = platform,
                    fareTier = fareTier,
                    flightNumber = FarePriceAnalyzer.normalizeFlightNumber(flightNumber),
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                )
            }.onSuccess {
                _messages.send(UiText.StringResource(R.string.watch_msg_manual_recorded))
            }.onFailure { error ->
                _messages.send(
                    UiText.StringResource(
                        R.string.watch_msg_check_failed,
                        error.message ?: "",
                    ),
                )
            }
        }
    }

    fun seedDemoRoutes() {
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.seedDemoRoutes()
            }.onSuccess {
                _messages.send(UiText.StringResource(R.string.watch_msg_demo_seeded))
            }
        }
    }

    fun clearDemoRoutes() {
        viewModelScope.launch {
            runCatching {
                fareWatchRepository.clearDemoRoutes()
            }.onSuccess {
                _messages.send(UiText.StringResource(R.string.watch_msg_demo_cleared))
            }
        }
    }

    fun loadRouteIntoCalculator(item: WatchedRouteWithSnapshots) {
        val route = item.route
        val legs = FarePriceAnalyzer.parseLegs(route.legsJson)
        val rawOrigin = if (route.tripType == WatchTripType.MULTI_CITY && legs.isNotEmpty()) {
            legs.first().originIata
        } else {
            route.originIata
        }
        val rawDest = if (route.tripType == WatchTripType.MULTI_CITY && legs.isNotEmpty()) {
            legs.first().destinationIata
        } else {
            route.destinationIata
        }
        val origin = AirportGroupCatalog.expandToIatas(rawOrigin).firstOrNull() ?: rawOrigin
        val dest = AirportGroupCatalog.expandToIatas(rawDest).firstOrNull() ?: rawDest
        val isRoundTrip = route.tripType != WatchTripType.ONE_WAY
        val segments = if (isRoundTrip) 2 else 1
        val latestHkd = item.summary.latestPriceHkd

        draftFlow.update { current ->
            val updatedBaseFare = if (latestHkd != null && latestHkd > 0.0) {
                (latestHkd / segments).roundToInt().coerceAtLeast(1).toString()
            } else {
                current.baseFareInput
            }
            val updatedInputCurrency = if (latestHkd != null && latestHkd > 0.0) {
                CurrencyCode.HKD
            } else {
                current.inputCurrency
            }
            current.copy(
                originIata = origin,
                destinationIata = dest,
                isRoundTrip = isRoundTrip,
                selectedTier = route.preferredTier,
                baseFareInput = updatedBaseFare,
                inputCurrency = updatedInputCurrency,
            ).withSmartDefaultTaxesIfNotManual()
        }
        watchControlFlow.update { it.copy(activeTab = TrackerTabMode.CALCULATOR) }
        viewModelScope.launch {
            _messages.send(UiText.StringResource(R.string.watch_msg_loaded_into_calc))
        }
    }

    fun resetFeePresetsToDefaults() {
        draftFlow.update { current ->
            current.copy(
                extraBag20KgInput = CalculatorDraft.DEFAULT_BAG_20_STR,
                extraBag32KgInput = CalculatorDraft.DEFAULT_BAG_32_STR,
                seatFeeInput = CalculatorDraft.DEFAULT_SEAT_FEE_STR,
                liteUpgradeInput = CalculatorDraft.DEFAULT_LITE_UPGRADE_STR,
                essentialUpgradeInput = CalculatorDraft.DEFAULT_ESSENTIAL_UPGRADE_STR,
                maxUpgradeInput = CalculatorDraft.DEFAULT_MAX_UPGRADE_STR,
                hasManualTaxOverride = false,
            ).withSmartDefaultTaxesIfNotManual()
        }
    }

    private fun CalculatorDraft.withSmartDefaultTaxesIfNotManual(): CalculatorDraft {
        if (hasManualTaxOverride) return this
        val departsHkg = isRoundTrip || originIata.equals("HKG", ignoreCase = true)
        val departsNonHkg = isRoundTrip || !originIata.equals("HKG", ignoreCase = true)
        return copy(
            hkDepartureTaxInput = if (departsHkg) CalculatorDraft.DEFAULT_HK_DEP_TAX_STR else "0",
            hkSecurityAndConstructionFeeInput = if (departsHkg) CalculatorDraft.DEFAULT_HK_SEC_FEE_STR else "0",
            destinationTaxInput = if (departsNonHkg) CalculatorDraft.DEFAULT_DEST_TAX_STR else "0",
        )
    }

    private fun buildUiState(
        draft: CalculatorDraft,
        watchControl: WatchControlState,
        airports: List<AirportEntity>,
        ratesSnapshot: ExchangeRatesSnapshot,
        primaryCurrency: CurrencyCode,
        watchedRoutes: List<WatchedRouteWithSnapshots>,
    ): TrackerUiState {
        val rawBaseFare = draft.baseFareInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val baseFareHkd = ExchangeRateConverter.convert(
            amount = rawBaseFare,
            from = draft.inputCurrency,
            to = CurrencyCode.HKD,
            rates = ratesSnapshot.ratesPerHkd,
        )

        val preset = LccFeePreset(
            ultraLiteUpgradeHkd = 0.0,
            liteUpgradeHkd = parseNonNegative(draft.liteUpgradeInput),
            essentialUpgradeHkd = parseNonNegative(draft.essentialUpgradeInput),
            maxUpgradeHkd = parseNonNegative(draft.maxUpgradeInput),
            extraBag20KgHkd = parseNonNegative(draft.extraBag20KgInput),
            extraBag32KgHkd = parseNonNegative(draft.extraBag32KgInput),
        )

        val seatFeePerSegmentHkd = if (draft.includeSeatSelection) {
            parseNonNegative(draft.seatFeeInput)
        } else {
            0.0
        }

        val breakdown = LccTotalCostCalculator.calculate(
            baseFareHkd = baseFareHkd,
            tripSegments = if (draft.isRoundTrip) 2 else 1,
            selectedTier = draft.selectedTier,
            extraCheckedBagKg = draft.extraCheckedBagKg,
            seatSelectionFeeHkd = seatFeePerSegmentHkd,
            hkDepartureTaxHkd = parseNonNegative(draft.hkDepartureTaxInput),
            hkSecurityAndConstructionFeeHkd = parseNonNegative(draft.hkSecurityAndConstructionFeeInput),
            destinationTaxHkd = parseNonNegative(draft.destinationTaxInput),
            rates = ratesSnapshot.ratesPerHkd,
            preset = preset,
        )

        val hasDemo = watchedRoutes.any { item ->
            item.route.providerPreference.equals(FareProviderOption.DEMO_MOCK.code, ignoreCase = true) ||
                item.snapshots.any { it.providerName.equals(FareProviderOption.DEMO_MOCK.code, ignoreCase = true) }
        }

        return TrackerUiState(
            airports = airports,
            originIata = draft.originIata,
            destinationIata = draft.destinationIata,
            isRoundTrip = draft.isRoundTrip,
            baseFareInput = draft.baseFareInput,
            inputCurrency = draft.inputCurrency,
            selectedTier = draft.selectedTier,
            extraCheckedBagKg = draft.extraCheckedBagKg,
            includeSeatSelection = draft.includeSeatSelection,
            hkDepartureTaxInput = draft.hkDepartureTaxInput,
            hkSecurityAndConstructionFeeInput = draft.hkSecurityAndConstructionFeeInput,
            destinationTaxInput = draft.destinationTaxInput,
            extraBag20KgInput = draft.extraBag20KgInput,
            extraBag32KgInput = draft.extraBag32KgInput,
            seatFeeInput = draft.seatFeeInput,
            liteUpgradeInput = draft.liteUpgradeInput,
            essentialUpgradeInput = draft.essentialUpgradeInput,
            maxUpgradeInput = draft.maxUpgradeInput,
            isFeeEditorExpanded = draft.isFeeEditorExpanded,
            primaryCurrency = primaryCurrency,
            ratesSnapshot = ratesSnapshot,
            breakdown = breakdown,
            watchedRoutes = watchedRoutes,
            isCheckingPrices = watchControl.isCheckingPrices,
            checkingRouteId = watchControl.checkingRouteId,
            activeTab = watchControl.activeTab,
            hasDemoRoutes = hasDemo,
        )
    }

    private fun parseNonNegative(raw: String): Double =
        raw.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0

    private fun sanitizeDecimalInput(raw: String): String {
        val builder = StringBuilder()
        var hasDot = false
        for (ch in raw) {
            if (ch.isDigit()) {
                builder.append(ch)
            } else if (ch == '.' && !hasDot) {
                hasDot = true
                builder.append(ch)
            }
        }
        return builder.toString().take(9)
    }
}
