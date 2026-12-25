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

    @Test
    fun parseBidirectionalWebLayout_handlesChineseCityNamesMonthDayAndRejectsSixLetterWords() {
        val pageText = """
            MEMBER SEARCH LOGOUT COOKIE SUBMIT
            订座编号
            P7Q9R2
            去程
            5月1日 (周五)
            香港 → 东京羽田
            08:35 - 13:55
            UO624
            旅客姓名
            MR CHAN TAI MAN (轻便飞)
            登机口超标行李将按件收取 HK${'$'}800 附加费
        """.trimIndent()

        val draft = parser.parse(pageText)

        assertEquals("P7Q9R2", draft.pnr)
        assertEquals(1, draft.segments.size)
        assertEquals("UO624", draft.segments[0].flightNumber)
        assertEquals("HKG", draft.segments[0].originIata)
        assertEquals("HND", draft.segments[0].destinationIata)
        assertTrue(draft.segments[0].departureDateTimeIso?.endsWith("-05-01T08:35:00") == true)
        assertTrue(draft.segments[0].arrivalDateTimeIso?.endsWith("-05-01T13:55:00") == true)
        assertEquals(1, draft.passengers.size)
        assertEquals("CHAN TAI MAN", draft.passengers[0].name)
        assertEquals(UoFareTier.ULTRA_LITE, draft.passengers[0].fareTier)
        assertEquals(null, draft.totalPaidAmount)
    }

    @Test
    fun parseRealHkExpressManageBookingLayout_extractsPnrFlightDateAndIgnoresActionButtons() {
        val pageText = """
            返回你的行程
            订单编号
            K9M42Q
            Sat, 20 Feb, 2027- Tue, 23 Feb, 2027
            2 成人
            你的行程内容
            选择要管理的航班：
            出发
            HKG - KMQ
            Sat, 20 Feb, 2027
            经济飞
            回程
            KMQ - HKG
            Tue, 23 Feb, 2027
            经济飞
            出发
            前往小松的行程
            Sat, 20 Feb, 2027 | 2 成人
            经济飞
            09:30
            HKG
            3h 35m
            UO814
            14:05
            KMQ
            香港国际机场
            客运大楼 2
            小松机场
            更改航班
            取消航班
            更新旅客个人资料
            登机证明书
        """.trimIndent()

        val draft = parser.parse(pageText)

        assertEquals("K9M42Q", draft.pnr)
        assertEquals(UoFareTier.LITE, draft.detectedFareTier)
        assertTrue(draft.segments.isNotEmpty())
        assertEquals("UO814", draft.segments[0].flightNumber)
        assertEquals("HKG", draft.segments[0].originIata)
        assertEquals("KMQ", draft.segments[0].destinationIata)
        assertEquals("2027-02-20T09:30:00", draft.segments[0].departureDateTimeIso)
        assertEquals("2027-02-20T14:05:00", draft.segments[0].arrivalDateTimeIso)
        assertEquals(0, draft.passengers.size)
    }

    @Test
    fun parseRealHkExpressItineraryDetailsLayout_extractsRoundTripTitledPassengersAndIgnoresTaxLines() {
        val pageText = """
            返回你的行程
            你的行程内容
            已确认
            重新发送行程单
            往返
            前往小松的行程
            订单编号 K9M42Q
            出发
            经济飞
            Sat, 20 Feb, 2027 | 2 成人
            09:30
            HKG
            3h 35m
            UO814
            14:05
            KMQ
            香港国际机场
            小松机场
            回程
            经济飞
            Tue, 23 Feb, 2027 | 2 成人
            14:50
            KMQ
            4h 45m
            UO815
            18:35
            HKG
            小松机场
            香港国际机场
            客运大楼 1
            MR CHAN TAI MAN
            出发 | HKG-KMQ
            票价
            HKD 740
            香港特别行政区 - 飞机乘客离境税
            HKD 200
            香港特别行政区 - 机场建设费
            HKD 90
            香港特别行政区 - 旅客保安费
            HKD 65
            燃油附加费
            HKD 318
            随身物品
            HKD 0
            登机行李(已包括)
            HKD 0
            20kg 托运行李（一件）
            HKD 310
            MRS LAM SIU FONG
            总计: HKD 5,542
            支付详情 1
            已通过
            付款方法
            付款日期
            13/12/2026
            定价币种
            USD 749.88
        """.trimIndent()

        val draft = parser.parse(pageText)

        assertEquals("K9M42Q", draft.pnr)
        assertEquals(2, draft.segments.size)
        assertEquals("UO814", draft.segments[0].flightNumber)
        assertEquals("HKG", draft.segments[0].originIata)
        assertEquals("KMQ", draft.segments[0].destinationIata)
        assertEquals("2027-02-20T09:30:00", draft.segments[0].departureDateTimeIso)
        assertEquals("2027-02-20T14:05:00", draft.segments[0].arrivalDateTimeIso)

        assertEquals("UO815", draft.segments[1].flightNumber)
        assertEquals("KMQ", draft.segments[1].originIata)
        assertEquals("HKG", draft.segments[1].destinationIata)
        assertEquals("2027-02-23T14:50:00", draft.segments[1].departureDateTimeIso)
        assertEquals("2027-02-23T18:35:00", draft.segments[1].arrivalDateTimeIso)

        assertEquals(2, draft.passengers.size)
        assertEquals("CHAN TAI MAN", draft.passengers[0].name)
        assertEquals(UoFareTier.LITE, draft.passengers[0].fareTier)
        assertEquals(20, draft.passengers[0].checkedBagKg)

        assertEquals("LAM SIU FONG", draft.passengers[1].name)
        assertEquals(UoFareTier.LITE, draft.passengers[1].fareTier)
        assertEquals(0, draft.passengers[1].checkedBagKg)

        assertEquals(5542.0, draft.totalPaidAmount!!, 0.01)
        assertEquals(CurrencyCode.HKD, draft.currency)
    }
}
