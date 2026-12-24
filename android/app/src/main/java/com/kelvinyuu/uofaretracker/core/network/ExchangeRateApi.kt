package com.kelvinyuu.uofaretracker.core.network

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class ExchangeRateResponseData(
    val baseCode: String,
    val cnyPerHkd: Double,
    val mopPerHkd: Double,
    val updatedAtEpochMillis: Long,
    val isFallback: Boolean,
)

@Serializable
internal data class OpenErApiPayload(
    val result: String? = null,
    @SerialName("base_code")
    val baseCode: String? = null,
    @SerialName("time_last_update_unix")
    val timeLastUpdateUnix: Long? = null,
    val rates: Map<String, Double> = emptyMap(),
)

/**
 * Fetches daily HKD -> CNY and HKD -> MOP exchange rates from open.er-api.com
 * with deterministic offline fallback rates.
 */
@Singleton
class ExchangeRateApi @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun fetchHkdRates(endpointUrl: String = DEFAULT_ENDPOINT_URL): ExchangeRateResponseData =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(endpointUrl)
                    .get()
                    .header("User-Agent", ConditionalHttpClient.DEFAULT_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext fallbackRates()
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext fallbackRates()
                    }
                    parsePayload(body) ?: fallbackRates()
                }
            } catch (_: IOException) {
                fallbackRates()
            } catch (_: IllegalArgumentException) {
                fallbackRates()
            }
        }

    internal fun parsePayload(rawJson: String): ExchangeRateResponseData? {
        return try {
            val payload = json.decodeFromString(OpenErApiPayload.serializer(), rawJson)
            if (payload.result != null && payload.result != "success") {
                return null
            }
            val cny = payload.rates["CNY"]?.takeIf { it > 0.0 } ?: return null
            val mop = payload.rates["MOP"]?.takeIf { it > 0.0 } ?: DEFAULT_MOP_PER_HKD
            val updatedAt = payload.timeLastUpdateUnix
                ?.takeIf { it > 0L }
                ?.times(1000L)
                ?: System.currentTimeMillis()
            ExchangeRateResponseData(
                baseCode = payload.baseCode ?: "HKD",
                cnyPerHkd = cny,
                mopPerHkd = mop,
                updatedAtEpochMillis = updatedAt,
                isFallback = false,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun fallbackRates(nowMillis: Long = System.currentTimeMillis()): ExchangeRateResponseData =
        ExchangeRateResponseData(
            baseCode = "HKD",
            cnyPerHkd = DEFAULT_CNY_PER_HKD,
            mopPerHkd = DEFAULT_MOP_PER_HKD,
            updatedAtEpochMillis = nowMillis,
            isFallback = true,
        )

    companion object {
        const val DEFAULT_ENDPOINT_URL = "https://open.er-api.com/v6/latest/HKD"
        const val DEFAULT_CNY_PER_HKD = 0.92
        const val DEFAULT_MOP_PER_HKD = 1.03
    }
}
