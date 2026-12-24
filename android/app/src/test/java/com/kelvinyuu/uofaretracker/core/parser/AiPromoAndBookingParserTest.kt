package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiPromoAndBookingParserTest {

    private lateinit var server: MockWebServer
    private lateinit var parser: AiPromoAndBookingParser

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        parser = AiPromoAndBookingParser(
            okHttpClient = OkHttpClient(),
            json = Json {
                ignoreUnknownKeys = true
                isLenient = true
            },
            secureKeyStore = SecureKeyStore.createInMemoryForTest(),
            userPreferencesStore = null,
            context = null,
            internalMarker = Unit,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun extractPromoWithConfig_geminiProtocol_sendsApiKeyHeaderAndParsesJson() = runTest {
        val geminiResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "```json\n{\"title\":\"大阪东京闪促 HK$88起\",\"summary\":\"轻便飞单程优惠\",\"category\":\"FLASH_SALE\",\"platform\":\"XIAOHONGSHU\",\"minPriceLabel\":\"HK$88起\",\"minPriceHkd\":88,\"fareTierHint\":\"ULTRA_LITE\",\"promoCode\":\"UO88WIN\",\"destinationIatas\":[\"KIX\",\"NRT\"],\"travelWindowText\":\"2026-09-01至2026-10-31\",\"url\":\"\"}\n```"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(geminiResponse))

        val config = AiConfigSnapshot(
            protocol = AiProviderProtocol.GEMINI,
            apiKey = "test-gemini-key",
            baseUrl = server.url("/v1beta").toString().trimEnd('/'),
            model = AiPromoAndBookingParser.DEFAULT_GEMINI_MODEL,
        )

        val result = parser.extractPromoWithConfig(
            rawText = "小红书截图OCR：香港快运大阪东京 HK$88起 优惠码 UO88WIN",
            config = config,
        )

        assertTrue(result.isSuccess)
        val extracted = result.getOrThrow()
        assertEquals(AiPromoAndBookingParser.DEFAULT_GEMINI_MODEL, extracted.modelUsed)
        assertEquals(PromoCategory.FLASH_SALE, extracted.draft.category)
        assertEquals(PromoPlatform.XIAOHONGSHU, extracted.draft.platform)
        assertEquals(88, extracted.draft.minPriceHkd)
        assertEquals("UO88WIN", extracted.draft.promoCode)
        assertEquals(UoFareTier.ULTRA_LITE, extracted.draft.fareTierHint)
        assertEquals(listOf("KIX", "NRT"), extracted.draft.destinationIatas)

        val recorded = server.takeRequest()
        assertEquals("test-gemini-key", recorded.getHeader("x-goog-api-key"))
        assertTrue(recorded.path!!.endsWith("/models/gemini-2.5-flash:generateContent"))
    }

    @Test
    fun extractBookingWithConfig_openAiProtocol_sendsBearerTokenAndParsesBooking() = runTest {
        val openAiResponse = """
            {
              "choices": [
                {
                  "message": {
                    "content": "{\"pnr\":\"X9K2LM\",\"detectedFareTier\":\"ESSENTIAL\",\"checkedBagKg\":20,\"totalPaidAmount\":1680.0,\"currency\":\"HKD\",\"segments\":[{\"flightNumber\":\"UO686\",\"originIata\":\"HKG\",\"destinationIata\":\"KIX\",\"departureDateTimeIso\":\"2026-09-10T09:20:00\",\"arrivalDateTimeIso\":\"2026-09-10T14:15:00\"}],\"passengers\":[{\"name\":\"CHAN TAI MAN\",\"fareTier\":\"ESSENTIAL\",\"checkedBagKg\":20}]}"
                  }
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(openAiResponse))

        val config = AiConfigSnapshot(
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            apiKey = "sk-test-openai",
            baseUrl = server.url("/v1").toString().trimEnd('/'),
            model = "gpt-4o-mini",
        )

        val result = parser.extractBookingWithConfig(
            rawText = "Booking Ref X9K2LM UO686 HKG-KIX 2026-09-10 09:20 14:15 CHAN TAI MAN HKD 1680",
            config = config,
        )

        assertTrue(result.isSuccess)
        val extracted = result.getOrThrow()
        assertEquals("gpt-4o-mini", extracted.modelUsed)
        assertEquals("X9K2LM", extracted.draft.pnr)
        assertEquals(UoFareTier.ESSENTIAL, extracted.draft.detectedFareTier)
        assertEquals(20, extracted.draft.checkedBagKg)
        assertEquals(1680.0, extracted.draft.totalPaidAmount!!, 0.01)
        assertEquals(CurrencyCode.HKD, extracted.draft.currency)
        assertEquals(1, extracted.draft.segments.size)
        assertEquals("UO686", extracted.draft.segments[0].flightNumber)
        assertEquals("CHAN TAI MAN", extracted.draft.passengers[0].name)

        val recorded = server.takeRequest()
        assertEquals("Bearer sk-test-openai", recorded.getHeader("Authorization"))
        assertTrue(recorded.path!!.endsWith("/chat/completions"))
    }
}
