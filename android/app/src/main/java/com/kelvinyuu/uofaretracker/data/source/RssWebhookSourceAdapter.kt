package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.network.ConditionalHttpClient
import com.kelvinyuu.uofaretracker.core.network.HttpFetchResult
import com.kelvinyuu.uofaretracker.core.parser.RssWebhookParser
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PromoSourceAdapter] for user-configured [FeedSourceType.RSS] (RSS 2.0 / Atom 1.0)
 * and [FeedSourceType.WEBHOOK] (JSON feed) endpoints.
 */
@Singleton
class RssWebhookSourceAdapter @Inject constructor(
    private val httpClient: ConditionalHttpClient,
    private val rssWebhookParser: RssWebhookParser,
) : PromoSourceAdapter {

    override val supportedTypes: Set<FeedSourceType> = setOf(
        FeedSourceType.RSS,
        FeedSourceType.WEBHOOK,
    )

    override suspend fun fetch(source: FeedSourceEntity): SourceFetchResult {
        if (source.type !in supportedTypes) {
            return SourceFetchResult.Failure(
                code = -3,
                errorMessage = "Unsupported source type for RssWebhookSourceAdapter: ${source.type}",
            )
        }

        val httpResult = httpClient.fetch(
            url = source.url,
            etag = source.etag,
            lastModified = source.lastModified,
        )

        return when (httpResult) {
            is HttpFetchResult.NotModified -> SourceFetchResult.NotModified
            is HttpFetchResult.HttpError -> SourceFetchResult.Failure(
                code = httpResult.code,
                errorMessage = httpResult.message,
            )
            is HttpFetchResult.Modified -> {
                val baseUrl = httpResult.finalUrl.ifBlank { source.url }
                val drafts = rssWebhookParser.parseFeed(
                    rawBody = httpResult.body,
                    sourceType = source.type,
                    baseUrl = baseUrl,
                    sourceId = source.id,
                    platform = source.platform,
                )
                SourceFetchResult.Updated(
                    drafts = drafts,
                    etag = httpResult.etag,
                    lastModified = httpResult.lastModified,
                )
            }
        }
    }
}
