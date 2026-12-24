package com.kelvinyuu.uofaretracker.core.domain

import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import org.junit.Assert.assertEquals
import org.junit.Test

class ExchangeRateConverterTest {

    @Test
    fun `default conversion from HKD to CNY and MOP matches safe defaults`() {
        val cny = ExchangeRateConverter.convert(100.0, CurrencyCode.HKD, CurrencyCode.CNY)
        val mop = ExchangeRateConverter.convert(100.0, CurrencyCode.HKD, CurrencyCode.MOP)

        assertEquals(92.0, cny, 1e-6)
        assertEquals(103.0, mop, 1e-6)
    }

    @Test
    fun `same currency conversion returns exact amount without float drift`() {
        assertEquals(1234.56, ExchangeRateConverter.convert(1234.56, CurrencyCode.CNY, CurrencyCode.CNY), 0.0)
        assertEquals(123456L, ExchangeRateConverter.convertMinorUnits(123456L, CurrencyCode.HKD, CurrencyCode.HKD))
        assertEquals(500, ExchangeRateConverter.convertWhole(500, CurrencyCode.MOP, CurrencyCode.MOP))
    }

    @Test
    fun `cross currency CNY to MOP routes accurately through HKD base`() {
        val rates = ExchangeRateConverter.buildRatesMap(cnyPerHkd = 0.90, mopPerHkd = 1.03)
        // 90 CNY -> 100 HKD -> 103 MOP
        val mop = ExchangeRateConverter.convert(90.0, CurrencyCode.CNY, CurrencyCode.MOP, rates)
        assertEquals(103.0, mop, 1e-6)
    }

    @Test
    fun `custom manual rates override defaults and reject non-positive values`() {
        val rates = ExchangeRateConverter.buildRatesMap(cnyPerHkd = 0.95, mopPerHkd = -1.0)
        assertEquals(95.0, ExchangeRateConverter.convert(100.0, CurrencyCode.HKD, CurrencyCode.CNY, rates), 1e-6)
        // Invalid negative MOP falls back to default 1.03
        assertEquals(103.0, ExchangeRateConverter.convert(100.0, CurrencyCode.HKD, CurrencyCode.MOP, rates), 1e-6)
    }

    @Test
    fun `convertAll and minor units rounding work consistently`() {
        val converted = ExchangeRateConverter.convertAll(1000.0, CurrencyCode.HKD)
        assertEquals(1000.0, converted.hkd, 1e-6)
        assertEquals(920.0, converted.cny, 1e-6)
        assertEquals(1030.0, converted.mop, 1e-6)
        assertEquals("¥920", converted.format(CurrencyCode.CNY))
        assertEquals("HK\$1000", converted.format(CurrencyCode.HKD))
        assertEquals("MOP\$1030", converted.format(CurrencyCode.MOP))

        val minorCny = ExchangeRateConverter.convertMinorUnits(100_00L, CurrencyCode.HKD, CurrencyCode.CNY)
        assertEquals(92_00L, minorCny)
    }
}
