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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class TravelpayoutsFareProvider internal constructor(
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

    override val option: FareProviderOption = FareProviderOption.TRAVELPAYOUTS

    override suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult = withContext(Dispatchers.IO) {
        val token = secureKeyStore.getSecret(SecureKeyStore.KEY_TRAVELPAYOUTS)?.trim()
        if (token.isNullOrEmpty()) {
            return@withContext FareProviderResult.Unavailable("Missing Travelpayouts token")
        }

        val origins = AirportGroupCatalog.expandToIatas(route.originIata)
        val destinations = AirportGroupCatalog.expandToIatas(route.destinationIata)
        if (origins.isEmpty() || destinations.isEmpty()) {
            return@withContext FareProviderResult.Error("Invalid origin or destination")
        }

        val targetFlight = FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber)
        val quotes = mutableListOf<FareQuote>()
        var lastError: String? = null

        for (origin in origins) {
            for (dest in destinations) {
                val urlBuilder = baseUrl.toHttpUrlOrNull()?.newBuilder()
                    ?: return@withContext FareProviderResult.Error("Invalid Travelpayouts base URL")

                urlBuilder
                    .addQueryParameter("origin", origin)
                    .addQueryParameter("destination", dest)
                    .addQueryParameter("currency", "HKD")
                    .addQueryParameter("sorting", "price")
                    .addQueryParameter("limit", "30")
                    .addQueryParameter("token", token)

                val departParam = route.departDateIso?.takeIf { it.isNotBlank() }
                    ?: route.flexibleMonthIso?.takeIf { it.isNotBlank() }
                departParam?.let { urlBuilder.addQueryParameter("departure_at", it) }

                if (route.tripType == WatchTripType.ROUND_TRIP || route.isRoundTrip) {
                    route.returnDateIso?.takeIf { it.isNotBlank() }?.let {
                        urlBuilder.addQueryParameter("return_at", it)
                    }
                }

                val request = Request.Builder().url(urlBuilder.build()).get().build()
                try {
                    okHttpClient.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            lastError = "Travelpayouts HTTP ${response.code}"
                            return@use
                        }
                        val parsed = parseDataArray(body, route, targetFlight)
                        quotes.addAll(parsed)
                    }
                } catch (e: IOException) {
                    lastError = e.message ?: "Travelpayouts network error"
                }
            }
        }

        val lowest = quotes.minByOrNull { it.priceMinor }
        val errorSnapshot = lastError
        if (lowest != null) {
            FareProviderResult.Success(lowest)
        } else if (errorSnapshot != null) {
            FareProviderResult.Error(errorSnapshot)
        } else {
            FareProviderResult.Unavailable("No matching fares on Travelpayouts")
        }
    }

    private fun parseDataArray(
        bodyText: String,
        route: WatchedRouteEntity,
        targetFlight: String?,
    ): List<FareQuote> {
        val root = runCatching { json.parseToJsonElement(bodyText).jsonObject }.getOrNull()
            ?: return emptyList()
        val dataArray = root["data"]?.jsonArray ?: return emptyList()

        val allItems = dataArray.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val price = obj["price"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            if (price <= 0.0) return@mapNotNull null
            val airline = obj["airline"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()
            val rawFlightNum = obj["flight_number"]?.jsonPrimitive?.contentOrNull
            val normalizedFlight = when {
                rawFlightNum.isNullOrBlank() -> null
                airline != null && rawFlightNum.all { it.isDigit() } ->
                    FarePriceAnalyzer.normalizeFlightNumber("$airline$rawFlightNum")
                else -> FarePriceAnalyzer.normalizeFlightNumber(rawFlightNum)
            }
            if (targetFlight != null && normalizedFlight != targetFlight) {
                return@mapNotNull null
            }
            val link = obj["link"]?.jsonPrimitive?.contentOrNull
            val fullUrl = if (!link.isNullOrBlank() && link.startsWith("/")) {
                "https://www.aviasales.com$link"
            } else {
                link
            }
            val quote = FareQuote(
                providerName = "Travelpayouts",
                priceMinor = (price * 100.0).roundToLong(),
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.ULTRA_LITE,
                departDateIso = obj["departure_at"]?.jsonPrimitive?.contentOrNull?.take(10)
                    ?: route.departDateIso,
                returnDateIso = obj["return_at"]?.jsonPrimitive?.contentOrNull?.take(10)
                    ?: route.returnDateIso,
                flightNumber = normalizedFlight,
                bookingUrl = fullUrl,
            )
            airline to quote
        }

        val uoOnly = allItems.filter { it.first == "UO" }.map { it.second }
        return if (uoOnly.isNotEmpty()) uoOnly else allItems.map { it.second }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.travelpayouts.com/aviasales/v3/prices_for_dates"
    }
}
