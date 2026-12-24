package com.kelvinyuu.uofaretracker.ui.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccCostBreakdown
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccFeePreset
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccTotalCostCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.TierCostComparison
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.AirportRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
) : ViewModel() {

    private val draftFlow = MutableStateFlow(CalculatorDraft())

    val uiState: StateFlow<TrackerUiState> = combine(
        draftFlow,
        airportRepository.observeAirports(),
        exchangeRateRepository.observeRatesSnapshot(),
        userPreferencesStore.preferencesFlow,
    ) { draft, airports, ratesSnapshot, prefs ->
        buildUiState(
            draft = draft,
            airports = airports,
            ratesSnapshot = ratesSnapshot,
            primaryCurrency = prefs.primaryCurrency,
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
        airports: List<AirportEntity>,
        ratesSnapshot: ExchangeRatesSnapshot,
        primaryCurrency: CurrencyCode,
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
