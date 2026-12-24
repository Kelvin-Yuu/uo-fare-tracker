package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier

/**
 * Configurable HK Express add-on and fare-tier upgrade presets (HKD per flight segment).
 * Users can adjust these estimates in the calculator UI to match specific route pricing.
 */
data class LccFeePreset(
    val ultraLiteUpgradeHkd: Double = 0.0,
    val liteUpgradeHkd: Double = 60.0,
    val essentialUpgradeHkd: Double = 190.0,
    val maxUpgradeHkd: Double = 360.0,
    val extraBag20KgHkd: Double = 290.0,
    val extraBag32KgHkd: Double = 380.0,
    val extraBagOver32PerKgHkd: Double = 20.0,
) {
    fun tierUpgradePerSegmentHkd(tier: UoFareTier): Double = when (tier) {
        UoFareTier.ULTRA_LITE -> ultraLiteUpgradeHkd.coerceAtLeast(0.0)
        UoFareTier.LITE -> liteUpgradeHkd.coerceAtLeast(0.0)
        UoFareTier.ESSENTIAL -> essentialUpgradeHkd.coerceAtLeast(0.0)
        UoFareTier.MAX -> maxUpgradeHkd.coerceAtLeast(0.0)
    }

    fun extraCheckedBagFeePerSegmentHkd(extraKg: Int): Double {
        if (extraKg <= 0) return 0.0
        return when {
            extraKg <= 20 -> extraBag20KgHkd.coerceAtLeast(0.0)
            extraKg <= 32 -> extraBag32KgHkd.coerceAtLeast(0.0)
            else -> extraBag32KgHkd.coerceAtLeast(0.0) +
                (extraKg - 32) * extraBagOver32PerKgHkd.coerceAtLeast(0.0)
        }
    }
}

/**
 * Single itemized cost row in an [LccCostBreakdown].
 */
data class LccCostLineItem(
    val labelZh: String,
    val labelEn: String,
    val amount: ConvertedMoney,
)

/**
 * Comparable total cost for one [UoFareTier] under the user's baggage and seat needs.
 */
data class TierCostComparison(
    val tier: UoFareTier,
    val total: ConvertedMoney,
    val perSegmentAverage: ConvertedMoney,
    val extraCheckedBagNeededKg: Int,
    val includesCabinBag: Boolean,
    val checkedBagKg: Int,
    val includesStandardSeat: Boolean,
    val deltaVsSelectedHkd: Double,
)

/**
 * Full itemized LCC true-cost breakdown in HKD, CNY, and MOP plus side-by-side 4-tier comparison.
 */
data class LccCostBreakdown(
    val tripSegments: Int,
    val selectedTier: UoFareTier,
    val baseFare: ConvertedMoney,
    val tierUpgrade: ConvertedMoney,
    val extraBaggage: ConvertedMoney,
    val seatSelection: ConvertedMoney,
    val hkDepartureTax: ConvertedMoney,
    val hkSecurityAndConstructionFee: ConvertedMoney,
    val destinationTax: ConvertedMoney,
    val totalTaxesAndFees: ConvertedMoney,
    val grandTotal: ConvertedMoney,
    val perSegmentAverage: ConvertedMoney,
    val lineItems: List<LccCostLineItem>,
    val tierComparisons: List<TierCostComparison>,
    val cheapestTier: UoFareTier,
)

/**
 * Pure Kotlin LCC true-cost calculator for HK Express fares.
 *
 * Computes total trip cost across base fare, fare-tier surcharge, extra checked baggage,
 * seat selection (waived for [UoFareTier.MAX]), Hong Kong departure tax, HKG airport
 * security/construction fee, and destination airport taxes — outputting HKD, CNY, and MOP
 * alongside a 4-tier side-by-side comparison.
 */
object LccTotalCostCalculator {

    const val DEFAULT_HK_DEPARTURE_TAX_HKD: Double = 120.0
    const val DEFAULT_HK_SECURITY_AND_CONSTRUCTION_FEE_HKD: Double = 155.0
    const val DEFAULT_DESTINATION_TAX_HKD: Double = 180.0

