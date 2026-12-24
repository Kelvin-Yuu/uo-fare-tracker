package com.kelvinyuu.uofaretracker

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.source.CustomHttpJsonFareProvider
import com.kelvinyuu.uofaretracker.data.source.DemoMockFareProvider
import com.kelvinyuu.uofaretracker.data.source.FareProviderResult
import com.kelvinyuu.uofaretracker.data.source.FareProviderRouter
import com.kelvinyuu.uofaretracker.data.source.SearchApiFareProvider
import com.kelvinyuu.uofaretracker.data.source.SerpApiFareProvider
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FareProvidersTest {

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
            produceFile = { tempFolder.newFile("test_prefs.preferences_pb") },
        )
        prefsStore = UserPreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        prefsScope.cancel()
        server.shutdown()
    }

    @Test
    fun serpApi_supportsOneWayRoundTripMultiCityMultiAirportAndFlightFilter() = runTest {
        keyStore.putSecret(SecureKeyStore.KEY_SERP_API, "serp-secret-123")
        val provider = SerpApiFareProvider(
            okHttpClient = okHttpClient,
            json = json,
            secureKeyStore = keyStore,
            baseUrl = server.url("/search.json").toString(),
        )

        // 1) Round-trip + Tokyo All Airports + flight filter UO624
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "search_metadata": {"google_flights_url": "https://www.google.com/travel/flights/test"},
                  "best_flights": [
                    {"price": 690, "flights": [{"flight_number": "UO 622"}]},
                    {"price": 788, "flights": [{"flight_number": "UO 624"}]}
                  ]
                }
                """.trimIndent(),
            ),
        )
        val rtRoute = WatchedRouteEntity(
            id = 1L,
            originIata = "HKG",
            destinationIata = AirportGroupCatalog.CODE_TOKYO_ALL,
            isRoundTrip = true,
            tripType = WatchTripType.ROUND_TRIP,
            departDateIso = "2026-07-10",
            returnDateIso = "2026-07-15",
            outboundFlightNumber = "uo 624",
            targetPriceMinor = 850_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val rtRes = provider.fetchLowestFare(rtRoute)
        assertTrue(rtRes is FareProviderResult.Success)
        val rtQuote = (rtRes as FareProviderResult.Success).quote
        assertEquals(788_00L, rtQuote.priceMinor)
        assertEquals("UO624", rtQuote.flightNumber)

        val rtReq = server.takeRequest()
        assertEquals("1", rtReq.requestUrl?.queryParameter("type"))
        assertEquals("NRT,HND", rtReq.requestUrl?.queryParameter("arrival_id"))
        assertEquals("UO", rtReq.requestUrl?.queryParameter("include_airlines"))

        // 2) One-way
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"other_flights": [{"price": 328, "flights": [{"flight_number": "UO558"}]}]}""",
            ),
        )
        val owRoute = WatchedRouteEntity(
            id = 2L,
            originIata = "HKG",
            destinationIata = "DAD",
            isRoundTrip = false,
            tripType = WatchTripType.ONE_WAY,
            departDateIso = "2026-06-14",
            targetPriceMinor = 380_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val owRes = provider.fetchLowestFare(owRoute)
        assertTrue(owRes is FareProviderResult.Success)
        assertEquals(328_00L, (owRes as FareProviderResult.Success).quote.priceMinor)
        val owReq = server.takeRequest()
        assertEquals("2", owReq.requestUrl?.queryParameter("type"))

        // 3) Multi-city
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"best_flights": [{"price": 1040, "flights": [{"flight_number": "UO646"}]}]}""",
            ),
        )
        val mcRoute = WatchedRouteEntity(
            id = 3L,
            originIata = "HKG",
            destinationIata = "KIX",
            isRoundTrip = false,
            tripType = WatchTripType.MULTI_CITY,
            legsJson = FarePriceAnalyzer.encodeLegs(
                listOf(
                    WatchedRouteLeg("HKG", "NRT", "2026-08-05"),
                    WatchedRouteLeg("KIX", "HKG", "2026-08-12"),
                ),
            ),
            targetPriceMinor = 1100_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val mcRes = provider.fetchLowestFare(mcRoute)
        assertTrue(mcRes is FareProviderResult.Success)
        assertEquals(1040_00L, (mcRes as FareProviderResult.Success).quote.priceMinor)
        val mcReq = server.takeRequest()
        assertEquals("3", mcReq.requestUrl?.queryParameter("type"))
        val multiCityJson = mcReq.requestUrl?.queryParameter("multi_city_json").orEmpty()
        assertTrue(multiCityJson.contains("NRT"))
        assertTrue(multiCityJson.contains("KIX"))
    }

    @Test
    fun searchApi_usesCalendarEngineForFlexibleDates() = runTest {
        keyStore.putSecret(SecureKeyStore.KEY_SEARCH_API, "search-key")
        val provider = SearchApiFareProvider(
            okHttpClient = okHttpClient,
            json = json,
            secureKeyStore = keyStore,
            baseUrl = server.url("/api/v1/search").toString(),
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "calendar": [
                    {"departure": "2026-06-10", "price": 420},
                    {"departure": "2026-06-14", "price": 310}
                  ]
                }
                """.trimIndent(),
            ),
        )

        val route = WatchedRouteEntity(
            id = 4L,
            originIata = "HKG",
            destinationIata = "DAD",
            isRoundTrip = false,
            isFlexibleDate = true,
            flexibleMonthIso = "2026-06",
            tripType = WatchTripType.ONE_WAY,
            targetPriceMinor = 350_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val res = provider.fetchLowestFare(route)
        assertTrue(res is FareProviderResult.Success)
        val quote = (res as FareProviderResult.Success).quote
        assertEquals(310_00L, quote.priceMinor)
        assertEquals("2026-06-14", quote.departDateIso)
        val req = server.takeRequest()
        assertEquals("google_flights_calendar", req.requestUrl?.queryParameter("engine"))
    }

    @Test
    fun travelpayouts_expandsMultiAirportGroupAndSelectsLowestUoFare() = runTest {
        keyStore.putSecret(SecureKeyStore.KEY_TRAVELPAYOUTS, "tp-token")
        val provider = TravelpayoutsFareProvider(
            okHttpClient = okHttpClient,
            json = json,
            secureKeyStore = keyStore,
            baseUrl = server.url("/aviasales/v3/prices_for_dates").toString(),
        )

        // First request: HKG -> BKK
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data": [{"price": 620, "airline": "UO", "flight_number": "704", "departure_at": "2026-07-01"}]}""",
            ),
        )
        // Second request: HKG -> DMK
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data": [{"price": 540, "airline": "UO", "flight_number": "708", "departure_at": "2026-07-01"}]}""",
            ),
        )

        val route = WatchedRouteEntity(
            id = 5L,
            originIata = "HKG",
            destinationIata = AirportGroupCatalog.CODE_BANGKOK_ALL,
            isRoundTrip = true,
            tripType = WatchTripType.ROUND_TRIP,
            departDateIso = "2026-07-01",
            returnDateIso = "2026-07-06",
            targetPriceMinor = 600_00L,
            currencyCode = CurrencyCode.HKD,
        )
        val res = provider.fetchLowestFare(route)
        assertTrue(res is FareProviderResult.Success)
        val quote = (res as FareProviderResult.Success).quote
        assertEquals(540_00L, quote.priceMinor)
        assertEquals("UO708", quote.flightNumber)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun demoMock_andQuotaGuardInRouter_behaveCorrectly() = runTest {
        val demoProvider = DemoMockFareProvider()
        val demoItems = demoProvider.buildDemoRoutesWithSnapshots(nowEpochMs = 1_700_000_000_000L)
        assertEquals(3, demoItems.size)
        assertTrue(demoItems.all { it.first.providerPreference == FareProviderOption.DEMO_MOCK.code })
        assertTrue(demoItems.all { it.second.size == 7 })

        keyStore.putSecret(SecureKeyStore.KEY_SERP_API, "serp-secret")
        keyStore.putSecret(SecureKeyStore.KEY_TRAVELPAYOUTS, "tp-token")

        val serpProvider = SerpApiFareProvider(okHttpClient, json, keyStore, server.url("/serp").toString())
        val searchProvider = SearchApiFareProvider(okHttpClient, json, keyStore, server.url("/search").toString())
        val tpProvider = TravelpayoutsFareProvider(okHttpClient, json, keyStore, server.url("/tp").toString())
        val customProvider = CustomHttpJsonFareProvider(okHttpClient, json, keyStore, prefsStore)

        val router = FareProviderRouter(
            serpApiFareProvider = serpProvider,
            searchApiFareProvider = searchProvider,
            travelpayoutsFareProvider = tpProvider,
            customHttpJsonFareProvider = customProvider,
            demoMockFareProvider = demoProvider,
            userPreferencesStore = prefsStore,
        )

        // Set quota to 1 used out of 1 limit -> SERP_API should be blocked with quotaLimited = true
        prefsStore.setSerpApiQuotaLimit(1)
        prefsStore.setSerpApiUsedCount(1)

        val explicitSerpRoute = WatchedRouteEntity(
            id = 10L,
            originIata = "HKG",
            destinationIata = "NRT",
            providerPreference = FareProviderOption.SERP_API.code,
            targetPriceMinor = 800_00L,
        )
        val blocked = router.fetchFare(explicitSerpRoute)
        assertTrue(blocked is FareProviderResult.Unavailable)
        assertTrue((blocked as FareProviderResult.Unavailable).quotaLimited)
        assertEquals(0, server.requestCount)

        // In AUTO mode, quota-limited SERP_API/SEARCH_API should fall back to TRAVELPAYOUTS
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data": [{"price": 750, "airline": "UO", "flight_number": "624"}]}""",
            ),
        )
        val autoRoute = WatchedRouteEntity(
            id = 11L,
            originIata = "HKG",
            destinationIata = "NRT",
            providerPreference = FareProviderOption.AUTO.code,
            targetPriceMinor = 800_00L,
        )
        val fallbackRes = router.fetchFare(autoRoute)
        assertTrue(fallbackRes is FareProviderResult.Success)
        assertEquals("Travelpayouts", (fallbackRes as FareProviderResult.Success).quote.providerName)
        assertFalse(prefsStore.getSnapshot().serpApiUsedCount > 1)
    }
}
