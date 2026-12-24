package com.kelvinyuu.uofaretracker.core.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class AiConfigSnapshot(
    val protocol: AiProviderProtocol,
    val apiKey: String,
    val baseUrl: String,
    val model: String,
)

data class AiPromoExtractionResult(
    val draft: PromoDealDraft,
    val modelUsed: String,
)

data class AiBookingExtractionResult(
    val draft: ParsedBookingDraft,
    val modelUsed: String,
)

/**
 * Dual-protocol (Gemini native + OpenAI-compatible) AI parser for HK Express promotions
 * and booking confirmations. Defaults to text-first extraction (using OCR output or pasted text)
 * with optional compressed JPEG multimodal attachment.
 */
@Singleton
class AiPromoAndBookingParser internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val secureKeyStore: SecureKeyStore,
    private val userPreferencesStore: UserPreferencesStore?,
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") internalMarker: Unit,
) {

    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        secureKeyStore: SecureKeyStore,
        userPreferencesStore: UserPreferencesStore,
        @ApplicationContext context: Context,
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        secureKeyStore = secureKeyStore,
        userPreferencesStore = userPreferencesStore,
        context = context,
        internalMarker = Unit,
    )

    suspend fun isConfigured(): Boolean = readConfigSnapshot().apiKey.isNotBlank()

    suspend fun readConfigSnapshot(): AiConfigSnapshot {
        val prefs = requireNotNull(userPreferencesStore) {
            "UserPreferencesStore is required to read AI config"
        }.getSnapshot()
        val protocol = prefs.aiProviderProtocol
        val apiKey = secureKeyStore.getSecret(SecureKeyStore.KEY_AI_API_KEY).orEmpty().trim()
        val savedBaseUrl = secureKeyStore.getSecret(SecureKeyStore.KEY_AI_BASE_URL).orEmpty().trim()
        val savedModel = secureKeyStore.getSecret(SecureKeyStore.KEY_AI_MODEL).orEmpty().trim()

        val defaultBaseUrl = when (protocol) {
            AiProviderProtocol.GEMINI -> DEFAULT_GEMINI_BASE_URL
            AiProviderProtocol.OPENAI_COMPATIBLE -> DEFAULT_OPENAI_BASE_URL
        }
        val defaultModel = when (protocol) {
            AiProviderProtocol.GEMINI -> DEFAULT_GEMINI_MODEL
            AiProviderProtocol.OPENAI_COMPATIBLE -> DEFAULT_OPENAI_MODEL
        }

        return AiConfigSnapshot(
            protocol = protocol,
            apiKey = apiKey,
            baseUrl = savedBaseUrl.ifBlank { defaultBaseUrl }.trimEnd('/'),
            model = savedModel.ifBlank { defaultModel },
        )
    }

    suspend fun extractPromo(
        rawText: String,
        imageUri: Uri? = null,
        includeImageMultimodal: Boolean = false,
    ): Result<AiPromoExtractionResult> {
        val config = readConfigSnapshot()
        val jpegBase64 = if (includeImageMultimodal && imageUri != null) {
            runCatching {
                withContext(Dispatchers.IO) { encodeCompressedJpegBase64(imageUri) }
            }.getOrNull()
        } else {
            null
        }
        return extractPromoWithConfig(rawText, config, jpegBase64)
    }

    suspend fun extractBooking(
        rawText: String,
        imageUri: Uri? = null,
        includeImageMultimodal: Boolean = false,
    ): Result<AiBookingExtractionResult> {
        val config = readConfigSnapshot()
        val jpegBase64 = if (includeImageMultimodal && imageUri != null) {
            runCatching {
                withContext(Dispatchers.IO) { encodeCompressedJpegBase64(imageUri) }
            }.getOrNull()
        } else {
            null
        }
        return extractBookingWithConfig(rawText, config, jpegBase64)
    }

    internal suspend fun extractPromoWithConfig(
        rawText: String,
        config: AiConfigSnapshot,
        jpegBase64: String? = null,
    ): Result<AiPromoExtractionResult> = runCatching {
        require(config.apiKey.isNotBlank()) { "AI API key is not configured" }
        require(rawText.isNotBlank() || !jpegBase64.isNullOrBlank()) {
            "No text or image provided for AI promo extraction"
        }

        val prompt = buildPromoPrompt(rawText)
        val rawCompletion = callModel(config, prompt, jpegBase64)
        val jsonObj = parseJsonObjectFromCompletion(rawCompletion)
        val draft = mapJsonToPromoDraft(jsonObj, rawText)
        AiPromoExtractionResult(
            draft = draft,
            modelUsed = config.model,
        )
    }

    internal suspend fun extractBookingWithConfig(
        rawText: String,
        config: AiConfigSnapshot,
        jpegBase64: String? = null,
    ): Result<AiBookingExtractionResult> = runCatching {
        require(config.apiKey.isNotBlank()) { "AI API key is not configured" }
        require(rawText.isNotBlank() || !jpegBase64.isNullOrBlank()) {
            "No text or image provided for AI booking extraction"
        }

        val prompt = buildBookingPrompt(rawText)
        val rawCompletion = callModel(config, prompt, jpegBase64)
        val jsonObj = parseJsonObjectFromCompletion(rawCompletion)
        val draft = mapJsonToBookingDraft(jsonObj, rawText)
        AiBookingExtractionResult(
            draft = draft,
            modelUsed = config.model,
        )
    }

    private suspend fun callModel(
        config: AiConfigSnapshot,
        prompt: String,
        jpegBase64: String?,
    ): String = withContext(Dispatchers.IO) {
        val request = when (config.protocol) {
            AiProviderProtocol.GEMINI -> buildGeminiRequest(config, prompt, jpegBase64)
            AiProviderProtocol.OPENAI_COMPATIBLE -> buildOpenAiRequest(config, prompt, jpegBase64)
        }

        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("AI API HTTP ${response.code}: ${bodyStr.take(300)}")
            }
            when (config.protocol) {
                AiProviderProtocol.GEMINI -> extractGeminiText(bodyStr)
                AiProviderProtocol.OPENAI_COMPATIBLE -> extractOpenAiText(bodyStr)
            }
        }
    }

    private fun buildGeminiRequest(
        config: AiConfigSnapshot,
        prompt: String,
        jpegBase64: String?,
    ): Request {
        val parts = buildJsonArray {
            add(buildJsonObject { put("text", prompt) })
            if (!jpegBase64.isNullOrBlank()) {
                add(
                    buildJsonObject {
                        put(
                            "inline_data",
                            buildJsonObject {
                                put("mime_type", "image/jpeg")
                                put("data", jpegBase64)
                            },
                        )
                    },
                )
            }
        }
        val payload = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("parts", parts)
                        },
                    )
                },
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                },
            )
        }
        val url = "${config.baseUrl.trimEnd('/')}/models/${config.model}:generateContent"
        return Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("x-goog-api-key", config.apiKey)
            .header("Content-Type", "application/json")
            .build()
    }

    private fun buildOpenAiRequest(
        config: AiConfigSnapshot,
        prompt: String,
        jpegBase64: String?,
    ): Request {
        val userContent: kotlinx.serialization.json.JsonElement = if (!jpegBase64.isNullOrBlank()) {
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", prompt)
                    },
                )
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        put(
                            "image_url",
                            buildJsonObject {
                                put("url", "data:image/jpeg;base64,$jpegBase64")
                            },
                        )
                    },
                )
            }
        } else {
            JsonPrimitive(prompt)
        }

        val payload = buildJsonObject {
            put("model", config.model)
            put("temperature", 0.1)
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", "You are a strict JSON extractor for HK Express travel data. Output only valid JSON.")
                        },
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", userContent)
                        },
                    )
                },
            )
        }
        val url = "${config.baseUrl.trimEnd('/')}/chat/completions"
        return Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .build()
    }

    private fun extractGeminiText(responseBody: String): String {
        val root = json.parseToJsonElement(responseBody) as? JsonObject
            ?: throw IOException("Invalid Gemini JSON response")
        val candidates = root["candidates"] as? JsonArray
            ?: throw IOException("Gemini response missing candidates")
        val first = candidates.firstOrNull() as? JsonObject
            ?: throw IOException("Gemini response has empty candidates")
        val content = first["content"] as? JsonObject
            ?: throw IOException("Gemini response missing content")
        val parts = content["parts"] as? JsonArray
            ?: throw IOException("Gemini response missing parts")
        val text = parts.mapNotNull { (it as? JsonObject)?.get("text") as? JsonPrimitive }
            .mapNotNull { it.contentOrNull }
            .joinToString("\n")
            .trim()
        if (text.isBlank()) throw IOException("Gemini response text is empty")
        return text
    }

    private fun extractOpenAiText(responseBody: String): String {
        val root = json.parseToJsonElement(responseBody) as? JsonObject
            ?: throw IOException("Invalid OpenAI JSON response")
        val choices = root["choices"] as? JsonArray
            ?: throw IOException("OpenAI response missing choices")
        val first = choices.firstOrNull() as? JsonObject
            ?: throw IOException("OpenAI response has empty choices")
        val message = first["message"] as? JsonObject
            ?: throw IOException("OpenAI response missing message")
        val content = (message["content"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (content.isBlank()) throw IOException("OpenAI response content is empty")
        return content
    }

    private fun parseJsonObjectFromCompletion(raw: String): JsonObject {
        val cleaned = stripMarkdownCodeFences(raw)
        val parsed = runCatching { json.parseToJsonElement(cleaned) }.getOrNull()
        if (parsed is JsonObject) return parsed

        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val slice = cleaned.substring(start, end + 1)
            val slicedObj = runCatching { json.parseToJsonElement(slice) as? JsonObject }.getOrNull()
            if (slicedObj != null) return slicedObj
        }
        throw IllegalArgumentException("AI response did not contain a valid JSON object")
    }

    private fun stripMarkdownCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun mapJsonToPromoDraft(obj: JsonObject, rawText: String): PromoDealDraft {
        val title = obj.stringOrNull("title")?.takeIf { it.isNotBlank() }
            ?: rawText.lineSequence().firstOrNull { it.isNotBlank() }?.take(60)
            ?: "HK Express Promo"
        val summary = obj.stringOrNull("summary").orEmpty()
        val category = PromoCategory.fromNameOrDefault(obj.stringOrNull("category"), PromoCategory.FLASH_SALE)
        val platform = PromoPlatform.fromNameOrDefault(obj.stringOrNull("platform"), PromoPlatform.XIAOHONGSHU)
        val minPriceLabel = obj.stringOrNull("minPriceLabel")
        val minPriceHkd = obj.intOrNull("minPriceHkd")
        val fareTierHint = obj.stringOrNull("fareTierHint")?.let { parseFareTier(it) }
        val promoCode = obj.stringOrNull("promoCode")?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        val destinations = (obj["destinationIatas"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase(Locale.US) }
            ?.filter { it.length == 3 }
            ?.distinct()
            .orEmpty()
        val travelWindowText = obj.stringOrNull("travelWindowText")
        val url = obj.stringOrNull("url").orEmpty()

        return PromoDealDraft(
            platform = platform,
            category = category,
            title = title,
            summary = summary,
            url = url,
            minPriceLabel = minPriceLabel,
            minPriceHkd = minPriceHkd,
            fareTierHint = fareTierHint,
            promoCode = promoCode,
            destinationIatas = destinations,
            travelWindowText = travelWindowText,
            rawPayload = rawText.take(2000),
        )
    }

    private fun mapJsonToBookingDraft(obj: JsonObject, rawText: String): ParsedBookingDraft {
        val pnr = obj.stringOrNull("pnr")?.uppercase(Locale.US)?.takeIf { it.length == 6 }
        val globalTier = obj.stringOrNull("detectedFareTier")?.let { parseFareTier(it) }
        val globalBagKg = obj.intOrNull("checkedBagKg")
        val totalPaidAmount = obj.doubleOrNull("totalPaidAmount")
        val currency = obj.stringOrNull("currency")?.let { CurrencyCode.fromRaw(it) }

        val segments = (obj["segments"] as? JsonArray)?.mapNotNull { elem ->
            val seg = elem as? JsonObject ?: return@mapNotNull null
            val flightNumber = seg.stringOrNull("flightNumber")?.uppercase(Locale.US) ?: return@mapNotNull null
            val origin = seg.stringOrNull("originIata")?.uppercase(Locale.US) ?: return@mapNotNull null
            val dest = seg.stringOrNull("destinationIata")?.uppercase(Locale.US) ?: return@mapNotNull null
            val depIso = seg.stringOrNull("departureDateTimeIso")
            val arrIso = seg.stringOrNull("arrivalDateTimeIso")
            ParsedSegmentDraft(
                flightNumber = flightNumber,
                originIata = origin,
                destinationIata = dest,
                departureDateTimeIso = depIso,
                arrivalDateTimeIso = arrIso,
                departureEpochMillis = parseIsoLocalEpochMillis(depIso),
                arrivalEpochMillis = parseIsoLocalEpochMillis(arrIso),
            )
        }.orEmpty()

        val passengers = (obj["passengers"] as? JsonArray)?.mapNotNull { elem ->
            val pax = elem as? JsonObject ?: return@mapNotNull null
            val name = pax.stringOrNull("name")?.trim() ?: return@mapNotNull null
            val tier = pax.stringOrNull("fareTier")?.let { parseFareTier(it) } ?: globalTier
            val bag = pax.intOrNull("checkedBagKg") ?: globalBagKg
            ParsedPassengerDraft(
                name = name,
                fareTier = tier,
                checkedBagKg = bag,
            )
        }.orEmpty()

        return ParsedBookingDraft(
            pnr = pnr,
            segments = segments,
            passengers = passengers,
            detectedFareTier = globalTier ?: passengers.firstNotNullOfOrNull { it.fareTier },
            checkedBagKg = globalBagKg ?: passengers.firstNotNullOfOrNull { it.checkedBagKg },
            totalPaidAmount = totalPaidAmount,
            currency = currency,
            rawText = rawText,
        )
    }

    private fun parseFareTier(raw: String): UoFareTier? {
        val norm = raw.trim().uppercase(Locale.US).replace(' ', '_')
        return UoFareTier.entries.firstOrNull { it.name == norm }
    }

    private fun parseIsoLocalEpochMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching {
            LocalDateTime.parse(iso.trim(), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                .atZone(HK_ZONE)
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    private fun encodeCompressedJpegBase64(uri: Uri): String {
        val appContext = requireNotNull(context) {
            "Context is required for multimodal image encoding"
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: throw IOException("Unable to open image URI: $uri")

        val maxDim = MAX_MULTIMODAL_DIMENSION_PX
        var sampleSize = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (max(w, h) > maxDim * 2) {
            sampleSize *= 2
            w /= 2
            h /= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IOException("Failed to decode image URI: $uri")

        val currentMax = max(decoded.width, decoded.height)
        val scaled = if (currentMax > maxDim) {
            val scale = maxDim.toFloat() / currentMax.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        return try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (!scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    private fun buildPromoPrompt(rawText: String): String = """
        Extract HK Express (UO) flight promotion / travel alert details into a single JSON object with keys:
        - title (string)
        - summary (string)
        - category (one of: FLASH_SALE, NEW_ROUTE, TRAVEL_ALERT, PARTNER_OTHER)
        - platform (one of: WEBSITE, MEDIA_CENTRE, WECHAT_SERVICE, WECHAT_MINI, XIAOHONGSHU, EMAIL_NEWSLETTER, COMMUNITY_RSS)
        - minPriceLabel (string or null, e.g. "HK$88起")
        - minPriceHkd (integer or null)
        - fareTierHint (one of: ULTRA_LITE, LITE, ESSENTIAL, MAX, or null)
        - promoCode (string or null)
        - destinationIatas (array of 3-letter uppercase IATA codes, e.g. ["NRT","KIX"])
        - travelWindowText (string or null)
        - url (string or empty)

        Input text:
        $rawText
    """.trimIndent()

    private fun buildBookingPrompt(rawText: String): String = """
        Extract HK Express (UO) flight booking details into a single JSON object with keys:
        - pnr (6-character uppercase alphanumeric booking reference or null)
        - detectedFareTier (one of: ULTRA_LITE, LITE, ESSENTIAL, MAX, or null)
        - checkedBagKg (integer or null)
        - totalPaidAmount (number or null)
        - currency (one of: CNY, HKD, MOP, or null)
        - segments (array of objects: flightNumber e.g. "UO686", originIata, destinationIata, departureDateTimeIso "yyyy-MM-ddTHH:mm:ss", arrivalDateTimeIso "yyyy-MM-ddTHH:mm:ss")
        - passengers (array of objects: name, fareTier or null, checkedBagKg or null)

        Input text:
        $rawText
    """.trimIndent()

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    companion object {
        const val DEFAULT_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"

        private const val MAX_MULTIMODAL_DIMENSION_PX = 1280
        private const val JPEG_QUALITY = 80
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val HK_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
    }
}
