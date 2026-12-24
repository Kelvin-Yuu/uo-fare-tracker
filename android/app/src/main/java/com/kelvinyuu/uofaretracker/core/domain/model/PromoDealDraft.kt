package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Parsed promotion/announcement draft produced by scrapers, feed adapters, or share/notification
 * parsers prior to deduplication and Room persistence.
 */
@Serializable
data class PromoDealDraft(
    val platform: PromoPlatform,
    val category: PromoCategory,
    val title: String,
    val summary: String = "",
    val url: String = "",
    val imageUrl: String? = null,
    val minPriceLabel: String? = null,
    val minPriceHkd: Int? = null,
    val fareTierHint: UoFareTier? = null,
    val promoCode: String? = null,
    val destinationIatas: List<String> = emptyList(),
    val saleStartEpochMs: Long? = null,
    val saleEndEpochMs: Long? = null,
    val travelWindowText: String? = null,
    val publishedAtEpochMs: Long? = null,
    val sourceId: Long? = null,
    val rawPayload: String? = null,
)
