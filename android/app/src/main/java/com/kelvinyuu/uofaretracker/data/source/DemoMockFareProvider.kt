package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class DemoMockFareProvider @Inject constructor() : FarePriceProvider {

    override val option: FareProviderOption = FareProviderOption.DEMO_MOCK

    override suspend fun fetchLowestFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult {
        val seed = abs(
            (route.originIata + route.destinationIata + route.tripType.name + (route.outboundFlightNumber ?: ""))
                .hashCode(),
        )
        val baseMinor = when {
            route.destinationIata.equals(AirportGroupCatalog.CODE_TOKYO_ALL, ignoreCase = true) ||
                route.destinationIata.equals("NRT", ignoreCase = true) ||
                route.destinationIata.equals("HND", ignoreCase = true) -> 788_00L
            route.destinationIata.equals(AirportGroupCatalog.CODE_BANGKOK_ALL, ignoreCase = true) ||
                route.destinationIata.equals("BKK", ignoreCase = true) -> 568_00L
            route.destinationIata.equals("DAD", ignoreCase = true) -> 328_00L
            else -> 480_00L + (seed % 250) * 100L
        }
        val jitterMinor = ((nowEpochMs / 60_000L) % 3L) * 10_00L
        val priceMinor = (baseMinor - jitterMinor).coerceAtLeast(188_00L)

        return FareProviderResult.Success(
            FareQuote(
                providerName = "DemoMock",
                priceMinor = priceMinor,
                currencyCode = CurrencyCode.HKD,
                fareTier = route.preferredTier,
                departDateIso = route.departDateIso,
                returnDateIso = route.returnDateIso,
                flightNumber = FarePriceAnalyzer.normalizeFlightNumber(route.outboundFlightNumber) ?: "UO624",
                bookingUrl = "https://www.hkexpress.com/zh-hk/",
            ),
        )
    }

    fun buildDemoRoutesWithSnapshots(
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<Pair<WatchedRouteEntity, List<PriceSnapshotEntity>>> {
        val dayMs = TimeUnit.DAYS.toMillis(1)

        val tokyoRoute = WatchedRouteEntity(
            originIata = "HKG",
            destinationIata = AirportGroupCatalog.CODE_TOKYO_ALL,
            isRoundTrip = true,
            isFlexibleDate = false,
            departDateIso = "2026-07-10",
            returnDateIso = "2026-07-15",
            targetPriceMinor = 850_00L,
            currencyCode = CurrencyCode.HKD,
            preferredTier = UoFareTier.ULTRA_LITE,
            providerPreference = FareProviderOption.DEMO_MOCK.code,
            enabled = true,
            lastCheckedAtEpochMs = nowEpochMs,
            lowestObservedMinor = 788_00L,
            lowestObservedCurrency = CurrencyCode.HKD,
            createdAtEpochMs = nowEpochMs - 7 * dayMs,
            tripType = WatchTripType.ROUND_TRIP,
            outboundFlightNumber = "UO624",
            returnFlightNumber = "UO625",
        )
        val tokyoPrices = listOf(1120_00L, 1080_00L, 990_00L, 960_00L, 920_00L, 870_00L, 788_00L)
        val tokyoSnapshots = tokyoPrices.mapIndexed { idx, price ->
            PriceSnapshotEntity(
                routeId = 0L,
                providerName = "DemoMock",
                priceMinor = price,
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.ULTRA_LITE,
                departDateIso = "2026-07-10",
                returnDateIso = "2026-07-15",
                flightNumber = "UO624",
                bookingUrl = "https://www.hkexpress.com/zh-hk/",
                capturedAtEpochMs = nowEpochMs - (6 - idx) * dayMs,
            )
        }

        val openJawLegs = listOf(
            WatchedRouteLeg("HKG", "NRT", "2026-08-05", "UO646"),
            WatchedRouteLeg("KIX", "HKG", "2026-08-12", "UO899"),
        )
        val openJawRoute = WatchedRouteEntity(
            originIata = "HKG",
            destinationIata = "KIX",
            isRoundTrip = false,
            isFlexibleDate = false,
            departDateIso = "2026-08-05",
            returnDateIso = "2026-08-12",
            targetPriceMinor = 1100_00L,
            currencyCode = CurrencyCode.HKD,
            preferredTier = UoFareTier.LITE,
            providerPreference = FareProviderOption.DEMO_MOCK.code,
            enabled = true,
            lastCheckedAtEpochMs = nowEpochMs,
            lowestObservedMinor = 1040_00L,
            lowestObservedCurrency = CurrencyCode.HKD,
            createdAtEpochMs = nowEpochMs - 6 * dayMs,
            tripType = WatchTripType.MULTI_CITY,
            outboundFlightNumber = "UO646",
            returnFlightNumber = "UO899",
            legsJson = FarePriceAnalyzer.encodeLegs(openJawLegs),
        )
        val openJawPrices = listOf(1380_00L, 1320_00L, 1290_00L, 1250_00L, 1180_00L, 1150_00L, 1040_00L)
        val openJawSnapshots = openJawPrices.mapIndexed { idx, price ->
            PriceSnapshotEntity(
                routeId = 0L,
                providerName = "DemoMock",
                priceMinor = price,
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.LITE,
                departDateIso = "2026-08-05",
                returnDateIso = "2026-08-12",
                flightNumber = "UO646",
                bookingUrl = "https://www.hkexpress.com/zh-hk/",
                capturedAtEpochMs = nowEpochMs - (6 - idx) * dayMs,
            )
        }

        val dadRoute = WatchedRouteEntity(
            originIata = "HKG",
            destinationIata = "DAD",
            isRoundTrip = false,
            isFlexibleDate = true,
            flexibleMonthIso = "2026-06",
            targetPriceMinor = 380_00L,
            currencyCode = CurrencyCode.HKD,
            preferredTier = UoFareTier.ULTRA_LITE,
            providerPreference = FareProviderOption.DEMO_MOCK.code,
            enabled = true,
            lastCheckedAtEpochMs = nowEpochMs,
            lowestObservedMinor = 328_00L,
            lowestObservedCurrency = CurrencyCode.HKD,
            createdAtEpochMs = nowEpochMs - 5 * dayMs,
            tripType = WatchTripType.ONE_WAY,
        )
        val dadPrices = listOf(480_00L, 460_00L, 430_00L, 410_00L, 395_00L, 360_00L, 328_00L)
        val dadSnapshots = dadPrices.mapIndexed { idx, price ->
            PriceSnapshotEntity(
                routeId = 0L,
                providerName = "DemoMock",
                priceMinor = price,
                currencyCode = CurrencyCode.HKD,
                fareTier = UoFareTier.ULTRA_LITE,
                departDateIso = "2026-06-14",
                flightNumber = "UO558",
                bookingUrl = "https://www.hkexpress.com/zh-hk/",
                capturedAtEpochMs = nowEpochMs - (6 - idx) * dayMs,
            )
        }

        return listOf(
            tokyoRoute to tokyoSnapshots,
            openJawRoute to openJawSnapshots,
            dadRoute to dadSnapshots,
        )
    }
}
