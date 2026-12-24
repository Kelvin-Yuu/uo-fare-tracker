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
class SearchApiFareProvider internal constructor(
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

    override val option: FareProviderOption = FareProviderOption.SEARCH_API

    override suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult = withContext(Dispatchers.IO) {
        val apiKey = secureKeyStore.getSecret(SecureKeyStore.KEY_SEARCH_API)?.trim()
        if (apiKey.isNullOrEmpty()) {
            return@withContext FareProviderResult.Unavailable("Missing SearchApi key")
        }

        val urlBuilder = baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext FareProviderResult.Error("Invalid SearchApi base URL")

        val engine = if (route.isFlexibleDate) "google_flights_calendar" else "google_flights"
        urlBuilder
            .addQueryParameter("engine", engine)
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("currency", "HKD")
            .addQueryParameter("included_airlines", "UO")

        val legs = FarePriceAnalyzer.parseLegs(route.legsJson)
        val effectiveTripType = when {
            route.tripType == WatchTripType.MULTI_CITY -> WatchTripType.MULTI_CITY
            route.tripType == WatchTripType.ONE_WAY || !route.isRoundTrip -> WatchTripType.ONE_WAY
            else -> WatchTripType.ROUND_TRIP
        }

        when (effectiveTripType) {
            WatchTripType.ONE_WAY -> {
                urlBuilder
                    .addQueryParameter("flight_type", "one_way")
                    .addQueryParameter("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.originIata))
                    .addQueryParameter("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.destinationIata))
                val outDate = route.departDateIso?.takeIf { it.isNotBlank() }
                    ?: route.flexibleMonthIso?.takeIf { it.isNotBlank() }?.let { "$it-01" }
                outDate?.let { urlBuilder.addQueryParameter("outbound_date", it) }
            }

            WatchTripType.ROUND_TRIP -> {
                urlBuilder
                    .addQueryParameter("flight_type", "round_trip")
                    .addQueryParameter("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.originIata))
                    .addQueryParameter("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(route.destinationIata))
                val outDate = route.departDateIso?.takeIf { it.isNotBlank() }
                    ?: route.flexibleMonthIso?.takeIf { it.isNotBlank() }?.let { "$it-01" }
                outDate?.let { urlBuilder.addQueryParameter("outbound_date", it) }
                route.returnDateIso?.takeIf { it.isNotBlank() }?.let {
                    urlBuilder.addQueryParameter("return_date", it)
                }
            }

            WatchTripType.MULTI_CITY -> {
                urlBuilder.addQueryParameter("flight_type", "multi_city")
                val multiCityArray = buildJsonArray {
                    legs.forEach { leg ->
                        add(
                            buildJsonObject {
                                put("departure_id", AirportGroupCatalog.toGoogleFlightsAirportParam(leg.originIata))
                                put("arrival_id", AirportGroupCatalog.toGoogleFlightsAirportParam(leg.destinationIata))
                                put("date", leg.departDateIso)
                            },
                        )
                    }
                }
                urlBuilder.addQueryParameter("multi_city_json", json.encodeToString(multiCityArray))
            }
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (response.code == 429) {
                    return@withContext FareProviderResult.Error("SearchApi quota/rate limit (HTTP 429)", quotaLimited = true)
                }
                if (!response.isSuccessful) {
                    return@withContext FareProviderResult.Error("SearchApi HTTP ${response.code}")
                }
                parseResponse(bodyText, route)
            }
        } catch (e: IOException) {
            FareProviderResult.Error(e.message ?: "SearchApi network error")
        }
    }

    private fun parseResponse(bodyText: String, route: WatchedRouteEntity): FareProviderResult {
        val root = runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrNull()
            ?: return FareProviderResult.Error("Invalid SearchApi JSON")

        val apiError = root["error"]?.jsonPrimitive?.contentOrNull
        if (!apiError.isNullOrBlank()) {
            val isQuota = apiError.contains("quota", ignoreCase = true) || apiError.contains("limit", ignoreCase = true)
            return FareProviderResult.Error(apiError, quotaLimited = isQuota)
        }

        if (route.isFlexibleDate) {
            val calendar = root["calendar"]?.jsonArray
            val lowestCal = calendar?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val price = obj["price"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                if (price <= 0.0) return@mapNotNull null
                Triple(
                    price,
                    obj["departure"]?.jsonPrimitive?.contentOrNull,
                    obj["return"]?.jsonPrimitive?.contentOrNull,
                )
            }?.minByOrNull { it.first }

            if (lowestCal != null) {
                return FareProviderResult.Success(
                    FareQuote(
                        providerName = "SearchApi",
                        priceMinor = (lowestCal.first * 100.0).roundToLong(),
                        currencyCode = CurrencyCode.HKD,
                        fareTier = UoFareTier.ULTRA_LITE,
                        departDateIso = lowestCal.second ?: route.departDateIso,
                        returnDateIso = lowestCal.third ?: route.returnDateIso,
                        flightNumber = FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber),
                    ),
                )
            }
        }

        val targetFlight = FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber)
        val candidates = collectFlightOptions(
            bestFlights = root["best_flights"]?.jsonArray,
            otherFlights = root["other_flights"]?.jsonArray,
            targetFlight = targetFlight,
        )
        val best = candidates.minByOrNull { it.first }
            ?: return FareProviderResult.Unavailable("No matching UO flights found on SearchApi")

        return FareProviderResult.Success(
            FareQuote(
                providerName = "SearchApi",
                priceMinor = (best.first * 100.0).roundToLong(),
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.ULTRA_LITE,
                departDateIso = route.departDateIso,
                returnDateIso = route.returnDateIso,
                flightNumber = best.second ?: targetFlight,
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
            val flights = obj["flights"]?.jsonArray
                ?.mapNotNull { seg ->
                    FarePriceAnalyzer.normalizeFlightNumber(
                        (seg as? JsonObject)?.get("flight_number")?.jsonPrimitive?.contentOrNull,
                    )
                }.orEmpty()
            if (targetFlight != null && flights.none { it == targetFlight }) {
                return@mapNotNull null
            }
            price to flights.firstOrNull()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://www.searchapi.io/api/v1/search"
    }
}
