package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class FareProviderOption(val code: String) {
    AUTO("AUTO"),
    SERP_API("SERP_API"),
    SEARCH_API("SEARCH_API"),
    TRAVELPAYOUTS("TRAVELPAYOUTS"),
    CUSTOM_HTTP("CUSTOM_HTTP"),
    DEMO_MOCK("DEMO_MOCK"),
    MANUAL_ONLY("MANUAL_ONLY");

    companion object {
        fun fromCodeOrDefault(code: String?, default: FareProviderOption = AUTO): FareProviderOption {
            if (code.isNullOrBlank()) return default
            val normalized = code.trim().uppercase(Locale.US)
            return entries.firstOrNull { it.code == normalized || it.name == normalized } ?: default
        }
    }
}
