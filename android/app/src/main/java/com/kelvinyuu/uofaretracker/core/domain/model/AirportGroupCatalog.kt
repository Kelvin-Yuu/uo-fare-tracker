package com.kelvinyuu.uofaretracker.core.domain.model

import java.util.Locale

data class AirportGroup(
    val code: String,
    val displayBadge: String,
    val memberIatas: List<String>,
    val nameZhHans: String,
    val nameZhHant: String,
    val nameEn: String,
    val region: String,
    val otaCityCode: String,
)

object AirportGroupCatalog {
    const val CODE_TOKYO_ALL = "TYO"
    const val CODE_BANGKOK_ALL = "BKK_ALL"

    val allGroups: List<AirportGroup> = listOf(
        AirportGroup(
            code = CODE_TOKYO_ALL,
            displayBadge = "TYO",
            memberIatas = listOf("NRT", "HND"),
            nameZhHans = "东京（所有机场）",
            nameZhHant = "東京（所有機場）",
            nameEn = "Tokyo (All Airports)",
            region = "JP",
            otaCityCode = "TYO",
        ),
        AirportGroup(
            code = CODE_BANGKOK_ALL,
            displayBadge = "BKK/DMK",
            memberIatas = listOf("BKK", "DMK"),
            nameZhHans = "曼谷（所有机场）",
            nameZhHant = "曼谷（所有機場）",
            nameEn = "Bangkok (All Airports)",
            region = "SEA",
            otaCityCode = "BKK",
        ),
    )

    fun findByCode(code: String?): AirportGroup? {
        if (code.isNullOrBlank()) return null
        val normalized = code.trim().uppercase(Locale.US)
        return allGroups.firstOrNull { it.code == normalized }
    }

    fun expandToIatas(codeOrIata: String): List<String> {
        val group = findByCode(codeOrIata)
        if (group != null) return group.memberIatas
        val normalized = codeOrIata.trim().uppercase(Locale.US)
        return if (normalized.isNotEmpty()) listOf(normalized) else emptyList()
    }

    fun toGoogleFlightsAirportParam(codeOrIata: String): String {
        val group = findByCode(codeOrIata)
        if (group != null) return group.memberIatas.joinToString(",")
        return codeOrIata.trim().uppercase(Locale.US)
    }

    fun toOtaCityCode(codeOrIata: String): String {
        val group = findByCode(codeOrIata)
        if (group != null) return group.otaCityCode
        return codeOrIata.trim().uppercase(Locale.US)
    }

    fun displayCode(codeOrIata: String): String {
        val group = findByCode(codeOrIata)
        if (group != null) return group.displayBadge
        return codeOrIata.trim().uppercase(Locale.US)
    }

    fun isMultiAirportGroup(codeOrIata: String): Boolean = findByCode(codeOrIata) != null
}
