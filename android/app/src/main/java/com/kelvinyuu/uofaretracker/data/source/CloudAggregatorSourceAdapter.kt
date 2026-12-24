package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * [PromoSourceAdapter] connecting to the user's Cloudflare Workers Cloud Companion (`/v1/deals` and `/v1/sync`).
 */
@Singleton
class CloudAggregatorSourceAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val secureKeyStore: SecureKeyStore,
) : PromoSourceAdapter {

    override val supportedTypes: Set<FeedSourceType> = setOf(FeedSourceType.CLOUD_AGGREGATOR)

    override suspend fun fetch(source: FeedSourceEntity): SourceFetchResult = withContext(Dispatchers.IO) {
        if (source.type !in supportedTypes) {
            return@withContext SourceFetchResult.Failure(
                code = -3,
                errorMessage = "Unsupported source type for CloudAggregatorSourceAdapter: ${source.type}",
            )
        }

        val configuredBase = secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL)
            ?.trim()
            ?.trimEnd('/')
        val baseUrl = configuredBase?.takeIf { it.isNotEmpty() }
            ?: source.url.trim().substringBefore("/v1/").trimEnd('/')

        if (baseUrl.isEmpty()) {
            return@withContext SourceFetchResult.Failure(
                code = -1,
                errorMessage = "Missing Cloud Companion base URL",
            )
        }

        val token = secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN)?.trim()
        if (token.isNullOrEmpty()) {
            return@withContext SourceFetchResult.Failure(
                code = 401,
                errorMessage = "Missing Cloud Companion bearer token",
            )
        }

        val dealsUrl = baseUrl.toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments("v1/deals")
            ?.addQueryParameter("includePartner", "1")
            ?.addQueryParameter("limit", "100")
            ?.build()
            ?: return@withContext SourceFetchResult.Failure(
                code = -2,
                errorMessage = "Invalid Cloud Companion base URL",
            )

        val requestBuilder = Request.Builder()
            .url(dealsUrl)
            .get()
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")

        if (!source.etag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", source.etag)
        }

        try {
            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 304) {
                    return@withContext SourceFetchResult.NotModified
                }
                if (response.code == 401 || response.code == 403) {
                    return@withContext SourceFetchResult.Failure(
                        code = response.code,
                        errorMessage = "Cloud authentication failed (${response.code})",
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext SourceFetchResult.Failure(
                        code = response.code,
                        errorMessage = "Cloud Companion HTTP ${response.code}",
                    )
                }

                val body = response.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: return@withContext SourceFetchResult.Failure(
                        code = -4,
                        errorMessage = "Invalid Cloud Companion JSON payload",
                    )

                val items = root["items"]?.jsonArray ?: emptyList()
                val drafts = items.mapNotNull { element ->
                    runCatching { parseDealItem(element.jsonObject, source.id) }.getOrNull()
                }

                SourceFetchResult.Updated(
                    drafts = drafts,
                    etag = response.header("ETag"),
                    lastModified = response.header("Last-Modified"),
                )
            }
        } catch (e: IOException) {
            SourceFetchResult.Failure(
                code = -1,
                errorMessage = e.message ?: "Cloud Companion network error",
            )
        }
    }

    suspend fun testConnection(baseUrl: String, bearerToken: String): Result<Int> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanToken = bearerToken.trim()
        if (cleanBase.isEmpty() || cleanToken.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Base URL and bearer token are required"))
        }

        val url = cleanBase.toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments("v1/deals")
            ?.addQueryParameter("limit", "1")
            ?.build()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid Cloud Companion URL"))

        val request = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $cleanToken")
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["count"]?.jsonPrimitive?.intOrNull
                    ?: obj["items"]?.jsonArray?.size
                    ?: 0
            }
        }
    }

    suspend fun triggerRemoteSync(baseUrl: String, bearerToken: String): Result<Int> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanToken = bearerToken.trim()
        if (cleanBase.isEmpty() || cleanToken.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Base URL and bearer token are required"))
        }

        val url = cleanBase.toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments("v1/sync")
            ?.build()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid Cloud Companion URL"))

        val request = Request.Builder()
            .url(url)
            .post(ByteArray(0).toRequestBody(null))
            .header("Authorization", "Bearer $cleanToken")
            .header("Accept", "application/json")
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["newDeals"]?.jsonPrimitive?.intOrNull ?: 0
            }
        }
    }

    private fun parseDealItem(obj: JsonObject, sourceId: Long): PromoDealDraft? {
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (title.isEmpty()) return null

        val platform = PromoPlatform.fromNameOrDefault(
            obj["platform"]?.jsonPrimitive?.contentOrNull,
            PromoPlatform.WEBSITE,
        )
        val category = PromoCategory.fromNameOrDefault(
            obj["category"]?.jsonPrimitive?.contentOrNull,
            PromoCategory.FLASH_SALE,
        )
        val destinationIatas = obj["destinationIatas"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.uppercase(Locale.US) }
            ?.filter { it.length == 3 }
            ?: emptyList()

        return PromoDealDraft(
            platform = platform,
            category = category,
            title = title,
            summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            imageUrl = obj["imageUrl"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            minPriceLabel = obj["minPriceLabel"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            minPriceHkd = obj["minPriceHkd"]?.jsonPrimitive?.intOrNull,
            fareTierHint = UoFareTier.fromRaw(obj["fareTierHint"]?.jsonPrimitive?.contentOrNull),
            promoCode = obj["promoCode"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            destinationIatas = destinationIatas,
            saleStartEpochMs = obj["saleStartEpochMs"]?.jsonPrimitive?.longOrNull,
            saleEndEpochMs = obj["saleEndEpochMs"]?.jsonPrimitive?.longOrNull,
            travelWindowText = obj["travelWindowText"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() },
            publishedAtEpochMs = obj["publishedAtEpochMs"]?.jsonPrimitive?.longOrNull,
            sourceId = sourceId,
        )
    }
}
