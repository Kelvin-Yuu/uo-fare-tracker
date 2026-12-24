package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BookingConfirmationTextParserTest {

    private lateinit var parser: BookingConfirmationTextParser

    @Before
    fun setUp() {
        parser = BookingConfirmationTextParser()
    }

    private fun readFixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing test fixture: fixtures/$name"
        }
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun parseFixtureEmail_extractsPnrIgnoringFalsePositivesAndExtractsRoundTripAndPassengers() {
        val text = readFixture("booking_confirmation_sample.txt")
        val draft = parser.parse(text)

        assertEquals("K8M4QX", draft.pnr)
        assertEquals(2, draft.segments.size)

        val outbound = draft.segments[0]
        assertEquals("UO686", outbound.flightNumber)
        assertEquals("HKG", outbound.originIata)
        assertEquals("KIX", outbound.destinationIata)
        assertEquals("2026-07-15T09:20:00", outbound.departureDateTimeIso)
        assertEquals("2026-07-15T14:15:00", outbound.arrivalDateTimeIso)
        assertNotNull(outbound.departureEpochMillis)

        val inbound = draft.segments[1]
        assertEquals("UO687", inbound.flightNumber)
        assertEquals("KIX", inbound.originIata)
        assertEquals("HKG", inbound.destinationIata)
        assertEquals("2026-07-20T15:25:00", inbound.departureDateTimeIso)
        assertEquals("2026-07-20T18:30:00", inbound.arrivalDateTimeIso)

        assertEquals(2, draft.passengers.size)
        assertEquals("CHAN TAI MAN", draft.passengers[0].name)
        assertEquals(UoFareTier.ESSENTIAL, draft.passengers[0].fareTier)
        assertEquals(20, draft.passengers[0].checkedBagKg)

        assertEquals("WONG SIU MING", draft.passengers[1].name)
        assertEquals(UoFareTier.LITE, draft.passengers[1].fareTier)
        assertEquals(0, draft.passengers[1].checkedBagKg)

        assertEquals(2468.0, draft.totalPaidAmount!!, 0.01)
        assertEquals(CurrencyCode.HKD, draft.currency)
    }

    @Test
    fun parseWeChatSmsSnippet_handlesCompactFormatAndCnyCurrency() {
        val sms = """
            【香港快运】出票成功！参考号: 7N9PL2
            乘机人：张三
            UO870 2026年8月5日 10:15 HKG-NRT 15:40
            票价类型：轻便飞 Ultra Lite，实付 ¥1,180.50
        """.trimIndent()

        val draft = parser.parse(sms)

        assertEquals("7N9PL2", draft.pnr)
        assertEquals(1, draft.segments.size)
        assertEquals("UO870", draft.segments[0].flightNumber)
        assertEquals("HKG", draft.segments[0].originIata)
        assertEquals("NRT", draft.segments[0].destinationIata)
        assertEquals(UoFareTier.ULTRA_LITE, draft.detectedFareTier)
        assertEquals(1180.50, draft.totalPaidAmount!!, 0.01)
        assertEquals(CurrencyCode.CNY, draft.currency)
        assertTrue(draft.passengers.any { it.name == "张三" })
    }

    @Test
    fun extractPnr_ignoresCommonSixLetterEnglishWords() {
        val noisy = "HKEXPR FLIGHT RETURN BOOKED TRAVEL TICKET STATUS A9B2C3"
        assertEquals("A9B2C3", parser.extractPnr(noisy))
    }

    @Test
    fun parseMyBookingWebViewInnerText_extractsMultiLineSegmentsAndPassengers() {
        val webViewInnerText = """
            管理预订 Manage My Booking
            预订参考号：M4P8QW
            去程 Outbound
            UO686
            15 Jul 2026
            09:20
            HKG 香港
            14:15
            KIX 大阪(关西)
            回程 Inbound
            UO687
            20 Jul 2026
            15:25
            KIX 大阪(关西)
            18:30
            HKG 香港
            旅客资料 Passenger Details
            CHAN TAI MAN (Essential 随心飞 20kg)
            实付总金额 Total Paid: HK$2,180.00
        """.trimIndent()

        val draft = parser.parse(webViewInnerText)

        assertEquals("M4P8QW", draft.pnr)
        assertEquals(2, draft.segments.size)

        assertEquals("UO686", draft.segments[0].flightNumber)
        assertEquals("HKG", draft.segments[0].originIata)
        assertEquals("KIX", draft.segments[0].destinationIata)
        assertEquals("2026-07-15T09:20:00", draft.segments[0].departureDateTimeIso)
        assertEquals("2026-07-15T14:15:00", draft.segments[0].arrivalDateTimeIso)

        assertEquals("UO687", draft.segments[1].flightNumber)
        assertEquals("KIX", draft.segments[1].originIata)
        assertEquals("HKG", draft.segments[1].destinationIata)
        assertEquals("2026-07-20T15:25:00", draft.segments[1].departureDateTimeIso)
        assertEquals("2026-07-20T18:30:00", draft.segments[1].arrivalDateTimeIso)

        assertEquals(1, draft.passengers.size)
        assertEquals("CHAN TAI MAN", draft.passengers[0].name)
        assertEquals(UoFareTier.ESSENTIAL, draft.passengers[0].fareTier)
        assertEquals(20, draft.passengers[0].checkedBagKg)
        assertEquals(2180.0, draft.totalPaidAmount!!, 0.01)
        assertEquals(CurrencyCode.HKD, draft.currency)
    }
}
