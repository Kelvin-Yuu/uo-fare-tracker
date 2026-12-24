package com.kelvinyuu.uofaretracker.core.domain

import com.kelvinyuu.uofaretracker.core.domain.calculator.PromoDeduplicator
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class PromoDeduplicatorTest {

    @Test
    fun `same deal with tracking params trailing slash and punctuation variance produces identical SHA-256`() {
        val morningHkt = ZonedDateTime.parse("2026-08-01T10:00:00+08:00").toInstant().toEpochMilli()
        val eveningHkt = ZonedDateTime.parse("2026-08-01T22:30:00+08:00").toInstant().toEpochMilli()

        val hashA = PromoDeduplicator.computeContentHash(
            url = "https://www.hkexpress.com/zh-hk/offers/japan-flash-sale/?utm_source=wechat&utm_medium=social#top",
            title = "【限时闪促】日本航线单程 HK\$68 起！",
            saleStartEpochMs = morningHkt,
        )
        val hashB = PromoDeduplicator.computeContentHash(
            url = "http://WWW.HKEXPRESS.COM/zh-hk/offers/japan-flash-sale?fbclid=xyz123",
            title = "限时闪促 日本航线单程 HK\$68 起",
            saleStartEpochMs = eveningHkt,
        )

        assertEquals(64, hashA.length)
        assertEquals(hashA, hashB)
    }

    @Test
    fun `same title and url on different booking days produce distinct hashes`() {
        val day1 = ZonedDateTime.parse("2026-08-01T10:00:00+08:00").toInstant().toEpochMilli()
        val day2 = ZonedDateTime.parse("2026-08-02T10:00:00+08:00").toInstant().toEpochMilli()

        val hashDay1 = PromoDeduplicator.computeContentHash(
            url = "https://www.hkexpress.com/zh-hk/offers/weekly-flash",
            title = "每周闪促",
            saleStartEpochMs = day1,
        )
        val hashDay2 = PromoDeduplicator.computeContentHash(
            url = "https://www.hkexpress.com/zh-hk/offers/weekly-flash",
            title = "每周闪促",
            saleStartEpochMs = day2,
        )

        assertNotEquals(hashDay1, hashDay2)
    }

    @Test
    fun `meaningful query params are preserved and sorted canonically`() {
        val norm1 = PromoDeduplicator.normalizeUrl("https://www.hkexpress.com/zh-hk/offers?route=NRT&tier=lite&utm_campaign=fall")
        val norm2 = PromoDeduplicator.normalizeUrl("https://www.hkexpress.com/zh-hk/offers/?tier=lite&route=NRT&ref=app")
        assertEquals("https://www.hkexpress.com/zh-hk/offers?route=NRT&tier=lite", norm1)
        assertEquals(norm1, norm2)
    }

    @Test
    fun `deduplicateDrafts preserves first occurrence and removes duplicates`() {
        val ts = ZonedDateTime.parse("2026-09-10T11:00:00+08:00").toInstant().toEpochMilli()
        val first = PromoDealDraft(
            platform = PromoPlatform.WEBSITE,
            category = PromoCategory.FLASH_SALE,
            title = "日本机票 HK\$88 起",
            url = "https://www.hkexpress.com/zh-hk/offers/jp88/",
            publishedAtEpochMs = ts,
            minPriceLabel = "HK\$88 起",
        )
        val duplicate = first.copy(
            url = "https://www.hkexpress.com/zh-hk/offers/jp88?utm_source=xhs",
            title = "【日本机票 HK\$88 起】",
            minPriceLabel = null,
        )
        val distinct = first.copy(
            title = "韩国航线新开航",
            category = PromoCategory.NEW_ROUTE,
            url = "https://www.hkexpress.com/zh-hk/offers/kr-new",
        )

        val result = PromoDeduplicator.deduplicateDrafts(listOf(first, duplicate, distinct))
        assertEquals(2, result.size)
        assertEquals("HK\$88 起", result[0].minPriceLabel)
        assertEquals(PromoCategory.NEW_ROUTE, result[1].category)
    }

    @Test
    fun `canonicalLocaleAgnosticUrl strips locale prefix and ignores listing pages`() {
        val hk = PromoDeduplicator.canonicalLocaleAgnosticUrl(
            "https://www.hkexpress.com/zh-hk/offers/japan-flash?icid=hero&utm_source=web",
        )
        val cn = PromoDeduplicator.canonicalLocaleAgnosticUrl(
            "https://www.hkexpress.com/zh-cn/offers/japan-flash/",
        )
        assertEquals("https://www.hkexpress.com/offers/japan-flash", hk)
        assertEquals(hk, cn)

        assertNull(PromoDeduplicator.canonicalLocaleAgnosticUrl("https://www.hkexpress.com/zh-cn/offers"))
        assertNull(PromoDeduplicator.canonicalLocaleAgnosticUrl("https://www.hkexpress.com/zh-hk/plan-your-trip/travel-alerts"))
        assertNull(PromoDeduplicator.canonicalLocaleAgnosticUrl("https://www.hkexpress.com/zh-cn"))
    }

    @Test
    fun `deduplicateDrafts prefers Simplified Chinese over Traditional Chinese for same canonical path`() {
        val hkDraft = PromoDealDraft(
            platform = PromoPlatform.WEBSITE,
            category = PromoCategory.FLASH_SALE,
            title = "日本限時閃促",
            url = "https://www.hkexpress.com/zh-hk/offers/japan-flash",
        )
        val cnDraft = PromoDealDraft(
            platform = PromoPlatform.WEBSITE,
            category = PromoCategory.FLASH_SALE,
            title = "日本限时闪促",
            url = "https://www.hkexpress.com/zh-cn/offers/japan-flash",
        )

        val deduped = PromoDeduplicator.deduplicateDrafts(listOf(hkDraft, cnDraft))
        assertEquals(1, deduped.size)
        assertTrue(PromoDeduplicator.isSimplifiedChineseUrl(deduped[0].url))
        assertEquals("日本限时闪促", deduped[0].title)
        assertFalse(PromoDeduplicator.isSimplifiedChineseUrl(hkDraft.url))
    }
}
