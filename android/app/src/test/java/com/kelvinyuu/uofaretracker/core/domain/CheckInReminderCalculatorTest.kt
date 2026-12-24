package com.kelvinyuu.uofaretracker.core.domain

import com.kelvinyuu.uofaretracker.core.domain.calculator.CheckInReminderCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.CheckInReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class CheckInReminderCalculatorTest {

    private val sampleDepartureMs: Long = ZonedDateTime.parse("2026-07-15T10:30:00+08:00")
        .toInstant()
        .toEpochMilli()

    @Test
    fun `HKG departure supports online check-in and flags T2 aisle U guidance`() {
        val timeline = CheckInReminderCalculator.calculate(
            originIata = "hkg",
            departureEpochMs = sampleDepartureMs,
        )

        assertEquals("HKG", timeline.originIata)
        assertTrue(timeline.supportsOnlineCheckIn)
        assertTrue(timeline.isHkgDeparture)
        assertEquals("香港国际机场二号客运大楼 T2 · U 区值机", timeline.terminalGuidanceZh)
        assertEquals(sampleDepartureMs - 48L * 3600_000L, timeline.onlineCheckInOpenEpochMs)
        assertEquals(sampleDepartureMs - 24L * 3600_000L, timeline.baggageAndTerminalCheckEpochMs)
        assertEquals(sampleDepartureMs - 75L * 60_000L, timeline.selfBagDropCloseEpochMs)
        assertEquals(sampleDepartureMs - 60L * 60_000L, timeline.counterCloseEpochMs)
        assertEquals(sampleDepartureMs - 30L * 60_000L, timeline.gateCloseEpochMs)
    }

    @Test
    fun `unsupported origins disable online check-in and provide counter guidance`() {
        val unsupported = listOf("PQC", "NGB", "SYX", "CZX", "WUX", "YIW")
        for (iata in unsupported) {
            val timeline = CheckInReminderCalculator.calculate(
                originIata = iata,
                departureEpochMs = sampleDepartureMs,
            )
            assertFalse("Expected $iata to not support online check-in", timeline.supportsOnlineCheckIn)
            assertNull(timeline.onlineCheckInOpenEpochMs)
            assertFalse(timeline.isHkgDeparture)
            assertNull(timeline.terminalGuidanceZh)
            assertTrue(timeline.checkInGuidanceZh.contains(iata))
            assertTrue(timeline.checkInGuidanceZh.contains("柜台"))
        }
    }

    @Test
    fun `normal non-HKG origin supports online check-in without HKG T2 hint`() {
        val timeline = CheckInReminderCalculator.calculate(
            originIata = "KIX",
            departureEpochMs = sampleDepartureMs,
        )

        assertTrue(timeline.supportsOnlineCheckIn)
        assertFalse(timeline.isHkgDeparture)
        assertNull(timeline.terminalGuidanceZh)
        assertEquals(sampleDepartureMs - 48L * 3600_000L, timeline.onlineCheckInOpenEpochMs)
    }

    @Test
    fun `upcomingReminders filters out past triggers and skips T-48h for unsupported origins`() {
        val now72hBefore = sampleDepartureMs - 72L * 3600_000L
        val hkgTimeline = CheckInReminderCalculator.calculate("HKG", sampleDepartureMs)
        val hkgTriggers = CheckInReminderCalculator.upcomingReminders(
            timeline = hkgTimeline,
            flightNumber = "UO624",
            destinationIata = "NRT",
            nowEpochMs = now72hBefore,
        )
        assertEquals(2, hkgTriggers.size)
        assertEquals(CheckInReminderKind.ONLINE_CHECK_IN_48H, hkgTriggers[0].kind)
        assertEquals(CheckInReminderKind.BAGGAGE_TERMINAL_24H, hkgTriggers[1].kind)

        val pqcTimeline = CheckInReminderCalculator.calculate("PQC", sampleDepartureMs)
        val pqcTriggers = CheckInReminderCalculator.upcomingReminders(
            timeline = pqcTimeline,
            flightNumber = "UO559",
            destinationIata = "HKG",
            nowEpochMs = now72hBefore,
        )
        assertEquals(1, pqcTriggers.size)
        assertEquals(CheckInReminderKind.BAGGAGE_TERMINAL_24H, pqcTriggers[0].kind)

        // When only 12h left before departure, both T-48h and T-24h are already in the past
        val now12hBefore = sampleDepartureMs - 12L * 3600_000L
        val noneLeft = CheckInReminderCalculator.upcomingReminders(
            timeline = hkgTimeline,
            flightNumber = "UO624",
            destinationIata = "NRT",
            nowEpochMs = now12hBefore,
        )
        assertTrue(noneLeft.isEmpty())
    }
}
