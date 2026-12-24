package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class SerpApiFareProvider internal constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val secureKeyStore: SecureKeyStore,
    private val baseUrl: String,
) : FarePriceProvider {

    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        secureKeyStore: SecureKeyStore,
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        secureKeyStore = secureKeyStore,
        baseUrl = DEFAULT_BASE_URL,
    )

    override val option: FareProviderOption = FareProviderOption.SERP_API

    override suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult = withContext(Dispatchers.IO) {
        val apiKey = secureKeyStore.getSecret(SecureKeyStore.KEY_SERP_API)?.trim()
        if (apiKey.isNullOrEmpty()) {
            return@withContext FareProviderResult.Unavailable("Missing SerpApi key")
        }

        val httpUrlBuilder = baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext FareProviderResult.Error("Invalid SerpApi base URL")

        httpUrlBuilder
            .addQueryParameter("engine", "google_flights")
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("currency", "HKD")
            .addQueryParameter("hl", "zh-hk")
            .addQueryParameter("include_airlines", "UO")

        val legs = FarePriceAnalyzer.parseLegs(route.legsJson)
        val effectiveTripType = when {
            route.tripType == WatchTripType.MULTI_CITY -> WatchTripType.MULTI_CITY
            route.tripType == WatchTripType.ONE_WAY || !route.isRoundTrip -> WatchTripType.ONE_WAY
            else -> WatchTripType.ROUND_TRIP
        }

        when (effectiveTripType) {
            WatchTripType.ONE_WAY -> {
                httpUrlBuilder
                    .addQueryParameter("type", "2")
                    .addQueryParameter("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.originIata))
                    .addQueryParameter("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.destinationIata))
                route.departDateIso?.takeIf { it.isNotBlank() }?.let {
                    httpUrlBuilder.addQueryParameter("outbound_date", it)
                }
            }

            WatchTripType.ROUND_TRIP -> {
                httpUrlBuilder
                    .addQueryParameter("type", "1")
                    .addQueryParameter("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.originIata))
                    .addQueryParameter("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.destinationIata))
                route.departDateIso?.takeIf { it.isNotBlank() }?.let {
                    httpUrlBuilder.addQueryParameter("outbound_date", it)
                }
                route.returnDateIso?.takeIf { it.isNotBlank() }?.let {
                    httpUrlBuilder.addQueryParameter("return_date", it)
                }
            }

            WatchTripType.MULTI_CITY -> {
                httpUrlBuilder.addQueryParameter("type", "3")
                val effectiveLegs = if (legs.isNotEmpty()) {
                    legs
                } else {
                    listOfNotNull(
                        route.departDateIso?.takeIf { it.isNotBlank() }?.let { date ->
                            com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg(
                                originIata = route.originIata,
                                destinationIata = route.destinationIata,
                                departDateIso = date,
                                preferredFlightNumber = route.outboundFlightNumber,
                            )
                        },
                    )
                }
                val multiCityArray = buildJsonArray {
                    effectiveLegs.forEach { leg ->
                        add(
                            buildJsonObject {
                                put("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(leg.originIata))
                                put("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(leg.destinationIata))
                                put("date", leg.departDateIso)
                            },
                        )
                    }
                }
                httpUrlBuilder.addQueryParameter("multi_city_json", json.encodeToString(multiCityArray))
            }
        }

        val request = Request.Builder()
            .url(httpUrlBuilder.build())
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (response.code == 429) {
                    return@withContext FareProviderResult.Error("SerpApi rate/quota limit (HTTP 429)", quotaLimited = true)
                }
                if (!response.isSuccessful) {
                    return@withContext FareProviderResult.Error("SerpApi HTTP ${response.code}")
                }
                parseSerpApiResponse(bodyText, route, legs)
            }
        } catch (e: IOException) {
            FareProviderResult.Error(e.message ?: "SerpApi network error")
        }
    }

    private fun parseSerpApiResponse(
        bodyText: String,
        route: WatchedRouteEntity,
        legs: List<com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg>,
    ): FareProviderResult {
        val root = runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrNull()
            ?: return FareProviderResult.Error("Invalid SerpApi JSON")

        val apiError = root["error"]?.jsonPrimitive?.contentOrNull
        if (!apiError.isNullOrBlank()) {
            val isQuota = apiError.contains("quota", ignoreCase = true) ||
                apiError.contains("limit", ignoreCase = true) ||
                apiError.contains("searches", ignoreCase = true)
            return FareProviderResult.Error(apiError, quotaLimited = isQuota)
        }

        val targetFlight = FarePriceAnalyzer.normalizeFlightNumber(
            route.outboundFlightNumber ?: legs.firstOrNull()?.preferredFlightNumber,
        )
        val bookingUrl = root["search_metadata"]?.jsonObject
            ?.get("google_flights_url")?.jsonPrimitive?.contentOrNull

        val candidates = collectFlightOptions(
            bestFlights = root["best_flights"]?.jsonArray,
            otherFlights = root["other_flights"]?.jsonArray,
            targetFlight = targetFlight,
        )

        val best = candidates.minByOrNull { it.first }
            ?: return FareProviderResult.Unavailable("No matching UO flights found on SerpApi")

        return FareProviderResult.Success(
            FareQuote(
                providerName = "SerpApi",
                priceMinor = (best.first * 100.0).roundToLong(),
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.ULTRA_LITE,
                departDateIso = route.departDateIso ?: legs.firstOrNull()?.departDateIso,
                returnDateIso = route.returnDateIso,
                flightNumber = best.second ?: targetFlight,
                bookingUrl = bookingUrl,
            ),
        )
    }

    private fun collectFlightOptions(
        bestFlights: JsonArray?,
        otherFlights: JsonArray?,
        targetFlight: String?,
    ): List<Pair<Double, String?>> {
        val all = buildList {
            bestFlights?.forEach { add(it) }
            otherFlights?.forEach { add(it) }
        }
        return all.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val price = obj["price"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            if (price <= 0.0) return@mapNotNull null

            val segmentFlights = obj["flights"]?.jsonArray
                ?.mapNotNull { seg ->
                    FarePriceAnalyzer.normalizeFlightNumber(
                        (seg as? JsonObject)?.get("flight_number")?.jsonPrimitive?.contentOrNull,
                    )
                }.orEmpty()

            if (targetFlight != null && segmentFlights.none { it == targetFlight }) {
                return@mapNotNull null
            }
            price to segmentFlights.firstOrNull()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://serpapi.com/search.json"
    }
}
