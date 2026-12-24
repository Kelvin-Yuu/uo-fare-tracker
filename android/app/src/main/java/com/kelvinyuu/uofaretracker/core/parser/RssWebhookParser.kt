package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import java.net.URI
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

/**
 * Parses RSS 2.0 (`<item>`), Atom 1.0 (`<entry>`), and JSON Webhook payloads
 * into [PromoDealDraft] items, reusing [HkExpressWebParser] heuristics for
 * fare price, promo code, fare tier, destination IATAs, and category classification.
 */
@Singleton
class RssWebhookParser @Inject constructor(
    private val json: Json,
    private val webParser: HkExpressWebParser,
) {

    fun parseFeed(
        rawBody: String,
        sourceType: FeedSourceType,
        baseUrl: String = "",
        sourceId: Long? = null,
        platform: PromoPlatform = PromoPlatform.COMMUNITY_RSS,
    ): List<PromoDealDraft> {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return emptyList()

        return when (sourceType) {
            FeedSourceType.WEBHOOK -> parseWebhookJson(trimmed, baseUrl, sourceId, platform)
            FeedSourceType.RSS -> {
                if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    parseWebhookJson(trimmed, baseUrl, sourceId, platform)
                } else {
                    parseRssOrAtom(trimmed, baseUrl, sourceId, platform)
                }
            }
            else -> emptyList()
        }
    }

    fun parseRssOrAtom(
        xml: String,
        baseUrl: String = "",
        sourceId: Long? = null,
        platform: PromoPlatform = PromoPlatform.COMMUNITY_RSS,
    ): List<PromoDealDraft> {
        if (xml.isBlank()) return emptyList()
        val doc = Jsoup.parse(xml, baseUrl, Parser.xmlParser())
        val drafts = mutableListOf<PromoDealDraft>()

        val rssItems = doc.select("rss > channel > item, channel > item, item")
        if (rssItems.isNotEmpty()) {
            for (item in rssItems) {
                val rawTitle = item.selectFirst("title")?.text().orEmpty()
                val title = cleanText(rawTitle)
                if (title.length < 2) continue

                val rawLink = item.selectFirst("link")?.text()?.trim()
                    ?.ifBlank { null }
                    ?: item.selectFirst("guid")?.let { guid ->
                        val isPerma = !guid.hasAttr("isPermaLink") ||
                            !guid.attr("isPermaLink").equals("false", ignoreCase = true)
                        guid.text().trim().takeIf { isPerma && it.startsWith("http") }
                    }.orEmpty()
                val resolvedUrl = resolveUrl(baseUrl, rawLink)

                val rawDesc = item.selectFirst("content|encoded, encoded, description")?.text().orEmpty()
                val summary = cleanHtmlText(rawDesc)

                val imageUrl = item.selectFirst("enclosure[url]")?.attr("url")?.trim()
                    ?.ifBlank { null }
                    ?: item.selectFirst("media|content[url], media|thumbnail[url]")?.attr("url")?.trim()
                        ?.ifBlank { null }
                    ?: extractFirstImageFromHtml(rawDesc, baseUrl)

                val pubDateRaw = item.selectFirst("pubDate, dc|date, date")?.text()?.trim()
                val publishedAt = parseFlexibleTimestamp(pubDateRaw)

                drafts.add(
                    buildDraft(
                        title = title,
                        summary = summary,
                        url = resolvedUrl,
                        imageUrl = imageUrl?.let { resolveUrl(baseUrl, it) }?.ifBlank { null },
                        publishedAtEpochMs = publishedAt,
                        sourceId = sourceId,
                        platform = platform,
                        rawPayload = item.outerHtml(),
                    ),
                )
            }
            return deduplicate(drafts)
        }

        val atomEntries = doc.select("feed > entry, entry")
        for (entry in atomEntries) {
            val rawTitle = entry.selectFirst("title")?.text().orEmpty()
            val title = cleanText(rawTitle)
            if (title.length < 2) continue

            val linkElem = entry.selectFirst("link[rel=alternate][href], link[href]")
            val rawLink = linkElem?.attr("href")?.trim()
                ?.ifBlank { null }
                ?: entry.selectFirst("link")?.text()?.trim()
                .orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, rawLink)

            val rawSummary = entry.selectFirst("content")?.text()
                ?.ifBlank { null }
                ?: entry.selectFirst("summary")?.text()
                .orEmpty()
            val summary = cleanHtmlText(rawSummary)

            val imageUrl = entry.selectFirst("link[rel=enclosure][href]")?.attr("href")?.trim()
                ?.ifBlank { null }
                ?: entry.selectFirst("media|thumbnail[url], media|content[url]")?.attr("url")?.trim()
                    ?.ifBlank { null }
                ?: extractFirstImageFromHtml(rawSummary, baseUrl)

            val pubDateRaw = entry.selectFirst("published, updated")?.text()?.trim()
            val publishedAt = parseFlexibleTimestamp(pubDateRaw)

            drafts.add(
                buildDraft(
                    title = title,
                    summary = summary,
                    url = resolvedUrl,
                    imageUrl = imageUrl?.let { resolveUrl(baseUrl, it) }?.ifBlank { null },
                    publishedAtEpochMs = publishedAt,
                    sourceId = sourceId,
                    platform = platform,
                    rawPayload = entry.outerHtml(),
                ),
            )
        }

        return deduplicate(drafts)
    }

    fun parseWebhookJson(
        rawJson: String,
        baseUrl: String = "",
        sourceId: Long? = null,
        platform: PromoPlatform = PromoPlatform.COMMUNITY_RSS,
    ): List<PromoDealDraft> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val itemObjects = extractWebhookObjects(root)
        if (itemObjects.isEmpty()) return emptyList()

        val drafts = itemObjects.mapNotNull { obj ->
            val rawTitle = firstString(obj, TITLE_KEYS) ?: return@mapNotNull null
            val title = cleanText(rawTitle)
            if (title.length < 2) return@mapNotNull null

            val rawSummary = firstString(obj, SUMMARY_KEYS).orEmpty()
            val summary = cleanHtmlText(rawSummary)
            val rawUrl = firstString(obj, URL_KEYS).orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, rawUrl)
            val rawImage = firstString(obj, IMAGE_KEYS)?.let { resolveUrl(baseUrl, it) }?.ifBlank { null }

            val publishedAt = extractTimestampFromObject(obj)
            val explicitPriceLabel = firstString(obj, PRICE_KEYS)?.let { cleanText(it) }?.ifBlank { null }
            val explicitPriceHkd = firstInt(obj, listOf("minPriceHkd", "min_price_hkd"))
            val explicitPromoCode = firstString(obj, listOf("promoCode", "promo_code", "code"))
                ?.trim()?.uppercase(Locale.US)?.ifBlank { null }
            val explicitCategory = firstString(obj, listOf("category"))?.let { rawCat ->
                PromoCategory.entries.firstOrNull { it.name.equals(rawCat.trim(), ignoreCase = true) }
            }
            val explicitPlatform = firstString(obj, listOf("platform"))?.let { rawPlat ->
                PromoPlatform.entries.firstOrNull { it.name.equals(rawPlat.trim(), ignoreCase = true) }
            } ?: platform
            val travelWindow = firstString(obj, listOf("travelWindow", "travel_window", "travelWindowText"))
                ?.let { cleanText(it) }?.ifBlank { null }

            buildDraft(
                title = title,
                summary = summary,
                url = resolvedUrl,
                imageUrl = rawImage,
                publishedAtEpochMs = publishedAt,
                sourceId = sourceId,
                platform = explicitPlatform,
                explicitCategory = explicitCategory,
                explicitPriceLabel = explicitPriceLabel,
                explicitPriceHkd = explicitPriceHkd,
                explicitPromoCode = explicitPromoCode,
                travelWindowText = travelWindow,
                rawPayload = obj.toString(),
            )
        }

        return deduplicate(drafts)
    }

    private fun buildDraft(
        title: String,
        summary: String,
        url: String,
        imageUrl: String?,
        publishedAtEpochMs: Long?,
        sourceId: Long?,
        platform: PromoPlatform,
        explicitCategory: PromoCategory? = null,
        explicitPriceLabel: String? = null,
        explicitPriceHkd: Int? = null,
        explicitPromoCode: String? = null,
        travelWindowText: String? = null,
        rawPayload: String? = null,
    ): PromoDealDraft {
        val combined = listOfNotNull(title, summary, explicitPriceLabel).joinToString(" ")
        val (extractedPriceLabel, extractedPriceHkd) = webParser.extractMinPrice(combined)
        val finalPriceLabel = explicitPriceLabel ?: extractedPriceLabel
        val finalPriceHkd = explicitPriceHkd ?: extractedPriceHkd
        val category = explicitCategory ?: webParser.classifyCategory(
            title = title,
            summary = summary,
            url = url,
        )

        return PromoDealDraft(
            platform = platform,
            category = category,
            title = title,
            summary = summary,
            url = url,
            imageUrl = imageUrl,
            minPriceLabel = finalPriceLabel,
            minPriceHkd = finalPriceHkd,
            fareTierHint = webParser.extractFareTierHint(combined),
            promoCode = explicitPromoCode ?: webParser.extractPromoCode(combined),
            destinationIatas = webParser.extractDestinationIatas(combined),
            travelWindowText = travelWindowText,
            publishedAtEpochMs = publishedAtEpochMs,
            sourceId = sourceId,
            rawPayload = rawPayload,
        )
    }

    private fun extractWebhookObjects(root: JsonElement): List<JsonObject> {
        return when (root) {
            is JsonArray -> root.mapNotNull { it as? JsonObject }
            is JsonObject -> {
                for (key in ARRAY_CONTAINER_KEYS) {
                    val elem = root[key]
                    if (elem is JsonArray) {
                        return elem.mapNotNull { it as? JsonObject }
                    }
                    if (elem is JsonObject) {
                        for (nestedKey in ARRAY_CONTAINER_KEYS) {
                            val nested = elem[nestedKey]
                            if (nested is JsonArray) {
                                return nested.mapNotNull { it as? JsonObject }
                            }
                        }
                    }
                }
                if (firstString(root, TITLE_KEYS) != null) listOf(root) else emptyList()
            }
            else -> emptyList()
        }
    }

    private fun extractTimestampFromObject(obj: JsonObject): Long? {
        for (key in TIMESTAMP_KEYS) {
            val elem = obj[key] as? JsonPrimitive ?: continue
            elem.longOrNull?.let { num ->
                if (num > 1_000_000_000_000L) return num
                if (num > 1_000_000_000L) return num * 1000L
            }
            elem.contentOrNull?.let { str ->
                parseFlexibleTimestamp(str)?.let { return it }
            }
        }
        return null
    }

    internal fun parseFlexibleTimestamp(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()

        // Epoch millis / seconds string
        trimmed.toLongOrNull()?.let { num ->
            if (num > 1_000_000_000_000L) return num
            if (num > 1_000_000_000L) return num * 1000L
        }

        // RFC 1123 (standard RSS <pubDate>, e.g. "Mon, 15 Jul 2026 09:20:00 +0800" or "GMT")
        runCatching {
            ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli().takeIf { it > 0L }
        }.getOrNull()?.let { return it }

        // ISO-8601 / OffsetDateTime / Instant / Chinese / English dates via HkExpressWebParser
        webParser.parsePublishDateEpochMs(trimmed)?.let { return it }

        runCatching {
            OffsetDateTime.parse(trimmed).toInstant().toEpochMilli().takeIf { it > 0L }
        }.getOrNull()?.let { return it }

        runCatching {
            Instant.parse(trimmed).toEpochMilli().takeIf { it > 0L }
        }.getOrNull()?.let { return it }

        return null
    }

    private fun extractFirstImageFromHtml(html: String, baseUrl: String): String? {
        if (html.isBlank() || !html.contains("<img", ignoreCase = true)) return null
        val src = Jsoup.parseBodyFragment(html).selectFirst("img[src]")?.attr("src")?.trim()
        return src?.takeIf { it.isNotBlank() }?.let { resolveUrl(baseUrl, it) }
    }

    private fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        return Jsoup.parseBodyFragment(raw)
            .text()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanText(raw: String): String =
        raw.replace(Regex("""\s+"""), " ").trim()

    private fun resolveUrl(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        if (baseUrl.isBlank()) return trimmed
        return runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
    }

    private fun firstString(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val prim = obj[key] as? JsonPrimitive ?: continue
            val value = prim.contentOrNull
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun firstInt(obj: JsonObject, keys: List<String>): Int? {
        for (key in keys) {
            val prim = obj[key] as? JsonPrimitive ?: continue
            prim.intOrNull?.let { return it }
        }
        return null
    }

    private fun deduplicate(drafts: List<PromoDealDraft>): List<PromoDealDraft> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<PromoDealDraft>()
        for (draft in drafts) {
            val normUrl = draft.url.trim().lowercase(Locale.US).trimEnd('/')
            val normTitle = draft.title.trim().lowercase(Locale.ROOT)
            val key = if (normUrl.isNotBlank()) "$normUrl|$normTitle" else normTitle
            if (seen.add(key)) {
                result.add(draft)
            }
        }
        return result
    }

    companion object {
        private val ARRAY_CONTAINER_KEYS = listOf(
            "items", "data", "entries", "articles", "deals", "records", "list",
        )
        private val TITLE_KEYS = listOf("title", "headline", "name", "subject")
        private val SUMMARY_KEYS = listOf("summary", "description", "content", "text", "body", "excerpt")
        private val URL_KEYS = listOf("url", "link", "href", "permalink")
        private val IMAGE_KEYS = listOf("imageUrl", "image_url", "image", "cover", "thumbnail")
        private val PRICE_KEYS = listOf("minPriceLabel", "priceLabel", "priceText", "price", "minPrice")
        private val TIMESTAMP_KEYS = listOf(
            "publishedAt", "published_at", "pubDate", "createdAt", "created_at",
            "updatedAt", "updated_at", "timestamp", "date",
        )
    }
}