    fun calculate(
        baseFareHkd: Double,
        tripSegments: Int = 2,
        selectedTier: UoFareTier = UoFareTier.ULTRA_LITE,
        extraCheckedBagKg: Int = 0,
        seatSelectionFeeHkd: Double = 0.0,
        hkDepartureTaxHkd: Double = DEFAULT_HK_DEPARTURE_TAX_HKD,
        hkSecurityAndConstructionFeeHkd: Double = DEFAULT_HK_SECURITY_AND_CONSTRUCTION_FEE_HKD,
        destinationTaxHkd: Double = DEFAULT_DESTINATION_TAX_HKD,
        rates: Map<CurrencyCode, Double> = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
        preset: LccFeePreset = LccFeePreset(),
    ): LccCostBreakdown {
        val safeSegments = tripSegments.coerceAtLeast(1)
        val safeBaseFare = baseFareHkd.coerceAtLeast(0.0)
        val safeExtraBagKg = extraCheckedBagKg.coerceAtLeast(0)
        val safeSeatFeePerSeg = seatSelectionFeeHkd.coerceAtLeast(0.0)
        val safeHkDepTax = hkDepartureTaxHkd.coerceAtLeast(0.0)
        val safeHkSecFee = hkSecurityAndConstructionFeeHkd.coerceAtLeast(0.0)
        val safeDestTax = destinationTaxHkd.coerceAtLeast(0.0)

        val baseFareTotalHkd = safeBaseFare * safeSegments
        val tierUpgradeTotalHkd = preset.tierUpgradePerSegmentHkd(selectedTier) * safeSegments
        val extraBaggageTotalHkd = preset.extraCheckedBagFeePerSegmentHkd(safeExtraBagKg) * safeSegments
        val seatSelectionTotalHkd = if (selectedTier.includesStandardSeat) {
            0.0
        } else {
            safeSeatFeePerSeg * safeSegments
        }
        val totalTaxesHkd = safeHkDepTax + safeHkSecFee + safeDestTax
        val grandTotalHkd = baseFareTotalHkd +
            tierUpgradeTotalHkd +
            extraBaggageTotalHkd +
            seatSelectionTotalHkd +
            totalTaxesHkd

        val baseFareMoney = ExchangeRateConverter.convertAll(baseFareTotalHkd, CurrencyCode.HKD, rates)
        val tierUpgradeMoney = ExchangeRateConverter.convertAll(tierUpgradeTotalHkd, CurrencyCode.HKD, rates)
        val extraBaggageMoney = ExchangeRateConverter.convertAll(extraBaggageTotalHkd, CurrencyCode.HKD, rates)
        val seatSelectionMoney = ExchangeRateConverter.convertAll(seatSelectionTotalHkd, CurrencyCode.HKD, rates)
        val hkDepTaxMoney = ExchangeRateConverter.convertAll(safeHkDepTax, CurrencyCode.HKD, rates)
        val hkSecFeeMoney = ExchangeRateConverter.convertAll(safeHkSecFee, CurrencyCode.HKD, rates)
        val destTaxMoney = ExchangeRateConverter.convertAll(safeDestTax, CurrencyCode.HKD, rates)
        val totalTaxesMoney = ExchangeRateConverter.convertAll(totalTaxesHkd, CurrencyCode.HKD, rates)
        val grandTotalMoney = ExchangeRateConverter.convertAll(grandTotalHkd, CurrencyCode.HKD, rates)
        val perSegmentMoney = ExchangeRateConverter.convertAll(grandTotalHkd / safeSegments, CurrencyCode.HKD, rates)

        val lineItems = buildList {
            add(LccCostLineItem("基础票价 (×$safeSegments 段)", "Base fare (×$safeSegments)", baseFareMoney))
            if (tierUpgradeTotalHkd > 0.0) {
                add(
                    LccCostLineItem(
                        "票价档位差价 (${selectedTier.displayNameZh})",
                        "Fare tier upgrade (${selectedTier.displayNameEn})",
                        tierUpgradeMoney,
                    )
                )
            }
            if (extraBaggageTotalHkd > 0.0) {
                add(
                    LccCostLineItem(
                        "额外托运行李 (${safeExtraBagKg}kg × $safeSegments 段)",
                        "Extra checked baggage (${safeExtraBagKg}kg × $safeSegments)",
                        extraBaggageMoney,
                    )
                )
            }
            if (seatSelectionTotalHkd > 0.0) {
                add(
                    LccCostLineItem(
                        "选座费 (×$safeSegments 段)",
                        "Seat selection (×$safeSegments)",
                        seatSelectionMoney,
                    )
                )
            }
            add(LccCostLineItem("香港离境税", "HK Air Passenger Departure Tax", hkDepTaxMoney))
            add(LccCostLineItem("香港机场保安及建设费", "HKG Security & Construction Fee", hkSecFeeMoney))
            add(LccCostLineItem("目的地机场税费", "Destination Airport Tax", destTaxMoney))
        }

        // Compare all 4 tiers against the user's effective total checked bag requirement
        val desiredCheckedBagKg = selectedTier.checkedBagKg + safeExtraBagKg
        val tierComparisons = UoFareTier.entries.map { candidateTier ->
            val additionalBagNeeded = (desiredCheckedBagKg - candidateTier.checkedBagKg).coerceAtLeast(0)
            val candidateTotalHkd = baseFareTotalHkd +
                preset.tierUpgradePerSegmentHkd(candidateTier) * safeSegments +
                preset.extraCheckedBagFeePerSegmentHkd(additionalBagNeeded) * safeSegments +
                (if (candidateTier.includesStandardSeat) 0.0 else safeSeatFeePerSeg * safeSegments) +
                totalTaxesHkd
            TierCostComparison(
                tier = candidateTier,
                total = ExchangeRateConverter.convertAll(candidateTotalHkd, CurrencyCode.HKD, rates),
                perSegmentAverage = ExchangeRateConverter.convertAll(candidateTotalHkd / safeSegments, CurrencyCode.HKD, rates),
                extraCheckedBagNeededKg = additionalBagNeeded,
                includesCabinBag = candidateTier.includesCabinBag,
                checkedBagKg = candidateTier.checkedBagKg,
                includesStandardSeat = candidateTier.includesStandardSeat,
                deltaVsSelectedHkd = candidateTotalHkd - grandTotalHkd,
            )
        }

        val cheapestTier = tierComparisons.minBy { it.total.hkd }.tier

        return LccCostBreakdown(
            tripSegments = safeSegments,
            selectedTier = selectedTier,
            baseFare = baseFareMoney,
            tierUpgrade = tierUpgradeMoney,
            extraBaggage = extraBaggageMoney,
            seatSelection = seatSelectionMoney,
            hkDepartureTax = hkDepTaxMoney,
            hkSecurityAndConstructionFee = hkSecFeeMoney,
            destinationTax = destTaxMoney,
            totalTaxesAndFees = totalTaxesMoney,
            grandTotal = grandTotalMoney,
            perSegmentAverage = perSegmentMoney,
            lineItems = lineItems,
            tierComparisons = tierComparisons,
            cheapestTier = cheapestTier,
        )
    }
}
