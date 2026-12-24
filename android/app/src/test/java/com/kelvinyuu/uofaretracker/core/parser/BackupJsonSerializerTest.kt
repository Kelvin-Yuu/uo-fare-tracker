package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.BookingChannel
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupJsonSerializerTest {

    private lateinit var serializer: BackupJsonSerializer

    @Before
    fun setUp() {
        serializer = BackupJsonSerializer(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            },
        )
    }

    @Test
    fun exportAndImport_roundTripsOrdersSegmentsPassengersFeedsAndRoutes() {
        val orders = listOf(
            BookingOrderEntity(
                id = 10L,
                pnr = "K8M4QX",
                bookingChannel = BookingChannel.OFFICIAL_WEB,
                totalPaidMinor = 246_800L,
                currencyCode = CurrencyCode.HKD,
                bookedAtEpochMs = 1_780_000_000_000L,
                notes = "大阪暑假行",
                createdAtEpochMs = 1_780_000_000_000L,
                updatedAtEpochMs = 1_780_000_000_000L,
            ),
        )
        val segments = listOf(
            FlightSegmentEntity(
                id = 101L,
                orderId = 10L,
                segmentIndex = 0,
                flightNumber = "UO686",
                originIata = "HKG",
                destinationIata = "KIX",
                departureEpochMs = 1_784_078_400_000L,
                arrivalEpochMs = 1_784_096_100_000L,
                originTimezone = "Asia/Hong_Kong",
                destinationTimezone = "Asia/Tokyo",
                departureTerminal = "T2 · U区值机",
            ),
        )
        val passengers = listOf(
            PassengerAllowanceEntity(
                id = 201L,
                orderId = 10L,
                passengerName = "CHAN TAI MAN",
                fareTier = UoFareTier.ESSENTIAL,
                hasCabinBag = false,
                checkedBagKg = 20,
                seatNumber = "14A",
            ),
        )
        val feedSources = listOf(
            FeedSourceEntity(
                id = 1L,
                name = "HK Express 官网优惠 (香港)",
                type = FeedSourceType.OFFICIAL_OFFERS_HK,
                platform = PromoPlatform.WEBSITE,
                url = HkExpressWebParser.OFFICIAL_OFFERS_HK_URL,
            ),
        )
        val watchedRoutes = listOf(
            WatchedRouteEntity(
                id = 5L,
                originIata = "HKG",
                destinationIata = "NRT",
                isRoundTrip = true,
                departDateIso = "2026-10-01",
                returnDateIso = "2026-10-06",
                targetPriceMinor = 99_900L,
                currencyCode = CurrencyCode.CNY,
                preferredTier = UoFareTier.LITE,
            ),
        )

        val exported = serializer.export(
            orders = orders,
            segments = segments,
            passengers = passengers,
            feedSources = feedSources,
            watchedRoutes = watchedRoutes,
            exportedAtEpochMs = 1_785_000_000_000L,
        )

        assertTrue(exported.contains("\"schemaVersion\": 1"))
        assertTrue(exported.contains("K8M4QX"))

        val result = serializer.import(exported)
        assertTrue(result is BackupImportResult.Success)
        val payload = (result as BackupImportResult.Success).payload

        assertEquals(1, payload.schemaVersion)
        assertEquals(1_785_000_000_000L, payload.exportedAtEpochMs)
        assertEquals(orders, payload.orders)
        assertEquals(segments, payload.segments)
        assertEquals(passengers, payload.passengers)
        assertEquals(feedSources, payload.feedSources)
        assertEquals(watchedRoutes, payload.watchedRoutes)
    }

    @Test
    fun import_rejectsUnsupportedVersionAndMalformedJson() {
        val futureVersionJson = """{"schemaVersion": 99, "exportedAtEpochMs": 12345}"""
        val versionResult = serializer.import(futureVersionJson)
        assertTrue(versionResult is BackupImportResult.Invalid)

        val malformedResult = serializer.import("{not valid json")
        assertTrue(malformedResult is BackupImportResult.Invalid)

        val emptyResult = serializer.import("   ")
        assertTrue(emptyResult is BackupImportResult.Invalid)
    }
}
