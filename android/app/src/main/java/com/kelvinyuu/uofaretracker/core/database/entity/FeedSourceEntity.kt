package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import kotlinx.serialization.Serializable

/**
 * Configured promotion / announcement source (official HK Express pages, RSS, webhook, or local capture).
 */
@Serializable
@Entity(tableName = "feed_sources")
data class FeedSourceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: FeedSourceType,
    val platform: PromoPlatform,
    val url: String,
    val enabled: Boolean = true,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSyncedAtEpochMs: Long? = null,
    val lastSuccessAtEpochMs: Long? = null,
    val lastError: String? = null,
    val consecutiveFailures: Int = 0,
    val createdAtEpochMs: Long = 0L,
)
