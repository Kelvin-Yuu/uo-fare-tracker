package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import kotlinx.serialization.Serializable

/**
 * Persisted HK Express promotion, new-route announcement, or travel alert.
 * Deduplicated via a unique SHA-256 [contentHash].
 */
@Serializable
@Entity(
    tableName = "promo_deals",
    indices = [
        Index(value = ["contentHash"], unique = true),
        Index(value = ["category"]),
        Index(value = ["discoveredAtEpochMs"]),
    ],
)
data class PromoDealEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val contentHash: String,
    val sourceId: Long? = null,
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
    val discoveredAtEpochMs: Long,
    val isBookmarked: Boolean = false,
    val isRead: Boolean = false,
    val isAlarmScheduled: Boolean = false,
    val alarmTargetEpochMs: Long? = null,
)
