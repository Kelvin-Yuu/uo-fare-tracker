package com.kelvinyuu.uofaretracker.core.domain

import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.TripAnalyticsCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.TripAnalyticsRecord
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class TripAnalyticsCalculatorTest {

    @Test
    fun `annual analytics converts mixed currencies to CNY excludes cancelled and ignores HKG return leg`() {
        val dep2026Apr = ZonedDateTime.parse("2026-04-10T09:00:00+08:00").toInstant().toEpochMilli()
        val ret2026Apr = ZonedDateTime.parse("2026-04-14T15:00:00+08:00").toInstant().toEpochMilli()
        val dep2026Oct = ZonedDateTime.parse("2026-10-01T11:00:00+08:00").toInstant().toEpochMilli()
        val dep2025Dec = ZonedDateTime.parse("2025-12-20T08:00:00+08:00").toInstant().toEpochMilli()

        val records = listOf(
            // Round trip HKG -> KIX -> HKG paid 1000 HKD (= 920 CNY)
            TripAnalyticsRecord(
                totalPaidMinor = 1000_00L,
                currencyCode = CurrencyCode.HKD,
                isCancelled = false,
                segmentDeparturesEpochMs = listOf(dep2026Apr, ret2026Apr),
                segmentDestinationIatas = listOf("KIX", "HKG"),
            ),
            // One-way HKG -> NRT paid 680 CNY
            TripAnalyticsRecord(
                totalPaidMinor = 680_00L,
                currencyCode = CurrencyCode.CNY,
                isCancelled = false,
                segmentDeparturesEpochMs = listOf(dep2026Oct),
                segmentDestinationIatas = listOf("NRT"),
            ),
            // Cancelled order in 2026 should be excluded
            TripAnalyticsRecord(
                totalPaidMinor = 2000_00L,
                currencyCode = CurrencyCode.CNY,
                isCancelled = true,
                segmentDeparturesEpochMs = listOf(dep2026Oct),
                segmentDestinationIatas = listOf("ICN"),
            ),
            // 2025 order should not be counted in 2026 summary
            TripAnalyticsRecord(
                totalPaidMinor = 500_00L,
                currencyCode = CurrencyCode.HKD,
                isCancelled = false,
                segmentDeparturesEpochMs = listOf(dep2025Dec),
                segmentDestinationIatas = listOf("TPE"),
            ),
        )

        val summary2026 = TripAnalyticsCalculator.summarize(
            records = records,
            year = 2026,
            primaryCurrency = CurrencyCode.CNY,
            rates = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
        )

        assertEquals(2026, summary2026.year)
        assertEquals(2, summary2026.totalOrders)
        assertEquals(3, summary2026.totalSegments)
        assertEquals(1600.0, summary2026.totalSpendPrimaryCurrency, 1e-6)
        assertEquals(1600.0 / 3.0, summary2026.avgSegmentCostPrimaryCurrency, 1e-6)
        assertEquals(mapOf("KIX" to 1, "NRT" to 1), summary2026.visitedAirports)
        assertEquals(CurrencyCode.CNY, summary2026.primaryCurrency)

        // All-time summary (year = 0) includes 2025 order as well
        val allTime = TripAnalyticsCalculator.summarize(
            records = records,
            year = 0,
            primaryCurrency = CurrencyCode.CNY,
        )
        assertEquals(3, allTime.totalOrders)
        assertEquals(4, allTime.totalSegments)
        assertEquals(mapOf("KIX" to 1, "NRT" to 1, "TPE" to 1), allTime.visitedAirports)
    }

    @Test
    fun `in memory SecureKeyStore encrypts round trips and removes API keys cleanly`() {
        val store = SecureKeyStore.createInMemoryForTest()
        assertFalse(store.hasSecret(SecureKeyStore.KEY_SERP_API))
        assertNull(store.getSecret(SecureKeyStore.KEY_SERP_API))

        store.putSecret(SecureKeyStore.KEY_SERP_API, "sk-test-serp-123456")
        assertTrue(store.hasSecret(SecureKeyStore.KEY_SERP_API))
        assertEquals("sk-test-serp-123456", store.getSecret(SecureKeyStore.KEY_SERP_API))

        store.putSecret(SecureKeyStore.KEY_SERP_API, "   ")
        assertFalse(store.hasSecret(SecureKeyStore.KEY_SERP_API))
        assertNull(store.getSecret(SecureKeyStore.KEY_SERP_API))

        store.putSecret(SecureKeyStore.KEY_AI_API_KEY, "gemini-key-xyz")
        store.clearAll()
        assertNull(store.getSecret(SecureKeyStore.KEY_AI_API_KEY))
    }
}
