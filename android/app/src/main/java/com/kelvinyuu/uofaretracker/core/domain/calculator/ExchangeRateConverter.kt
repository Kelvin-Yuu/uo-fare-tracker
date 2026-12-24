package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Money amount simultaneously represented in all 3 supported regional currencies.
 */
data class ConvertedMoney(
    val hkd: Double,
    val cny: Double,
    val mop: Double,
) {
    fun amountIn(currency: CurrencyCode): Double = when (currency) {
        CurrencyCode.HKD -> hkd
        CurrencyCode.CNY -> cny
        CurrencyCode.MOP -> mop
    }

    fun format(currency: CurrencyCode, decimals: Int = 0): String {
        return currency.format(amountIn(currency), decimals = decimals)
    }
}

/**
 * Pure Kotlin currency converter between CNY, HKD, and MOP anchored on HKD base rates.
 *
 * Safe offline defaults: 1 HKD = 0.92 CNY = 1.03 MOP.
 */
object ExchangeRateConverter {

    const val DEFAULT_CNY_PER_HKD: Double = 0.92
    const val DEFAULT_MOP_PER_HKD: Double = 1.03

    val DEFAULT_RATES_PER_HKD: Map<CurrencyCode, Double> = mapOf(
        CurrencyCode.HKD to 1.0,
        CurrencyCode.CNY to DEFAULT_CNY_PER_HKD,
        CurrencyCode.MOP to DEFAULT_MOP_PER_HKD,
    )

    /**
     * Builds a sanitized HKD-anchored rates map, falling back to safe defaults for missing or
     * non-positive values.
     */
    fun buildRatesMap(
        cnyPerHkd: Double? = null,
        mopPerHkd: Double? = null,
    ): Map<CurrencyCode, Double> {
        val safeCny = cnyPerHkd?.takeIf { it.isFinite() && it > 0.0 } ?: DEFAULT_CNY_PER_HKD
        val safeMop = mopPerHkd?.takeIf { it.isFinite() && it > 0.0 } ?: DEFAULT_MOP_PER_HKD
        return mapOf(
            CurrencyCode.HKD to 1.0,
            CurrencyCode.CNY to safeCny,
            CurrencyCode.MOP to safeMop,
        )
    }

    /**
     * Converts [amount] from [from] currency to [to] currency using [rates] (units per 1 HKD).
     */
    fun convert(
        amount: Double,
        from: CurrencyCode,
        to: CurrencyCode,
        rates: Map<CurrencyCode, Double> = DEFAULT_RATES_PER_HKD,
    ): Double {
        if (!amount.isFinite()) return 0.0
        if (from == to) return amount

        val fromRate = resolveRatePerHkd(from, rates)
        val toRate = resolveRatePerHkd(to, rates)
        val amountInHkd = amount / fromRate
        return amountInHkd * toRate
    }

    /**
     * Converts integer minor units (e.g. cents / fen) between currencies, rounding to nearest minor unit.
     */
    fun convertMinorUnits(
        amountMinor: Long,
        from: CurrencyCode,
        to: CurrencyCode,
        rates: Map<CurrencyCode, Double> = DEFAULT_RATES_PER_HKD,
    ): Long {
        if (from == to) return amountMinor
        return convert(amountMinor.toDouble(), from, to, rates).roundToLong()
    }

    /**
     * Converts whole currency units between currencies, rounding to nearest whole unit.
     */
    fun convertWhole(
        amountWhole: Int,
        from: CurrencyCode,
        to: CurrencyCode,
        rates: Map<CurrencyCode, Double> = DEFAULT_RATES_PER_HKD,
    ): Int {
        if (from == to) return amountWhole
        return convert(amountWhole.toDouble(), from, to, rates).roundToInt()
    }

    /**
     * Converts [amount] in [from] currency into all 3 currencies ([ConvertedMoney]).
     */
    fun convertAll(
        amount: Double,
        from: CurrencyCode,
        rates: Map<CurrencyCode, Double> = DEFAULT_RATES_PER_HKD,
    ): ConvertedMoney {
        return ConvertedMoney(
            hkd = convert(amount, from, CurrencyCode.HKD, rates),
            cny = convert(amount, from, CurrencyCode.CNY, rates),
            mop = convert(amount, from, CurrencyCode.MOP, rates),
        )
    }

    fun resolveRatePerHkd(
        currency: CurrencyCode,
        rates: Map<CurrencyCode, Double> = DEFAULT_RATES_PER_HKD,
    ): Double {
        if (currency == CurrencyCode.HKD) return 1.0
        val candidate = rates[currency]
        return if (candidate != null && candidate.isFinite() && candidate > 0.0) {
            candidate
        } else {
            DEFAULT_RATES_PER_HKD.getValue(currency)
        }
    }
}
