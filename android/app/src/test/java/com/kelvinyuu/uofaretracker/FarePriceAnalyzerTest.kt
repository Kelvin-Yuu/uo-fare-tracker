package com.kelvinyuu.uofaretracker

import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.calculator.PriceDropReason
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FarePriceAnalyzerTest {

    @Test
    fun analyze_emptySnapshots_returnsNullStatsAndNoReasons() {
        val route = WatchedRouteEntity(
            id = 1L,
            originIata = "HKG",
            destinationIata = "TYO",
            targetPriceMinor = 800_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val summary = FarePriceAnalyzer.analyze(route, emptyList())
        assertNull(summary.latestPriceHkd)
        assertNull(summary.averagePriceHkd)
        assertNull(summary.historicalLowestHkd)
        assertEquals(800.0, summary.targetPriceHkd, 0.01)
        assertFalse(summary.isHitTarget)
        assertFalse(summary.isNewHistoricalLow)
        assertTrue(summary.triggeredReasons.isEmpty())
        assertTrue(summary.trendPointsHkd.isEmpty())
    }

    @Test
    fun analyze_detectsHitTargetDrop15PercentAndNewHistoricalLow() {
        val route = WatchedRouteEntity(
            id = 2L,
            originIata = "HKG",
            destinationIata = "TYO",
            targetPriceMinor = 800_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val snapshots = listOf(
            PriceSnapshotEntity(
                id = 1L,
                routeId = 2L,
                providerName = "SerpApi",
                priceMinor = 1200_00L,
                currencyCode = CurrencyCode.HKD,
                capturedAtEpochMs = 1000L,
            ),
            PriceSnapshotEntity(
                id = 2L,
                routeId = 2L,
                providerName = "SerpApi",
                priceMinor = 1100_00L,
                currencyCode = CurrencyCode.HKD,
                capturedAtEpochMs = 2000L,
            ),
            PriceSnapshotEntity(
                id = 3L,
                routeId = 2L,
                providerName = "SerpApi",
                priceMinor = 700_00L,
                currencyCode = CurrencyCode.HKD,
                capturedAtEpochMs = 3000L,
            ),
        )

        val summary = FarePriceAnalyzer.analyze(route, snapshots)
        assertEquals(700.0, summary.latestPriceHkd!!, 0.01)
        assertEquals(1000.0, summary.averagePriceHkd!!, 0.01)
        assertEquals(700.0, summary.historicalLowestHkd!!, 0.01)
        assertEquals(30.0, summary.dropPercentVsAverage!!, 0.01)
        assertTrue(summary.isHitTarget)
        assertTrue(summary.isNewHistoricalLow)
        assertTrue(summary.triggeredReasons.contains(PriceDropReason.HIT_TARGET))
        assertTrue(summary.triggeredReasons.contains(PriceDropReason.DROP_15_PERCENT_VS_AVG))
        assertTrue(summary.triggeredReasons.contains(PriceDropReason.NEW_HISTORICAL_LOW))
        assertEquals(3, summary.trendPointsHkd.size)
    }

    @Test
    fun normalizeFlightNumber_andLegsSerialization_workCorrectly() {
        assertEquals("UO624", FarePriceAnalyzer.normalizeFlightNumber(" uo 624 "))
        assertNull(FarePriceAnalyzer.normalizeFlightNumber("   "))

        val legs = listOf(
            WatchedRouteLeg("HKG", "NRT", "2026-08-01", "UO646"),
            WatchedRouteLeg("KIX", "HKG", "2026-08-08", "UO899"),
        )
        val encoded = FarePriceAnalyzer.encodeLegs(legs)
        val decoded = FarePriceAnalyzer.parseLegs(encoded)
        assertEquals(legs, decoded)
        assertTrue(FarePriceAnalyzer.parseLegs("invalid-json").isEmpty())
    }
}
