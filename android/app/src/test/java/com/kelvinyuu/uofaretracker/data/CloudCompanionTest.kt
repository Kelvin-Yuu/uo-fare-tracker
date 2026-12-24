package com.kelvinyuu.uofaretracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.source.CloudAggregatorSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.CustomHttpJsonFareProvider
import com.kelvinyuu.uofaretracker.data.source.DemoMockFareProvider
import com.kelvinyuu.uofaretracker.data.source.FareProviderResult
import com.kelvinyuu.uofaretracker.data.source.FareProviderRouter
import com.kelvinyuu.uofaretracker.data.source.SearchApiFareProvider
import com.kelvinyuu.uofaretracker.data.source.SerpApiFareProvider
import com.kelvinyuu.uofaretracker.data.source.SourceFetchResult
import com.kelvinyuu.uofaretracker.data.source.TravelpayoutsFareProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudCompanionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var json: Json
    private lateinit var keyStore: SecureKeyStore
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefsStore: UserPreferencesStore

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        okHttpClient = OkHttpClient()
        json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
        keyStore = SecureKeyStore.createInMemoryForTest()
        prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = prefsScope,
            produceFile = { tempFolder.newFile("cloud_test_prefs.preferences_pb") },
        )
        prefsStore = UserPreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        prefsScope.cancel()
        server.shutdown()
    }

    @Test
    fun cloudAggregatorAdapter_sendsBearerHeader_parsesDeals_handles304And401() = runTest {
        val baseUrl = server.url("/").toString().trimEnd('/')
        keyStore.putSecret(SecureKeyStore.KEY_CLOUD_BASE_URL, baseUrl)
        keyStore.putSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN, "secret-token-xyz")

        val adapter = CloudAggregatorSourceAdapter(okHttpClient, json, keyStore)
        val source = FeedSourceEntity(
            id = 99L,
            name = "Cloud Companion",
            type = FeedSourceType.CLOUD_AGGREGATOR,
            platform = PromoPlatform.WEBSITE,
            url = "$baseUrl/v1/deals?includePartner=1&limit=100",
            etag = "\"etag-1\"",
        )

        // 1) 200 OK with items
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("ETag", "\"etag-2\"")
                .setBody(
                    """
                    {
                      "ok": true,
                      "updatedAtEpochMs": 1780000000000,
                      "count": 1,
                      "items": [
                        {
                          "contentHash": "abc123",
                          "platform": "WEBSITE",
                          "category": "FLASH_SALE",
                          "title": "Japan Flash Sale HK$128",
                          "summary": "Tokyo & Osaka from HK$128",
                          "url": "https://www.hkexpress.com/zh-cn/offers/jp",
                          "minPriceLabel": "HK$128",
                          "minPriceHkd": 128,
                          "fareTierHint": "ULTRA_LITE",
                          "promoCode": "UOJP",
                          "destinationIatas": ["NRT", "KIX"],
                          "publishedAtEpochMs": 1780000000000
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val okResult = adapter.fetch(source)
        assertTrue(okResult is SourceFetchResult.Updated)
        val updated = okResult as SourceFetchResult.Updated
        assertEquals("\"etag-2\"", updated.etag)
        assertEquals(1, updated.drafts.size)
        val draft = updated.drafts.first()
        assertEquals("Japan Flash Sale HK$128", draft.title)
        assertEquals(PromoCategory.FLASH_SALE, draft.category)
        assertEquals(UoFareTier.ULTRA_LITE, draft.fareTierHint)
        assertEquals(listOf("NRT", "KIX"), draft.destinationIatas)

        val req1 = server.takeRequest()
        assertEquals("Bearer secret-token-xyz", req1.getHeader("Authorization"))
        assertEquals("\"etag-1\"", req1.getHeader("If-None-Match"))
        assertEquals("/v1/deals", req1.requestUrl?.encodedPath)

        // 2) 304 Not Modified
        server.enqueue(MockResponse().setResponseCode(304))
        val notModResult = adapter.fetch(source.copy(etag = "\"etag-2\""))
        assertTrue(notModResult is SourceFetchResult.NotModified)
        server.takeRequest()

        // 3) 401 Unauthorized
        server.enqueue(MockResponse().setResponseCode(401))
        val unauthResult = adapter.fetch(source)
        assertTrue(unauthResult is SourceFetchResult.Failure)
        assertEquals(401, (unauthResult as SourceFetchResult.Failure).code)
        server.takeRequest()
    }

    @Test
    fun cloudAggregatorAdapter_testConnectionAndTriggerSync() = runTest {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val adapter = CloudAggregatorSourceAdapter(okHttpClient, json, keyStore)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"ok":true,"count":42,"items":[]}"""),
        )
        val testRes = adapter.testConnection(baseUrl, "tok-1")
        assertTrue(testRes.isSuccess)
        assertEquals(42, testRes.getOrNull())
        val reqTest = server.takeRequest()
        assertEquals("GET", reqTest.method)
        assertEquals("Bearer tok-1", reqTest.getHeader("Authorization"))
        assertEquals("1", reqTest.requestUrl?.queryParameter("limit"))

        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"ok":true,"sourcesChecked":4,"sourcesSucceeded":4,"newDeals":7,"updatedDeals":1,"errors":[]}"""),
        )
        val syncRes = adapter.triggerRemoteSync(baseUrl, "tok-1")
        assertTrue(syncRes.isSuccess)
        assertEquals(7, syncRes.getOrNull())
        val reqSync = server.takeRequest()
        assertEquals("POST", reqSync.method)
        assertEquals("/v1/sync", reqSync.requestUrl?.encodedPath)
        assertEquals("Bearer tok-1", reqSync.getHeader("Authorization"))
    }

    @Test
    fun customHttpJsonFareProvider_cloudProxyAndRouterAutoFallback() = runTest {
        val baseUrl = server.url("/").toString().trimEnd('/')
        keyStore.putSecret(SecureKeyStore.KEY_CLOUD_BASE_URL, baseUrl)
        keyStore.putSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN, "cloud-fare-tok")
        keyStore.putSecret(SecureKeyStore.KEY_TRAVELPAYOUTS, "tp-tok")
        prefsStore.setCloudFareProxyEnabled(true)

        val customProvider = CustomHttpJsonFareProvider(okHttpClient, json, keyStore, prefsStore)
        val serpProvider = SerpApiFareProvider(okHttpClient, json, keyStore, server.url("/serp").toString())
        val searchProvider = SearchApiFareProvider(okHttpClient, json, keyStore, server.url("/search").toString())
        val tpProvider = TravelpayoutsFareProvider(okHttpClient, json, keyStore, server.url("/tp").toString())
        val router = FareProviderRouter(
            serpApiFareProvider = serpProvider,
            searchApiFareProvider = searchProvider,
            travelpayoutsFareProvider = tpProvider,
            customHttpJsonFareProvider = customProvider,
            demoMockFareProvider = DemoMockFareProvider(),
            userPreferencesStore = prefsStore,
        )

        val route = WatchedRouteEntity(
            id = 1L,
            originIata = "HKG",
            destinationIata = "NRT",
            departDateIso = "2026-07-10",
            targetPriceMinor = 800_00L,
            currencyCode = CurrencyCode.HKD,
            providerPreference = FareProviderOption.AUTO.code,
        )

        // 1) Cloud proxy succeeds first in AUTO mode
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "priceMinor": 64000,
                  "price": 640.0,
                  "currency": "HKD",
                  "flightNumber": "UO624",
                  "departDate": "2026-07-10",
                  "provider": "CloudCache(SerpApi)",
                  "cached": true
                }
                """.trimIndent(),
            ),
        )

        val cloudHit = router.fetchFare(route)
        assertTrue(cloudHit is FareProviderResult.Success)
        val cloudQuote = (cloudHit as FareProviderResult.Success).quote
        assertEquals("CloudCache(SerpApi)", cloudQuote.providerName)
        assertEquals(640_00L, cloudQuote.priceMinor)
        assertEquals("UO624", cloudQuote.flightNumber)

        val reqCloud = server.takeRequest()
        assertEquals("/v1/fares", reqCloud.requestUrl?.encodedPath)
        assertEquals("Bearer cloud-fare-tok", reqCloud.getHeader("Authorization"))

        // 2) Cloud proxy fails -> AUTO mode falls back to Travelpayouts
        server.enqueue(MockResponse().setResponseCode(502))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data": [{"price": 710, "airline": "UO", "flight_number": "622"}]}""",
            ),
        )

        val fallbackRes = router.fetchFare(route)
        assertTrue(fallbackRes is FareProviderResult.Success)
        assertEquals("Travelpayouts", (fallbackRes as FareProviderResult.Success).quote.providerName)
        assertEquals(710_00L, fallbackRes.quote.priceMinor)
    }
}
