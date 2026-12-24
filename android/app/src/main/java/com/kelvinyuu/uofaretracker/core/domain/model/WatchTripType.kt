package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class WatchTripType {
    ONE_WAY,
    ROUND_TRIP,
    MULTI_CITY;

    companion object {
        fun fromNameOrDefault(name: String?, default: WatchTripType = ROUND_TRIP): WatchTripType {
            if (name.isNullOrBlank()) return default
            val normalized = name.trim().uppercase(Locale.US)
            return entries.firstOrNull { it.name == normalized } ?: default
        }
    }
}
