package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RssWebhookParserTest {

    private lateinit var json: Json
    private lateinit var webParser: HkExpressWebParser
    private lateinit var parser: RssWebhookParser

    @Before
    fun setUp() {
        json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
        webParser = HkExpressWebParser(json)
        parser = RssWebhookParser(json, webParser)
    }

    @Test
    fun parseRss20_extractsPricePromoCodeTierAndDestinations() {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>HK Express 优惠订阅</title>
                <item>
                  <title>东京大阪快闪机票 HK$88起！优惠码 UOFLASH26</title>
                  <link>https://example.com/deals/tokyo-osaka</link>
                  <description><![CDATA[<p>香港直飞 NRT / KIX，轻便飞 Ultra Lite 单程只需 HK$88起！</p>]]></description>
                  <pubDate>Mon, 15 Jul 2026 09:20:00 +0800</pubDate>
                  <enclosure url="https://example.com/img/promo.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title>香港快运重要出行提示：台风航班变动安排</title>
                  <link>/zh-cn/alerts/typhoon</link>
                  <description>受台风影响，部分航班可能延误。</description>
                  <pubDate>2026-07-16T08:00:00Z</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val drafts = parser.parseFeed(
            rawBody = rssXml,
            sourceType = FeedSourceType.RSS,
            baseUrl = "https://www.hkexpress.com",
            sourceId = 12L,
        )

        assertEquals(2, drafts.size)

        val deal = drafts[0]
        assertEquals(PromoPlatform.COMMUNITY_RSS, deal.platform)
        assertEquals(PromoCategory.FLASH_SALE, deal.category)
        assertEquals("HK$88起", deal.minPriceLabel)
        assertEquals(88, deal.minPriceHkd)
        assertEquals(UoFareTier.ULTRA_LITE, deal.fareTierHint)
        assertEquals("UOFLASH26", deal.promoCode)
        assertTrue(deal.destinationIatas.containsAll(listOf("NRT", "KIX")))
        assertEquals("https://example.com/img/promo.jpg", deal.imageUrl)
        assertNotNull(deal.publishedAtEpochMs)
        assertEquals(12L, deal.sourceId)

        val alert = drafts[1]
        assertEquals(PromoCategory.TRAVEL_ALERT, alert.category)
        assertEquals("https://www.hkexpress.com/zh-cn/alerts/typhoon", alert.url)
        assertNotNull(alert.publishedAtEpochMs)
    }

    @Test
    fun parseAtom10_extractsEntriesCorrectly() {
        val atomXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>UO Deals Atom</title>
              <entry>
                <title>全新航线开通：香港直飞福冈 FUK 单程 HK$128起</title>
                <link rel="alternate" href="https://example.com/atom/fuk" />
                <summary>全新直飞福冈航线正式开航，Essential 随心飞同步特惠。</summary>
                <published>2026-08-01T10:00:00+08:00</published>
              </entry>
            </feed>
        """.trimIndent()

        val drafts = parser.parseFeed(
            rawBody = atomXml,
            sourceType = FeedSourceType.RSS,
            baseUrl = "https://example.com",
        )

        assertEquals(1, drafts.size)
        val entry = drafts[0]
        assertEquals(PromoCategory.NEW_ROUTE, entry.category)
        assertEquals(128, entry.minPriceHkd)
        assertEquals(UoFareTier.ESSENTIAL, entry.fareTierHint)
        assertTrue(entry.destinationIatas.contains("FUK"))
        assertEquals("https://example.com/atom/fuk", entry.url)
        assertNotNull(entry.publishedAtEpochMs)
    }

    @Test
    fun parseWebhookJson_handlesTopLevelArrayAndWrappedItemsObject() {
        val arrayJson = """
            [
              {
                "title": "首尔釜山周末闪促 HK$68起",
                "summary": "输入优惠码 UOSEOUL26 享折上折，前往 ICN 及 PUS",
                "url": "https://example.com/wh/1",
                "publishedAt": 1784100000000
              }
            ]
        """.trimIndent()

        val arrayDrafts = parser.parseFeed(arrayJson, FeedSourceType.WEBHOOK)
        assertEquals(1, arrayDrafts.size)
        assertEquals(68, arrayDrafts[0].minPriceHkd)
        assertEquals("UOSEOUL26", arrayDrafts[0].promoCode)
        assertTrue(arrayDrafts[0].destinationIatas.containsAll(listOf("ICN", "PUS")))

        val wrappedJson = """
            {
              "items": [
                {
                  "title": "台北台中限定优惠",
                  "description": "经济飞 Lite 单程 HK$150起",
                  "link": "https://example.com/wh/2"
                }
              ]
            }
        """.trimIndent()

        val wrappedDrafts = parser.parseFeed(wrappedJson, FeedSourceType.WEBHOOK)
        assertEquals(1, wrappedDrafts.size)
        assertEquals(150, wrappedDrafts[0].minPriceHkd)
        assertEquals(UoFareTier.LITE, wrappedDrafts[0].fareTierHint)
        assertTrue(wrappedDrafts[0].destinationIatas.containsAll(listOf("TPE", "RMQ")))
    }
}
