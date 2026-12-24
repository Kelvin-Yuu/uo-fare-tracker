package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Supported display and storage currencies (CNY default, HKD and MOP toggleable).
 */
@Serializable
enum class CurrencyCode(
    val symbol: String,
    val displayNameZhHans: String,
    val displayNameZhHant: String,
    val displayNameEn: String,
) {
    CNY(
        symbol = "¥",
        displayNameZhHans = "人民币",
        displayNameZhHant = "人民幣",
        displayNameEn = "CNY",
    ),
    HKD(
        symbol = "HK\$",
        displayNameZhHans = "港币",
        displayNameZhHant = "港幣",
        displayNameEn = "HKD",
    ),
    MOP(
        symbol = "MOP\$",
        displayNameZhHans = "澳门元",
        displayNameZhHant = "澳門元",
        displayNameEn = "MOP",
    );

    fun format(amount: Double, decimals: Int = 0): String {
        val pattern = "%.${decimals.coerceAtLeast(0)}f"
        val formatted = String.format(Locale.US, pattern, amount)
        return "$symbol$formatted"
    }

    fun formatMinorUnits(amountMinor: Long, showDecimals: Boolean = false): String {
        val major = amountMinor / 100.0
        return if (showDecimals || amountMinor % 100L != 0L) {
            format(major, decimals = 2)
        } else {
            "$symbol${major.roundToLong()}"
        }
    }

    companion object {
        fun fromRaw(raw: String?): CurrencyCode? {
            if (raw.isNullOrBlank()) return null
            val token = raw.trim().uppercase(Locale.US)
            return when {
                token == "CNY" || token == "RMB" || token == "¥" || token == "￥" || token == "人民币" -> CNY
                token == "HKD" || token == "HK\$" || token == "港币" || token == "港幣" -> HKD
                token == "MOP" || token == "MOP\$" || token == "澳门元" || token == "澳門元" -> MOP
                else -> entries.firstOrNull { it.name == token }
            }
        }

        fun fromNameOrDefault(name: String?, default: CurrencyCode = CNY): CurrencyCode {
            return fromRaw(name) ?: default
        }
    }
}
