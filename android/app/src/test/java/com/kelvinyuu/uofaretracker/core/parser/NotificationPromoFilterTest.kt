package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotificationPromoFilterTest {

    private lateinit var webParser: HkExpressWebParser

    @Before
    fun setUp() {
        webParser = HkExpressWebParser(Json { ignoreUnknownKeys = true })
    }

    @Test
    fun isMonitoredPackage_andDetectPlatform_matchExpectedPackages() {
        assertTrue(NotificationPromoFilter.isMonitoredPackage("com.hkexpress.app"))
        assertTrue(NotificationPromoFilter.isMonitoredPackage("com.tencent.mm"))
        assertTrue(NotificationPromoFilter.isMonitoredPackage("com.xingin.xhs"))
        assertFalse(NotificationPromoFilter.isMonitoredPackage("com.whatsapp"))

        assertEquals(PromoPlatform.WEBSITE, NotificationPromoFilter.detectPlatform("com.hkexpress.app"))
        assertEquals(PromoPlatform.WECHAT_SERVICE, NotificationPromoFilter.detectPlatform("com.tencent.mm"))
        assertEquals(PromoPlatform.XIAOHONGSHU, NotificationPromoFilter.detectPlatform("com.xingin.xhs"))
    }

    @Test
    fun filterAndBuildDraft_ignoresUnrelatedWeChatMessages_andAcceptsUoPromo() {
        val unrelated = NotificationPromoFilter.filterAndBuildDraft(
            packageName = "com.tencent.mm",
            title = "张三",
            text = "今晚吃什么？",
            bigText = null,
            includePartnerOffers = false,
            postedAtEpochMs = 1_780_000_000_000L,
            parser = webParser,
        )
        assertNull(unrelated)

        val promo = NotificationPromoFilter.filterAndBuildDraft(
            packageName = "com.xingin.xhs",
            title = "香港快运闪促！",
            text = "香港直飞东京 NRT 单程 HK$88起",
            bigText = "香港快运 HK Express 东京 NRT 闪促 HK$88起，优惠码 UO88GO",
            includePartnerOffers = false,
            postedAtEpochMs = 1_780_000_000_000L,
            parser = webParser,
        )
        assertNotNull(promo)
        assertEquals(PromoPlatform.XIAOHONGSHU, promo!!.platform)
        assertEquals(PromoCategory.FLASH_SALE, promo.category)
        assertEquals(88, promo.minPriceHkd)
        assertEquals("UO88GO", promo.promoCode)
        assertTrue(promo.destinationIatas.contains("NRT"))
    }

    @Test
    fun filterAndBuildDraft_respectsIncludePartnerOffersFlag() {
        val partnerSkipped = NotificationPromoFilter.filterAndBuildDraft(
            packageName = "com.hkexpress.app",
            title = "Klook 景点门票合作优惠",
            text = "香港快运会员专属 Klook 优惠",
            bigText = null,
            includePartnerOffers = false,
            postedAtEpochMs = 1_780_000_000_000L,
            parser = webParser,
        )
        assertNull(partnerSkipped)

        val partnerIncluded = NotificationPromoFilter.filterAndBuildDraft(
            packageName = "com.hkexpress.app",
            title = "Klook 景点门票合作优惠",
            text = "香港快运会员专属 Klook 优惠",
            bigText = null,
            includePartnerOffers = true,
            postedAtEpochMs = 1_780_000_000_000L,
            parser = webParser,
        )
        assertNotNull(partnerIncluded)
        assertEquals(PromoCategory.PARTNER_OTHER, partnerIncluded!!.category)
    }

    @Test
    fun shouldSendSecondaryAlert_respectsWatchedAirportsAndAlertToggle() {
        val nrtDraft = NotificationPromoFilter.filterAndBuildDraft(
            packageName = "com.tencent.mm",
            title = "HK Express 东京闪促",
            text = "香港飞东京 NRT 单程 HK$98起",
            bigText = null,
            includePartnerOffers = false,
            postedAtEpochMs = 1_780_000_000_000L,
            parser = webParser,
        )!!

        assertFalse(
            NotificationPromoFilter.shouldSendSecondaryAlert(
                draft = nrtDraft,
                watchedAirports = setOf("NRT"),
                alertEnabled = false,
            ),
        )
        assertTrue(
            NotificationPromoFilter.shouldSendSecondaryAlert(
                draft = nrtDraft,
                watchedAirports = setOf("NRT"),
                alertEnabled = true,
            ),
        )
        assertFalse(
            NotificationPromoFilter.shouldSendSecondaryAlert(
                draft = nrtDraft,
                watchedAirports = setOf("KIX"),
                alertEnabled = true,
            ),
        )
    }
}
