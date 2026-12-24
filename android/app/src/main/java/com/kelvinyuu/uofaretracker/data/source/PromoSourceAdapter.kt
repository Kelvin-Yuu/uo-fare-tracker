package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft

sealed interface SourceFetchResult {
    data class Updated(
        val drafts: List<PromoDealDraft>,
        val etag: String?,
        val lastModified: String?,
    ) : SourceFetchResult

    data object NotModified : SourceFetchResult

    data class Failure(
        val code: Int,
        val errorMessage: String,
    ) : SourceFetchResult
}

/**
 * Pluggable ingestion adapter contract for official HK Express web pages,
 * RSS feeds, webhooks, or future Phase 2 cloud aggregator endpoints.
 */
interface PromoSourceAdapter {
    val supportedTypes: Set<FeedSourceType>

    suspend fun fetch(source: FeedSourceEntity): SourceFetchResult
}
