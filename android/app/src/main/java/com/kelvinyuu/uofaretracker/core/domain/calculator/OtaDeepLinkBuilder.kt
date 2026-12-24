package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class OtaLinkItem(
    val platform: OtaPlatform,
    val url: String,
)

object OtaDeepLinkBuilder {

    fun buildLinksForRoute(route: WatchedRouteEntity): List<OtaLinkItem> {
        return listOf(
            OtaPlatform.HK_EXPRESS,
            OtaPlatform.CTRIP,
            OtaPlatform.FLIGGY,
            OtaPlatform.QUNAR,
            OtaPlatform.GOOGLE_FLIGHTS,
        ).map { platform ->
            OtaLinkItem(
                platform = platform,
                url = buildUrl(platform, route),
            )
        }
    }

    fun buildUrl(platform: OtaPlatform, route: WatchedRouteEntity): String {
        val legs = FarePriceAnalyzer.parseLegs(route.legsJson)
        val firstLeg = legs.firstOrNull()
        val rawOrigin = firstLeg?.originIata ?: route.originIata
        val rawDest = firstLeg?.destinationIata ?: route.destinationIata
        val departDate = (firstLeg?.departDateIso ?: route.departDateIso).orEmpty()
        val returnDate = route.returnDateIso.orEmpty()
        val isRoundTrip = route.tripType == WatchTripType.ROUND_TRIP ||
            (route.tripType != WatchTripType.ONE_WAY && route.tripType != WatchTripType.MULTI_CITY && route.isRoundTrip)

        val originCity = AirportGroupCatalog.toOtaCityCode(rawOrigin).lowercase(Locale.US)
        val destCity = AirportGroupCatalog.toOtaCityCode(rawDest).lowercase(Locale.US)
        val originUpper = AirportGroupCatalog.toOtaCityCode(rawOrigin).uppercase(Locale.US)
        val destUpper = AirportGroupCatalog.toOtaCityCode(rawDest).uppercase(Locale.US)

        return when (platform) {
            OtaPlatform.HK_EXPRESS -> {
                "https://www.hkexpress.com/zh-hk/plan/book-flights/"
            }

            OtaPlatform.CTRIP -> {
                val tripSegment = if (isRoundTrip && returnDate.isNotBlank()) "round" else "oneway"
                val base = "https://flights.ctrip.com/online/list/$tripSegment-$originCity-$destCity"
                buildString {
                    append(base)
                    val params = mutableListOf<String>()
                    if (departDate.isNotBlank()) params.add("depdate=${encodeParam(departDate)}")
                    if (isRoundTrip && returnDate.isNotBlank()) params.add("retdate=${encodeParam(returnDate)}")
                    if (params.isNotEmpty()) {
                        append("?")
                        append(params.joinToString("&"))
                    }
                }
            }

            OtaPlatform.FLIGGY -> {
                buildString {
                    append("https://www.fliggy.com/flight/?")
                    append("depCity=").append(encodeParam(originUpper))
                    append("&arrCity=").append(encodeParam(destUpper))
                    if (departDate.isNotBlank()) {
                        append("&depDate=").append(encodeParam(departDate))
                    }
                    if (isRoundTrip && returnDate.isNotBlank()) {
                        append("&retDate=").append(encodeParam(returnDate))
                    }
                }
            }

            OtaPlatform.QUNAR -> {
                val endpoint = if (isRoundTrip && returnDate.isNotBlank()) {
                    "https://flight.qunar.com/site/roundtrip_list.htm"
                } else {
                    "https://flight.qunar.com/site/oneway_list.htm"
                }
                buildString {
                    append(endpoint)
                    append("?searchDepartureAirport=").append(encodeParam(originUpper))
                    append("&searchArrivalAirport=").append(encodeParam(destUpper))
                    if (departDate.isNotBlank()) {
                        append("&searchDepartureTime=").append(encodeParam(departDate))
                    }
                    if (isRoundTrip && returnDate.isNotBlank()) {
                        append("&searchReturnTime=").append(encodeParam(returnDate))
                    }
                }
            }

            OtaPlatform.GOOGLE_FLIGHTS -> {
                val query = when (route.tripType) {
                    WatchTripType.MULTI_CITY -> {
                        if (legs.isNotEmpty()) {
                            legs.joinToString(" and ") { leg ->
                                val o = AirportGroupCatalog.toGoogleFlightsAirportParam(leg.originIata)
                                val d = AirportGroupCatalog.toGoogleFlightsAirportParam(leg.destinationIata)
                                "Flights from $o to $d on ${leg.departDateIso}"
                            }
                        } else {
                            val o = AirportGroupCatalog.toGoogleFlightsAirportParam(rawOrigin)
                            val d = AirportGroupCatalog.toGoogleFlightsAirportParam(rawDest)
                            "Flights from $o to $d"
                        }
                    }

                    WatchTripType.ROUND_TRIP -> {
                        val o = AirportGroupCatalog.toGoogleFlightsAirportParam(rawOrigin)
                        val d = AirportGroupCatalog.toGoogleFlightsAirportParam(rawDest)
                        buildString {
                            append("Flights from $o to $d")
                            if (departDate.isNotBlank()) append(" on $departDate")
                            if (returnDate.isNotBlank()) append(" returning $returnDate")
                        }
                    }

                    WatchTripType.ONE_WAY -> {
                        val o = AirportGroupCatalog.toGoogleFlightsAirportParam(rawOrigin)
                        val d = AirportGroupCatalog.toGoogleFlightsAirportParam(rawDest)
                        buildString {
                            append("One way flights from $o to $d")
                            if (departDate.isNotBlank()) append(" on $departDate")
                        }
                    }
                }
                "https://www.google.com/travel/flights?q=${encodeParam(query)}&curr=HKD"
            }

            OtaPlatform.OTHER -> "https://www.hkexpress.com/zh-hk/"
        }
    }

    private fun encodeParam(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }
}
