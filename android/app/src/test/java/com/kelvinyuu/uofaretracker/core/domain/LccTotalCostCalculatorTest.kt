package com.kelvinyuu.uofaretracker.core.domain

import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccFeePreset
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccTotalCostCalculator
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LccTotalCostCalculatorTest {

    @Test
    fun `round trip ultra lite with default taxes calculates exact HKD CNY MOP totals`() {
        val result = LccTotalCostCalculator.calculate(
            baseFareHkd = 68.0,
            tripSegments = 2,
            selectedTier = UoFareTier.ULTRA_LITE,
            extraCheckedBagKg = 0,
            seatSelectionFeeHkd = 0.0,
        )

        // Base: 68 * 2 = 136; Taxes: 120 + 155 + 180 = 455; Total = 591 HKD
        assertEquals(136.0, result.baseFare.hkd, 1e-6)
        assertEquals(0.0, result.tierUpgrade.hkd, 1e-6)
        assertEquals(0.0, result.extraBaggage.hkd, 1e-6)
        assertEquals(0.0, result.seatSelection.hkd, 1e-6)
        assertEquals(455.0, result.totalTaxesAndFees.hkd, 1e-6)
        assertEquals(591.0, result.grandTotal.hkd, 1e-6)
        assertEquals(591.0 * 0.92, result.grandTotal.cny, 1e-6)
        assertEquals(591.0 * 1.03, result.grandTotal.mop, 1e-6)
        assertEquals(295.5, result.perSegmentAverage.hkd, 1e-6)
        assertEquals(UoFareTier.ULTRA_LITE, result.cheapestTier)
        assertEquals(4, result.tierComparisons.size)
    }

    @Test
    fun `ultra lite plus 20kg checked bag reveals essential tier is cheaper in comparison`() {
        val result = LccTotalCostCalculator.calculate(
            baseFareHkd = 100.0,
            tripSegments = 2,
            selectedTier = UoFareTier.ULTRA_LITE,
            extraCheckedBagKg = 20,
            seatSelectionFeeHkd = 50.0,
        )

        // ULTRA_LITE: 200 base + 0 upgrade + 290*2 bag + 50*2 seat + 455 tax = 1335 HKD
        assertEquals(1335.0, result.grandTotal.hkd, 1e-6)

        val essentialComp = result.tierComparisons.first { it.tier == UoFareTier.ESSENTIAL }
        // ESSENTIAL already includes 20kg bag: 200 base + 190*2 upgrade + 0 bag + 50*2 seat + 455 tax = 1135 HKD
        assertEquals(1135.0, essentialComp.total.hkd, 1e-6)
        assertEquals(0, essentialComp.extraCheckedBagNeededKg)
        assertTrue(essentialComp.deltaVsSelectedHkd < 0.0)
        assertEquals(UoFareTier.ESSENTIAL, result.cheapestTier)

        // Selected tier in tierComparisons must match grandTotal exactly
        val selectedComp = result.tierComparisons.first { it.tier == UoFareTier.ULTRA_LITE }
        assertEquals(result.grandTotal.hkd, selectedComp.total.hkd, 1e-6)
        assertEquals(0.0, selectedComp.deltaVsSelectedHkd, 1e-6)
    }

    @Test
    fun `max tier waives standard seat selection fee and includes 32kg bag and cabin bag`() {
        val result = LccTotalCostCalculator.calculate(
            baseFareHkd = 150.0,
            tripSegments = 2,
            selectedTier = UoFareTier.MAX,
            extraCheckedBagKg = 0,
            seatSelectionFeeHkd = 80.0,
            rates = ExchangeRateConverter.buildRatesMap(cnyPerHkd = 0.90, mopPerHkd = 1.03),
            preset = LccFeePreset(maxUpgradeHkd = 350.0),
        )

        // Base 300 + Max upgrade 700 + 0 seat (waived) + 455 tax = 1455 HKD
        assertEquals(0.0, result.seatSelection.hkd, 1e-6)
        assertEquals(1455.0, result.grandTotal.hkd, 1e-6)
        assertEquals(1455.0 * 0.90, result.grandTotal.cny, 1e-6)
        assertTrue(UoFareTier.MAX.includesCabinBag)
        assertTrue(UoFareTier.MAX.includesStandardSeat)
        assertEquals(32, UoFareTier.MAX.checkedBagKg)
        assertFalse(UoFareTier.ESSENTIAL.includesCabinBag)
        assertEquals("40×25×20 cm", UoFareTier.ESSENTIAL.cabinSizeLimitCm)
        assertEquals("56×36×23 cm", UoFareTier.LITE.cabinSizeLimitCm)
        assertEquals(800, UoFareTier.ULTRA_LITE.gateOversizeFeeHkd)
    }

    @Test
    fun `one way custom taxes and negative inputs are safely sanitized`() {
        val result = LccTotalCostCalculator.calculate(
            baseFareHkd = -10.0,
            tripSegments = 0,
            selectedTier = UoFareTier.LITE,
            extraCheckedBagKg = -5,
            seatSelectionFeeHkd = -20.0,
            hkDepartureTaxHkd = 120.0,
            hkSecurityAndConstructionFeeHkd = 155.0,
            destinationTaxHkd = 0.0,
        )

        assertEquals(1, result.tripSegments)
        assertEquals(0.0, result.baseFare.hkd, 1e-6)
        assertEquals(60.0, result.tierUpgrade.hkd, 1e-6)
        assertEquals(275.0, result.totalTaxesAndFees.hkd, 1e-6)
        assertEquals(335.0, result.grandTotal.hkd, 1e-6)
        assertEquals(CurrencyCode.CNY.format(335.0 * 0.92, decimals = 2), result.grandTotal.format(CurrencyCode.CNY, decimals = 2))
    }
}
