package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Type of feed source adapter used to ingest HK Express promotions and alerts.
 */
@Serializable
enum class FeedSourceType {
    OFFICIAL_OFFERS_HK,
    OFFICIAL_OFFERS_CN,
    OFFICIAL_MEDIA_HK,
    OFFICIAL_ALERTS,
    RSS,
    WEBHOOK,
    LOCAL_NOTIF,
    CLOUD_AGGREGATOR;

    companion object {
        fun fromNameOrDefault(name: String?, default: FeedSourceType = OFFICIAL_OFFERS_HK): FeedSourceType {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
