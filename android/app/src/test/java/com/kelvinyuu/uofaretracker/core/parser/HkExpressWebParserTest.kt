package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HkExpressWebParserTest {

    private lateinit var parser: HkExpressWebParser

    @Before
    fun setUp() {
        parser = HkExpressWebParser(
            Json {
                ignoreUnknownKeys = true
                isLenient = true
            },
        )
    }

    private fun readFixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing test fixture: fixtures/$name"
        }
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun parseOffersHtml_extractsNextDataOffersAndTravelAlertsAndClassifiesCategories() {
        val html = readFixture("hkexpress_offers_sample.html")
        val deals = parser.parseOffersHtml(html, HkExpressWebParser.OFFICIAL_OFFERS_HK_URL, sourceId = 1L)

        // Expect 1 alert + 5 offers from __NEXT_DATA__ (deduplicated against DOM alert banner)
        assertTrue("Expected at least 5 parsed deals, got ${deals.size}", deals.size >= 5)

        val jpFlash = deals.firstOrNull { it.title.contains("日本全線") }
        assertNotNull(jpFlash)
        assertEquals(PromoCategory.FLASH_SALE, jpFlash!!.category)
        assertEquals(PromoPlatform.WEBSITE, jpFlash.platform)
        assertEquals(68, jpFlash.minPriceHkd)
        assertTrue(jpFlash.minPriceLabel?.contains("68") == true)
        assertEquals(UoFareTier.ULTRA_LITE, jpFlash.fareTierHint)
        assertEquals("UOJP68", jpFlash.promoCode)
        assertTrue(jpFlash.destinationIatas.containsAll(listOf("NRT", "HND", "KIX", "FUK")))
        assertNotNull(jpFlash.saleStartEpochMs)
        assertNotNull(jpFlash.saleEndEpochMs)
        assertEquals("https://www.hkexpress.com/zh-hk/offers/japan-flash-sale-68", jpFlash.url)

        val ishigakiRoute = deals.firstOrNull { it.title.contains("石垣島") }
        assertNotNull(ishigakiRoute)
        assertEquals(PromoCategory.NEW_ROUTE, ishigakiRoute!!.category)
        assertEquals(128, ishigakiRoute.minPriceHkd)
        assertTrue(ishigakiRoute.destinationIatas.contains("ISG"))

        val krDeal = deals.firstOrNull { it.title.contains("HKD 13") }
        assertNotNull(krDeal)
        assertEquals(PromoCategory.FLASH_SALE, krDeal!!.category)
        assertEquals(13, krDeal.minPriceHkd)
        assertEquals("UOKR13", krDeal.promoCode)
        assertTrue(krDeal.destinationIatas.containsAll(listOf("ICN", "PUS", "CJU")))

        val klook = deals.firstOrNull { it.title.contains("Klook") }
        assertNotNull(klook)
        assertEquals(PromoCategory.PARTNER_OTHER, klook!!.category)

        val hsbc = deals.firstOrNull { it.title.contains("HSBC") }
        assertNotNull(hsbc)
        assertEquals(PromoCategory.PARTNER_OTHER, hsbc!!.category)

        val alerts = deals.filter { it.category == PromoCategory.TRAVEL_ALERT }
        assertTrue("Expected at least 1 travel alert", alerts.isNotEmpty())
        assertTrue(alerts.any { it.title.contains("T2") || it.summary.contains("T2") })
    }

    @Test
    fun parseOffersHtml_fallsBackToSemanticDomWhenNextDataAbsent() {
        val html = readFixture("hkexpress_offers_sample.html")
            .replace(Regex("""<script id="__NEXT_DATA__"[^>]*>[\s\S]*?</script>"""), "")

        val deals = parser.parseOffersHtml(html, HkExpressWebParser.OFFICIAL_OFFERS_HK_URL, sourceId = 2L)

        assertTrue("Expected DOM fallback to extract deals + alert", deals.size >= 3)
        val jpFlash = deals.firstOrNull { it.title.contains("日本全線") }
        assertNotNull(jpFlash)
        assertEquals(PromoCategory.FLASH_SALE, jpFlash!!.category)
        assertEquals(68, jpFlash.minPriceHkd)
        assertEquals("UOJP68", jpFlash.promoCode)

        val klook = deals.firstOrNull { it.title.contains("Klook") }
        assertNotNull(klook)
        assertEquals(PromoCategory.PARTNER_OTHER, klook!!.category)

        assertTrue(deals.any { it.category == PromoCategory.TRAVEL_ALERT })
    }

    @Test
    fun parseMediaCentreHtml_extractsPressReleasesDatesAndCategories() {
        val html = readFixture("hkexpress_media_sample.html")
        val items = parser.parseMediaCentreHtml(html, HkExpressWebParser.OFFICIAL_MEDIA_HK_URL, sourceId = 3L)

        assertEquals(4, items.size)
        assertTrue(items.all { it.platform == PromoPlatform.MEDIA_CENTRE })

        val newRoute = items.first { it.title.contains("仙台") }
        assertEquals(PromoCategory.NEW_ROUTE, newRoute.category)
        assertEquals(188, newRoute.minPriceHkd)
        assertTrue(newRoute.destinationIatas.containsAll(listOf("SDJ", "KMQ")))
        assertNotNull(newRoute.publishedAtEpochMs)
        assertTrue(newRoute.url.startsWith("https://www.hkexpress.com/zh-hk/about-us/media-centre/"))

        val t2Alert = items.first { it.title.contains("二號客運大樓") }
        assertEquals(PromoCategory.TRAVEL_ALERT, t2Alert.category)
        assertNotNull(t2Alert.publishedAtEpochMs)

        val flashSale = items.first { it.title.contains("早鳥閃促") }
        assertEquals(PromoCategory.FLASH_SALE, flashSale.category)
        assertEquals(88, flashSale.minPriceHkd)
        assertTrue(flashSale.destinationIatas.containsAll(listOf("BKK", "DAD", "TPE")))
        assertNotNull(flashSale.publishedAtEpochMs)

        val insurance = items.first { it.title.contains("Chubb") }
        assertEquals(PromoCategory.PARTNER_OTHER, insurance.category)
    }

    @Test
    fun parseTravelAlertsHtml_extractsTerminal2AlertOnly() {
        val html = readFixture("hkexpress_offers_sample.html")
        val alerts = parser.parseTravelAlertsHtml(html, HkExpressWebParser.OFFICIAL_ALERTS_HK_URL)

        assertTrue(alerts.isNotEmpty())
        assertTrue(alerts.all { it.category == PromoCategory.TRAVEL_ALERT })
        assertTrue(alerts.any { it.summary.contains("T2") || it.title.contains("T2") })
    }

    @Test
    fun parseOffersHtml_extractsSitecoreJssComponentsAndFiltersNoiseAndSentinelDates() {
        val html = readFixture("hkexpress_sitecore_offers_sample.html")
        val deals = parser.parseOffersHtml(html, HkExpressWebParser.OFFICIAL_OFFERS_CN_URL, sourceId = 10L)

        assertEquals(4, deals.size)
        assertFalse(deals.any { HkExpressWebParser.isBlockedSocialOrChromeDraft(it.title, it.url) })

        val jpFlash = deals.first { it.title.contains("日本航线限时闪促") }
        assertEquals(PromoCategory.FLASH_SALE, jpFlash.category)
        assertEquals(68, jpFlash.minPriceHkd)
        assertEquals("UOJP26", jpFlash.promoCode)
        assertEquals(UoFareTier.ULTRA_LITE, jpFlash.fareTierHint)
        assertEquals("单程 HKD 68 起，Code UOJP26，轻便飞适用。", jpFlash.summary)
        assertNull(jpFlash.publishedAtEpochMs)
        assertEquals("https://www.hkexpress.com/-/media/japan.jpg", jpFlash.imageUrl)

        val axa = deals.first { it.title.contains("AXA") }
        assertEquals(PromoCategory.PARTNER_OTHER, axa.category)

        val sendai = deals.first { it.title.contains("仙台") }
        assertEquals(PromoCategory.NEW_ROUTE, sendai.category)
        assertEquals(188, sendai.minPriceHkd)
        assertTrue(sendai.destinationIatas.contains("SDJ"))

        val merch = deals.first { it.title.contains("限定商品") }
        assertEquals(PromoCategory.PARTNER_OTHER, merch.category)
    }

    @Test
    fun parseTravelAlertsHtml_extractsMultipleFaqSectionAccordionAlertsOnSameListingUrl() {
        val html = readFixture("hkexpress_sitecore_alerts_sample.html")
        val alerts = parser.parseTravelAlertsHtml(html, HkExpressWebParser.OFFICIAL_ALERTS_CN_URL, sourceId = 11L)

        assertEquals(2, alerts.size)
        assertTrue(alerts.all { it.category == PromoCategory.TRAVEL_ALERT })
        assertTrue(alerts.all { it.url == HkExpressWebParser.OFFICIAL_ALERTS_CN_URL })
        assertNotNull(alerts[0].publishedAtEpochMs)
        assertNull(alerts[1].publishedAtEpochMs)
    }

    @Test
    fun parseOffersHtml_extractsHeroBannerCarouselAndSkipsBlankArchiveAndSocialBanners() {
        val html = readFixture("hkexpress_sitecore_home_sample.html")
        val deals = parser.parseOffersHtml(html, HkExpressWebParser.OFFICIAL_HOME_CN_URL, sourceId = 12L)

        assertEquals(1, deals.size)
        val seoul = deals.first()
        assertEquals("首尔快闪机票 HKD 88 起", seoul.title)
        assertEquals(PromoCategory.FLASH_SALE, seoul.category)
        assertEquals(88, seoul.minPriceHkd)
        assertTrue(seoul.destinationIatas.containsAll(listOf("ICN", "PUS")))
        assertEquals("https://www.hkexpress.com/zh-cn/offers/seoul-flash-88", seoul.url)
    }

    @Test
    fun extractPromoCode_supportsColonlessCodeAndRejectsStopwords() {
        assertEquals("UOJP26", parser.extractPromoCode("Book now with Code UOJP26 for Japan"))
        assertNull(parser.extractPromoCode("Promo Code ONLY for members"))
        assertNull(parser.extractPromoCode("Code FROM Hong Kong"))
    }

    @Test
    fun parseDates_rejectsSitecoreSentinelDates() {
        assertNull(parser.parsePublishDateEpochMs("0001-01-01T00:00:00Z"))
        assertNull(parser.parsePublishDateEpochMs("1970-01-01"))
        val (start, end) = parser.parseBookingWindow("0001-01-01 to 0001-01-02")
        assertNull(start)
        assertNull(end)
    }
}
