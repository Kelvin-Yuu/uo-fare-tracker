package com.kelvinyuu.uofaretracker.data

import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.network.ConditionalHttpClient
import com.kelvinyuu.uofaretracker.core.network.ExchangeRateApi
import com.kelvinyuu.uofaretracker.core.network.HttpFetchResult
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.data.source.HkExpressOfficialSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.SourceFetchResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetworkAndSourceAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var json: Json

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        okHttpClient = OkHttpClient()
        json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun conditionalHttpClient_sendsConditionalHeadersAndHandles304() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"etag-v1\"")
                .addHeader("Last-Modified", "Wed, 01 May 2026 08:00:00 GMT")
                .setBody("<html>ok</html>"),
        )
        server.enqueue(MockResponse().setResponseCode(304))

        val client = ConditionalHttpClient(okHttpClient)
        val url = server.url("/zh-hk/offers").toString()

        val first = client.fetch(url)
        assertTrue(first is HttpFetchResult.Modified)
        val modified = first as HttpFetchResult.Modified
        assertEquals("\"etag-v1\"", modified.etag)
        assertEquals("Wed, 01 May 2026 08:00:00 GMT", modified.lastModified)

        val second = client.fetch(url, etag = modified.etag, lastModified = modified.lastModified)
        assertTrue(second is HttpFetchResult.NotModified)

        val firstReq = server.takeRequest()
        assertTrue(firstReq.getHeader("User-Agent")?.contains("UoFareTracker") == true)
        val secondReq = server.takeRequest()
        assertEquals("\"etag-v1\"", secondReq.getHeader("If-None-Match"))
        assertEquals("Wed, 01 May 2026 08:00:00 GMT", secondReq.getHeader("If-Modified-Since"))
    }

    @Test
    fun exchangeRateApi_parsesSuccessAndFallsBackOnHttpError() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "result": "success",
                      "base_code": "HKD",
                      "time_last_update_unix": 1780000000,
                      "rates": {"HKD": 1.0, "CNY": 0.915, "MOP": 1.031}
                    }
                    """.trimIndent(),
                ),
        )
        server.enqueue(MockResponse().setResponseCode(503))

        val api = ExchangeRateApi(okHttpClient, json)
        val endpoint = server.url("/v6/latest/HKD").toString()

        val live = api.fetchHkdRates(endpoint)
        assertFalse(live.isFallback)
        assertEquals(0.915, live.cnyPerHkd, 0.0001)
        assertEquals(1.031, live.mopPerHkd, 0.0001)
        assertEquals(1_780_000_000_000L, live.updatedAtEpochMillis)

        val fallback = api.fetchHkdRates(endpoint)
        assertTrue(fallback.isFallback)
        assertEquals(ExchangeRateApi.DEFAULT_CNY_PER_HKD, fallback.cnyPerHkd, 0.0001)
        assertEquals(ExchangeRateApi.DEFAULT_MOP_PER_HKD, fallback.mopPerHkd, 0.0001)
    }

    @Test
    fun hkExpressOfficialSourceAdapter_fetchesAndParsesFixtureOffers() = runTest {
        val html = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/hkexpress_offers_sample.html"),
        ).bufferedReader().use { it.readText() }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"offers-v2\"")
                .setBody(html),
        )

        val adapter = HkExpressOfficialSourceAdapter(
            httpClient = ConditionalHttpClient(okHttpClient),
            webParser = HkExpressWebParser(json),
        )
        val source = FeedSourceEntity(
            id = 1L,
            name = "HK Express 官网优惠 (香港)",
            type = FeedSourceType.OFFICIAL_OFFERS_HK,
            platform = PromoPlatform.WEBSITE,
            url = server.url("/zh-hk/offers").toString(),
        )

        val result = adapter.fetch(source)
        assertTrue(result is SourceFetchResult.Updated)
        val updated = result as SourceFetchResult.Updated
        assertEquals("\"offers-v2\"", updated.etag)
        assertTrue(updated.drafts.any { it.category == PromoCategory.FLASH_SALE })
        assertTrue(updated.drafts.any { it.category == PromoCategory.NEW_ROUTE })
        assertTrue(updated.drafts.any { it.category == PromoCategory.TRAVEL_ALERT })
        assertTrue(updated.drafts.any { it.category == PromoCategory.PARTNER_OTHER })
    }

    @Test
    fun hkExpressOfficialSourceAdapter_fetchesAndParsesSitecoreOffersAndAlerts() = runTest {
        val offersHtml = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/hkexpress_sitecore_offers_sample.html"),
        ).bufferedReader().use { it.readText() }
        val alertsHtml = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("fixtures/hkexpress_sitecore_alerts_sample.html"),
        ).bufferedReader().use { it.readText() }

        server.enqueue(MockResponse().setResponseCode(200).setBody(offersHtml))
        server.enqueue(MockResponse().setResponseCode(200).setBody(alertsHtml))

        val adapter = HkExpressOfficialSourceAdapter(
            httpClient = ConditionalHttpClient(okHttpClient),
            webParser = HkExpressWebParser(json),
        )

        val cnOffersSource = FeedSourceEntity(
            id = 2L,
            name = "HK Express 官网优惠（简体中文）",
            type = FeedSourceType.OFFICIAL_OFFERS_CN,
            platform = PromoPlatform.WEBSITE,
            url = server.url("/zh-cn/offers").toString(),
        )
        val offersResult = adapter.fetch(cnOffersSource) as SourceFetchResult.Updated
        assertEquals(4, offersResult.drafts.size)
        assertTrue(offersResult.drafts.any { it.promoCode == "UOJP26" })

        val alertsSource = FeedSourceEntity(
            id = 3L,
            name = "HK Express 重要出行通告",
            type = FeedSourceType.OFFICIAL_ALERTS,
            platform = PromoPlatform.WEBSITE,
            url = server.url("/zh-cn/plan-your-trip/travel-alerts").toString(),
        )
        val alertsResult = adapter.fetch(alertsSource) as SourceFetchResult.Updated
        assertEquals(2, alertsResult.drafts.size)
        assertTrue(alertsResult.drafts.all { it.category == PromoCategory.TRAVEL_ALERT })
    }
}
