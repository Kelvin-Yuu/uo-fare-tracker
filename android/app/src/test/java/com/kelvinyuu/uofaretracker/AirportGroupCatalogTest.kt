package com.kelvinyuu.uofaretracker

import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportGroupCatalogTest {

    @Test
    fun findByCode_resolvesTokyoAndBangkokGroupsCaseInsensitively() {
        val tokyo = AirportGroupCatalog.findByCode("tyo")
        assertNotNull(tokyo)
        assertEquals(listOf("NRT", "HND"), tokyo!!.memberIatas)
        assertEquals("TYO", tokyo.displayBadge)
        assertEquals("TYO", tokyo.otaCityCode)

        val bangkok = AirportGroupCatalog.findByCode("BKK_ALL")
        assertNotNull(bangkok)
        assertEquals(listOf("BKK", "DMK"), bangkok!!.memberIatas)
        assertEquals("BKK/DMK", bangkok.displayBadge)
        assertEquals("BKK", bangkok.otaCityCode)

        assertNull(AirportGroupCatalog.findByCode("HKG"))
    }

    @Test
    fun expandAndFormattingHelpers_workForGroupsAndSingleIatas() {
        assertEquals(listOf("NRT", "HND"), AirportGroupCatalog.expandToIatas("TYO"))
        assertEquals(listOf("KIX"), AirportGroupCatalog.expandToIatas("kix"))

        assertEquals("NRT,HND", AirportGroupCatalog.toGoogleFlightsAirportParam("TYO"))
        assertEquals("BKK,DMK", AirportGroupCatalog.toGoogleFlightsAirportParam("bkk_all"))
        assertEquals("ICN", AirportGroupCatalog.toGoogleFlightsAirportParam("icn"))

        assertEquals("BKK", AirportGroupCatalog.toOtaCityCode("BKK_ALL"))
        assertEquals("BKK/DMK", AirportGroupCatalog.displayCode("BKK_ALL"))
        assertEquals("NRT", AirportGroupCatalog.displayCode("nrt"))

        assertTrue(AirportGroupCatalog.isMultiAirportGroup("TYO"))
        assertTrue(AirportGroupCatalog.isMultiAirportGroup("BKK_ALL"))
        assertFalse(AirportGroupCatalog.isMultiAirportGroup("NRT"))
    }
}
