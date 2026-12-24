package com.kelvinyuu.uofaretracker

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.calculator.OtaDeepLinkBuilder
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaDeepLinkBuilderTest {

    @Test
    fun buildLinksForRoute_returnsFivePlatformsWithOtaCityMapping() {
        val route = WatchedRouteEntity(
            id = 1L,
            originIata = "HKG",
            destinationIata = AirportGroupCatalog.CODE_BANGKOK_ALL,
            isRoundTrip = true,
            tripType = WatchTripType.ROUND_TRIP,
            departDateIso = "2026-07-01",
            returnDateIso = "2026-07-06",
            targetPriceMinor = 650_00L,
            currencyCode = CurrencyCode.HKD,
        )

        val links = OtaDeepLinkBuilder.buildLinksForRoute(route)
        assertEquals(5, links.size)

        val ctripUrl = OtaDeepLinkBuilder.buildUrl(OtaPlatform.CTRIP, route)
        assertTrue(ctripUrl.contains("round-hkg-bkk"))
        assertTrue(ctripUrl.contains("depdate=2026-07-01"))
        assertTrue(ctripUrl.contains("retdate=2026-07-06"))

        val fliggyUrl = OtaDeepLinkBuilder.buildUrl(OtaPlatform.FLIGGY, route)
        assertTrue(fliggyUrl.contains("depCity=HKG"))
        assertTrue(fliggyUrl.contains("arrCity=BKK"))

        val googleUrl = OtaDeepLinkBuilder.buildUrl(OtaPlatform.GOOGLE_FLIGHTS, route)
        assertTrue(googleUrl.contains("BKK%2CDMK"))
        assertTrue(googleUrl.contains("curr=HKD"))
    }

    @Test
    fun buildUrl_multiCityGoogleFlightsIncludesAllLegs() {
        val legs = listOf(
            WatchedRouteLeg("HKG", "NRT", "2026-08-05"),
            WatchedRouteLeg("KIX", "HKG", "2026-08-12"),
        )
        val route = WatchedRouteEntity(
            id = 2L,
            originIata = "HKG",
            destinationIata = "KIX",
            isRoundTrip = false,
            tripType = WatchTripType.MULTI_CITY,
            legsJson = FarePriceAnalyzer.encodeLegs(legs),
            targetPriceMinor = 1100_00L,
            currencyCode = CurrencyCode.HKD,
        )

        val googleUrl = OtaDeepLinkBuilder.buildUrl(OtaPlatform.GOOGLE_FLIGHTS, route)
        assertTrue(googleUrl.contains("NRT"))
        assertTrue(googleUrl.contains("KIX"))
        assertTrue(googleUrl.contains("2026-08-05"))
        assertTrue(googleUrl.contains("2026-08-12"))
    }
}
