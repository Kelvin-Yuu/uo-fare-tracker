package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class CustomHttpJsonFareProvider @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val secureKeyStore: SecureKeyStore,
    private val userPreferencesStore: UserPreferencesStore,
) : FarePriceProvider {

    override val option: FareProviderOption = FareProviderOption.CUSTOM_HTTP

    override suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult = withContext(Dispatchers.IO) {
        val prefs = userPreferencesStore.getSnapshot()
        val cloudBaseUrl = secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL)?.trim()?.trimEnd('/')
        val cloudToken = secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN)?.trim()
        val useCloudProxy = prefs.cloudFareProxyEnabled &&
            !cloudBaseUrl.isNullOrEmpty() &&
            !cloudToken.isNullOrEmpty()

        val endpoint = if (useCloudProxy) {
            "$cloudBaseUrl/v1/fares"
        } else {
            secureKeyStore.getSecret(SecureKeyStore.KEY_CUSTOM_FARE_ENDPOINT)?.trim()
        }
        if (endpoint.isNullOrEmpty()) {
            return@withContext FareProviderResult.Unavailable("Missing custom fare endpoint")
        }

        val urlBuilder = endpoint.toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext FareProviderResult.Error("Invalid custom fare endpoint URL")

        urlBuilder
            .addQueryParameter("origin", route.originIata)
            .addQueryParameter("destination", route.destinationIata)
            .addQueryParameter("tripType", route.tripType.name)
            .addQueryParameter("currency", "HKD")

        route.departDateIso?.takeIf { it.isNotBlank() }?.let {
            urlBuilder.addQueryParameter("departDate", it)
        }
        route.returnDateIso?.takeIf { it.isNotBlank() }?.let {
            urlBuilder.addQueryParameter("returnDate", it)
        }
        FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber)?.let {
            urlBuilder.addQueryParameter("flightNumber", it)
        }

        val requestBuilder = Request.Builder().url(urlBuilder.build()).get()
        if (useCloudProxy && cloudToken != null) {
            requestBuilder.header("Authorization", "Bearer $cloudToken")
        }
        val request = requestBuilder.build()
        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext FareProviderResult.Error("Custom endpoint HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: return@withContext FareProviderResult.Error("Invalid custom endpoint JSON")

                val priceMinor = obj["priceMinor"]?.jsonPrimitive?.longOrNull
                    ?: obj["price"]?.jsonPrimitive?.doubleOrNull?.let { (it * 100.0).roundToLong() }
                    ?: return@withContext FareProviderResult.Unavailable("No price in custom endpoint response")

                val currency = CurrencyCode.fromNameOrDefault(
                    obj["currency"]?.jsonPrimitive?.contentOrNull,
                    CurrencyCode.HKD,
                )
                val flightNumber = FarePriceAnalyzer.normalizeFlightNumber(
                    obj["flightNumber"]?.jsonPrimitive?.contentOrNull ?: route.outboundFlightNumber,
                )
                val bookingUrl = obj["bookingUrl"]?.jsonPrimitive?.contentOrNull
                val providerName = if (useCloudProxy) {
                    obj["provider"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "CloudProxy"
                } else {
                    "CustomHTTP"
                }

                FareProviderResult.Success(
                    FareQuote(
                        providerName = providerName,
                        priceMinor = priceMinor,
                        currencyCode = currency,
                        fareTier = UoFareTier.ULTRA_LITE,
                        departDateIso = obj["departDate"]?.jsonPrimitive?.contentOrNull ?: route.departDateIso,
                        returnDateIso = obj["returnDate"]?.jsonPrimitive?.contentOrNull ?: route.returnDateIso,
                        flightNumber = flightNumber,
                        bookingUrl = bookingUrl,
                    ),
                )
            }
        } catch (e: IOException) {
            FareProviderResult.Error(e.message ?: "Custom endpoint network error")
        }
    }
}
