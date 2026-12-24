package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.network.ConditionalHttpClient
import com.kelvinyuu.uofaretracker.core.network.HttpFetchResult
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Official HK Express web adapter supporting:
 * - [FeedSourceType.OFFICIAL_OFFERS_HK] (`/zh-hk/offers`)
 * - [FeedSourceType.OFFICIAL_OFFERS_CN] (`/zh-cn/offers` and `/zh-cn` homepage)
 * - [FeedSourceType.OFFICIAL_MEDIA_HK] (`/zh-hk/about-us/media-centre`)
 * - [FeedSourceType.OFFICIAL_ALERTS] (`/zh-cn/plan-your-trip/travel-alerts`)
 *
 * Uses conditional GET (`ETag` / `Last-Modified`) via [ConditionalHttpClient].
 */
@Singleton
class HkExpressOfficialSourceAdapter @Inject constructor(
    private val httpClient: ConditionalHttpClient,
    private val webParser: HkExpressWebParser,
) : PromoSourceAdapter {

    override val supportedTypes: Set<FeedSourceType> = setOf(
        FeedSourceType.OFFICIAL_OFFERS_HK,
        FeedSourceType.OFFICIAL_OFFERS_CN,
        FeedSourceType.OFFICIAL_MEDIA_HK,
        FeedSourceType.OFFICIAL_ALERTS,
    )

    override suspend fun fetch(source: FeedSourceEntity): SourceFetchResult {
        if (source.type !in supportedTypes) {
            return SourceFetchResult.Failure(
                code = -3,
                errorMessage = "Unsupported source type for HkExpressOfficialSourceAdapter: ${source.type}",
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
                val drafts = when (source.type) {
                    FeedSourceType.OFFICIAL_OFFERS_HK,
                    FeedSourceType.OFFICIAL_OFFERS_CN -> webParser.parseOffersHtml(
                        html = httpResult.body,
                        baseUrl = baseUrl,
                        sourceId = source.id,
                    )
                    FeedSourceType.OFFICIAL_MEDIA_HK -> webParser.parseMediaCentreHtml(
                        html = httpResult.body,
                        baseUrl = baseUrl,
                        sourceId = source.id,
                    )
                    FeedSourceType.OFFICIAL_ALERTS -> webParser.parseTravelAlertsHtml(
                        html = httpResult.body,
                        baseUrl = baseUrl,
                        sourceId = source.id,
                    )
                    else -> emptyList()
                }

                SourceFetchResult.Updated(
                    drafts = drafts,
                    etag = httpResult.etag,
                    lastModified = httpResult.lastModified,
                )
            }
        }
    }
}
