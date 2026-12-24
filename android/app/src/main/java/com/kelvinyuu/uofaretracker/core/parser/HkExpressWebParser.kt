package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parses HK Express official web pages:
 * - `/zh-hk/offers` and `/zh-cn/offers` (Next.js `__NEXT_DATA__` first, semantic DOM fallback)
 * - `/zh-hk/about-us/media-centre` (press releases)
 * - Homepage/header Important Travel Alerts
 */
@Singleton
class HkExpressWebParser @Inject constructor(
    private val json: Json,
) {
    fun parseOffersHtml(
        html: String,
        baseUrl: String = OFFICIAL_BASE_URL,
        sourceId: Long? = null,
    ): List<PromoDealDraft> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val results = mutableListOf<PromoDealDraft>()

        // 1. Extract travel alert banners first (from both Next.js payload and DOM)
        results.addAll(extractNextDataAlerts(doc, baseUrl, sourceId))
        results.addAll(extractDomAlerts(doc, baseUrl, sourceId))

        // 2. Try Next.js __NEXT_DATA__ JSON offers first
        val nextDataOffers = extractNextDataOffers(doc, baseUrl, sourceId)
        if (nextDataOffers.isNotEmpty()) {
            results.addAll(nextDataOffers)
        } else {
            // 3. Semantic Jsoup DOM card fallback
            results.addAll(extractDomOfferCards(doc, baseUrl, sourceId))
        }

        return deduplicateDrafts(results)
    }

    fun parseMediaCentreHtml(
        html: String,
        baseUrl: String = OFFICIAL_BASE_URL,
        sourceId: Long? = null,
    ): List<PromoDealDraft> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)

        val fromNextData = extractNextDataMediaItems(doc, baseUrl, sourceId)
        val rawItems = if (fromNextData.isNotEmpty()) {
            fromNextData
        } else {
            extractDomMediaItems(doc, baseUrl, sourceId)
        }

        return deduplicateDrafts(rawItems)
    }

    fun parseTravelAlertsHtml(
        html: String,
        baseUrl: String = OFFICIAL_BASE_URL,
        sourceId: Long? = null,
    ): List<PromoDealDraft> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        val results = mutableListOf<PromoDealDraft>()
        results.addAll(extractNextDataAlerts(doc, baseUrl, sourceId))
        results.addAll(extractDomAlerts(doc, baseUrl, sourceId))
        return deduplicateDrafts(results)
    }

    fun classifyCategory(
        title: String,
        summary: String = "",
        url: String = "",
        isExplicitAlert: Boolean = false,
    ): PromoCategory {
        if (isExplicitAlert) return PromoCategory.TRAVEL_ALERT

        val titleLower = title.lowercase(Locale.ROOT)
        val combined = "$title $summary $url".lowercase(Locale.ROOT)

        // 1. Travel Alerts take top precedence when operational/airport/safety terms appear
        if (TRAVEL_ALERT_KEYWORDS.any { combined.contains(it) }) {
            return PromoCategory.TRAVEL_ALERT
        }

        // 2. Partner / Non-flight offers (Klook, HSBC, insurance, rental car, hotel, bus)
        val titleHasPartner = PARTNER_KEYWORDS.any { titleLower.contains(it) }
        val combinedHasPartner = PARTNER_KEYWORDS.any { combined.contains(it) }
        val hasStrongAirfareSignal = AIRFARE_STRONG_KEYWORDS.any { titleLower.contains(it) } ||
            NEW_ROUTE_KEYWORDS.any { titleLower.contains(it) }
        if (titleHasPartner || (combinedHasPartner && !hasStrongAirfareSignal)) {
            return PromoCategory.PARTNER_OTHER
        }

        // 3. New Route launches
        if (NEW_ROUTE_KEYWORDS.any { combined.contains(it) }) {
            return PromoCategory.NEW_ROUTE
        }

        // 4. Default: flight flash sales & fare promotions
        return PromoCategory.FLASH_SALE
    }

    fun extractMinPrice(text: String): Pair<String?, Int?> {
        val hkdMatch = HKD_PRICE_REGEX.find(text)
        if (hkdMatch != null) {
            val numberStr = hkdMatch.groupValues[1].replace(",", "")
            val amount = numberStr.toIntOrNull()
            val fullLabel = hkdMatch.value.trim().replace(Regex("""\s+"""), " ")
            return fullLabel to amount
        }

        val cnyMatch = CNY_PRICE_REGEX.find(text)
        if (cnyMatch != null) {
            val fullLabel = cnyMatch.value.trim().replace(Regex("""\s+"""), " ")
            return fullLabel to null
        }

        return null to null
    }

    fun extractFareTierHint(text: String): UoFareTier? {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("ultra lite") || lower.contains("轻便飞") || lower.contains("輕便飛") ->
                UoFareTier.ULTRA_LITE
            lower.contains("essential") || lower.contains("随心飞") || lower.contains("隨心飛") ->
                UoFareTier.ESSENTIAL
            Regex("""\bmax\b""").containsMatchIn(lower) || lower.contains("无忧飞") || lower.contains("無憂飛") ->
                UoFareTier.MAX
            Regex("""\blite\b""").containsMatchIn(lower) || lower.contains("经济飞") || lower.contains("經濟飛") ->
                UoFareTier.LITE
            else -> null
        }
    }

    fun extractPromoCode(text: String): String? {
        for (match in PROMO_CODE_REGEX.findAll(text)) {
            val code = match.groupValues.drop(1).firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.uppercase(Locale.US)
                ?: continue
            if (code.length in 4..20 &&
                code !in PROMO_CODE_STOPWORDS &&
                code.any { it.isDigit() }
            ) {
                return code
            }
        }
        return null
    }

    fun extractDestinationIatas(text: String): List<String> {
        val found = LinkedHashSet<String>()

        // 1. Explicit 3-letter IATA codes from HK Express route network
        for (match in IATA_TOKEN_REGEX.findAll(text)) {
            val code = match.groupValues[1].uppercase(Locale.US)
            if (code in BookingConfirmationTextParser.KNOWN_UO_IATAS) {
                found.add(code)
            }
        }

        // 2. City name hints for headlines that omit explicit IATA codes
        for ((keyword, iata) in CITY_TO_IATA_HINTS) {
            if (text.contains(keyword, ignoreCase = true)) {
                found.add(iata)
            }
        }

        // Exclude origin hub HKG when specific destination airports are also present
        if (found.size > 1) {
            found.remove("HKG")
        }
        return found.toList()
    }

    internal fun parseBookingWindow(bookingPeriod: String?): Pair<Long?, Long?> {
        if (bookingPeriod.isNullOrBlank()) return null to null
        val dateTimes = DATE_TIME_REGEX.findAll(bookingPeriod).mapNotNull { m ->
            runCatching {
                val year = m.groupValues[1].toInt()
                if (year <= 1970) return@mapNotNull null
                val epochMs = LocalDateTime.of(
                    year,
                    m.groupValues[2].toInt(),
                    m.groupValues[3].toInt(),
                    m.groupValues[4].toInt(),
                    m.groupValues[5].toInt(),
                ).atZone(HK_ZONE).toInstant().toEpochMilli()
                epochMs.takeIf { it > 0L }
            }.getOrNull()
        }.toList()
        if (dateTimes.isNotEmpty()) {
            return dateTimes.getOrNull(0) to dateTimes.getOrNull(1)
        }

        val dates = ISO_DATE_REGEX.findAll(bookingPeriod).mapNotNull { m ->
            runCatching {
                val year = m.groupValues[1].toInt()
                if (year <= 1970) return@mapNotNull null
                LocalDate.of(
                    year,
                    m.groupValues[2].toInt(),
                    m.groupValues[3].toInt(),
                )
            }.getOrNull()
        }.toList()
        if (dates.isNotEmpty()) {
            val start = dates.getOrNull(0)?.atStartOfDay(HK_ZONE)?.toInstant()?.toEpochMilli()
                ?.takeIf { it > 0L }
            val end = dates.getOrNull(1)?.atTime(23, 59)?.atZone(HK_ZONE)?.toInstant()?.toEpochMilli()
                ?.takeIf { it > 0L }
            return start to end
        }
        return null to null
    }

    internal fun parsePublishDateEpochMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()

        runCatching {
            val odt = OffsetDateTime.parse(trimmed)
            if (odt.year <= 1970) return@runCatching null
            odt.toInstant().toEpochMilli().takeIf { it > 0L }
        }.getOrNull()?.let { return it }

        runCatching {
            val inst = Instant.parse(trimmed)
            if (LocalDateTime.ofInstant(inst, HK_ZONE).year <= 1970) return@runCatching null
            inst.toEpochMilli().takeIf { it > 0L }
        }.getOrNull()?.let { return it }

        ISO_DATE_REGEX.find(trimmed)?.let { m ->
            return runCatching {
                val year = m.groupValues[1].toInt()
                if (year <= 1970) return@runCatching null
                LocalDate.of(
                    year,
                    m.groupValues[2].toInt(),
                    m.groupValues[3].toInt(),
                ).atStartOfDay(HK_ZONE).toInstant().toEpochMilli().takeIf { it > 0L }
            }.getOrNull()
        }

        ZH_DATE_REGEX.find(trimmed)?.let { m ->
            return runCatching {
                val year = m.groupValues[1].toInt()
                if (year <= 1970) return@runCatching null
                LocalDate.of(
                    year,
                    m.groupValues[2].toInt(),
                    m.groupValues[3].toInt(),
                ).atStartOfDay(HK_ZONE).toInstant().toEpochMilli().takeIf { it > 0L }
            }.getOrNull()
        }

        EN_DATE_REGEX.find(trimmed)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return null
            val month = parseEnglishMonth(m.groupValues[2]) ?: return null
            val year = m.groupValues[3].toIntOrNull() ?: return null
            if (year <= 1970) return null
            return runCatching {
                LocalDate.of(year, month, day).atStartOfDay(HK_ZONE).toInstant().toEpochMilli()
                    .takeIf { it > 0L }
            }.getOrNull()
        }

        return null
    }

    private fun extractNextDataRoot(doc: Document): JsonObject? {
        val script = doc.selectFirst("script#__NEXT_DATA__") ?: return null
        val raw = script.data().ifBlank { script.html() }.trim()
        if (raw.isBlank()) return null
        return runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    private fun extractNextDataOffers(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val root = extractNextDataRoot(doc) ?: return emptyList()
        val results = mutableListOf<PromoDealDraft>()

        // 1. Sitecore JSS component-based extraction
        val sitecoreOffers = mutableListOf<JsonObject>()
        collectSitecoreOfferItems(root, sitecoreOffers)
        for (obj in sitecoreOffers) {
            buildDraftFromJsonObject(
                obj = obj,
                baseUrl = baseUrl,
                platform = PromoPlatform.WEBSITE,
                sourceId = sourceId,
                isExplicitAlert = false,
            )?.let { results.add(it) }
        }

        // 2. Legacy flat-JSON collection fallback
        val offerObjects = mutableListOf<JsonObject>()
        collectCandidateJsonObjects(
            element = root,
            parentKey = null,
            targetKeys = OFFER_COLLECTION_KEYS,
            excludedKeys = ALERT_COLLECTION_KEYS,
            sink = offerObjects,
        )
        for (obj in offerObjects) {
            buildDraftFromJsonObject(
                obj = obj,
                baseUrl = baseUrl,
                platform = PromoPlatform.WEBSITE,
                sourceId = sourceId,
                isExplicitAlert = false,
            )?.let { results.add(it) }
        }

        return results
    }

    private fun extractNextDataAlerts(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val root = extractNextDataRoot(doc) ?: return emptyList()
        val results = mutableListOf<PromoDealDraft>()

        // 1. Sitecore JSS FaqSectionAccordion travel alerts
        val sitecoreAlerts = mutableListOf<JsonObject>()
        collectSitecoreAlertItems(root, sitecoreAlerts)
        for (obj in sitecoreAlerts) {
            buildDraftFromJsonObject(
                obj = obj,
                baseUrl = baseUrl,
                platform = PromoPlatform.WEBSITE,
                sourceId = sourceId,
                isExplicitAlert = true,
                fallbackUrl = baseUrl,
            )?.let { results.add(it) }
        }

        // 2. Legacy flat-JSON collection fallback
        val alertObjects = mutableListOf<JsonObject>()
        collectCandidateJsonObjects(
            element = root,
            parentKey = null,
            targetKeys = ALERT_COLLECTION_KEYS,
            excludedKeys = emptySet(),
            sink = alertObjects,
        )
        for (obj in alertObjects) {
            buildDraftFromJsonObject(
                obj = obj,
                baseUrl = baseUrl,
                platform = PromoPlatform.WEBSITE,
                sourceId = sourceId,
                isExplicitAlert = true,
            )?.let { results.add(it) }
        }

        return results
    }

    private fun extractNextDataMediaItems(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val root = extractNextDataRoot(doc) ?: return emptyList()
        val mediaObjects = mutableListOf<JsonObject>()
        collectCandidateJsonObjects(
            element = root,
            parentKey = null,
            targetKeys = MEDIA_COLLECTION_KEYS,
            excludedKeys = ALERT_COLLECTION_KEYS,
            sink = mediaObjects,
        )

        return mediaObjects.mapNotNull { obj ->
            buildDraftFromJsonObject(
                obj = obj,
                baseUrl = baseUrl,
                platform = PromoPlatform.MEDIA_CENTRE,
                sourceId = sourceId,
                isExplicitAlert = false,
            )
        }
    }

    private fun collectSitecoreOfferItems(
        element: JsonElement,
        sink: MutableList<JsonObject>,
    ) {
        when (element) {
            is JsonObject -> {
                val componentName = element["componentName"]
                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                val fields = element["fields"] as? JsonObject
                if (componentName != null && fields != null) {
                    when (componentName) {
                        "ThreeColumnPickingContent" -> {
                            (fields["items"] as? JsonArray)?.forEach { item ->
                                if (item is JsonObject && hasTitleField(item)) sink.add(item)
                            }
                        }
                        "ImageWithTextBlock" -> {
                            val items = (fields["Items"] as? JsonArray) ?: (fields["items"] as? JsonArray)
                            items?.forEach { item ->
                                if (item is JsonObject && hasTitleField(item)) sink.add(item)
                            }
                        }
                        "CardSlider" -> {
                            val items = (fields["items"] as? JsonArray) ?: (fields["cards"] as? JsonArray)
                            items?.forEach { item ->
                                if (item is JsonObject && hasTitleField(item)) sink.add(item)
                            }
                        }
                        "HeroBannerCarousel" -> {
                            (fields["banners"] as? JsonArray)?.forEach { item ->
                                if (item is JsonObject && !shouldSkipHeroBanner(item) && hasTitleField(item)) {
                                    sink.add(item)
                                }
                            }
                        }
                    }
                }
                for ((key, value) in element) {
                    val lowerKey = key.lowercase(Locale.US)
                    if (NOISE_KEY_FRAGMENTS.any { lowerKey.contains(it) }) continue
                    collectSitecoreOfferItems(value, sink)
                }
            }
            is JsonArray -> element.forEach { collectSitecoreOfferItems(it, sink) }
            else -> Unit
        }
    }

    private fun collectSitecoreAlertItems(
        element: JsonElement,
        sink: MutableList<JsonObject>,
    ) {
        when (element) {
            is JsonObject -> {
                val componentName = element["componentName"]
                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                val fields = element["fields"] as? JsonObject
                if (componentName == "FaqSectionAccordion" && fields != null) {
                    (fields["tabs"] as? JsonArray)?.forEach { tab ->
                        val tabFields = (tab as? JsonObject)?.get("fields") as? JsonObject
                        val items = tabFields?.get("items") as? JsonArray
                        items?.forEach { item ->
                            if (item is JsonObject && hasTitleField(item)) {
                                sink.add(item)
                            }
                        }
                    }
                }
                for ((key, value) in element) {
                    val lowerKey = key.lowercase(Locale.US)
                    if (NOISE_KEY_FRAGMENTS.any { lowerKey.contains(it) }) continue
                    collectSitecoreAlertItems(value, sink)
                }
            }
            is JsonArray -> element.forEach { collectSitecoreAlertItems(it, sink) }
            else -> Unit
        }
    }

    private fun shouldSkipHeroBanner(banner: JsonObject): Boolean {
        val fields = banner["fields"] as? JsonObject
        val ctaHref = fields?.get("cta")
            ?.let { it as? JsonObject }
            ?.get("value")
            ?.let { it as? JsonObject }
            ?.get("href")
            ?.let { it as? JsonPrimitive }
            ?.contentOrNull
            ?.trim()
            .orEmpty()
        if (ctaHref.isBlank()) return true
        val itemUrl = (banner["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        return ctaHref.contains("/Archive/", ignoreCase = true) ||
            itemUrl.contains("/Archive/", ignoreCase = true)
    }

    private fun collectCandidateJsonObjects(
        element: JsonElement,
        parentKey: String?,
        targetKeys: Set<String>,
        excludedKeys: Set<String>,
        sink: MutableList<JsonObject>,
    ) {
        when (element) {
            is JsonObject -> {
                for ((key, value) in element) {
                    val lowerKey = key.lowercase(Locale.US)
                    if (lowerKey in excludedKeys) continue
                    if (NOISE_KEY_FRAGMENTS.any { lowerKey.contains(it) }) continue
                    if (value is JsonArray && targetKeys.any { lowerKey.contains(it) }) {
                        value.forEach { item ->
                            if (item is JsonObject && hasTitleField(item)) {
                                sink.add(item)
                            }
                        }
                    } else {
                        collectCandidateJsonObjects(value, lowerKey, targetKeys, excludedKeys, sink)
                    }
                }
            }
            is JsonArray -> {
                val underTarget = parentKey != null && targetKeys.any { parentKey.contains(it) }
                element.forEach { item ->
                    if (underTarget && item is JsonObject && hasTitleField(item)) {
                        sink.add(item)
                    } else {
                        collectCandidateJsonObjects(item, parentKey, targetKeys, excludedKeys, sink)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun hasTitleField(obj: JsonObject): Boolean =
        firstString(obj, TITLE_KEYS)?.isNotBlank() == true

    private fun buildDraftFromJsonObject(
        obj: JsonObject,
        baseUrl: String,
        platform: PromoPlatform,
        sourceId: Long?,
        isExplicitAlert: Boolean,
        fallbackUrl: String = "",
    ): PromoDealDraft? {
        val rawTitle = firstString(obj, TITLE_KEYS) ?: return null
        val title = cleanRichText(rawTitle).takeIf { it.length >= 4 } ?: return null
        val summary = firstString(obj, SUMMARY_KEYS)?.let { cleanRichText(it) }.orEmpty()
        val rawUrl = firstUrlString(obj)?.trim().orEmpty().ifBlank { fallbackUrl }
        val resolvedUrl = resolveUrl(baseUrl, rawUrl)
        if (isBlockedSocialOrChromeDraft(title, resolvedUrl)) return null

        val imageUrl = firstImageString(obj)?.let { resolveUrl(baseUrl, it) }?.ifBlank { null }
        val explicitPriceText = firstString(obj, PRICE_KEYS)?.let { cleanRichText(it) }?.ifBlank { null }
        val bookingPeriod = firstString(obj, BOOKING_PERIOD_KEYS)
        val travelWindow = firstString(obj, TRAVEL_PERIOD_KEYS)?.let { cleanRichText(it) }?.ifBlank { null }
        val publishDateRaw = firstString(obj, PUBLISH_DATE_KEYS)

        val combinedText = listOfNotNull(title, summary, explicitPriceText).joinToString(" ")
        val (extractedPriceLabel, extractedPriceHkd) = extractMinPrice(combinedText)
        val finalPriceLabel = extractedPriceLabel ?: explicitPriceText
        val (saleStartMs, saleEndMs) = parseBookingWindow(bookingPeriod)

        return PromoDealDraft(
            platform = platform,
            category = classifyCategory(
                title = title,
                summary = summary,
                url = resolvedUrl,
                isExplicitAlert = isExplicitAlert,
            ),
            title = title,
            summary = summary,
            url = resolvedUrl,
            imageUrl = imageUrl,
            minPriceLabel = finalPriceLabel,
            minPriceHkd = extractedPriceHkd,
            fareTierHint = extractFareTierHint(combinedText),
            promoCode = extractPromoCode(combinedText),
            destinationIatas = extractDestinationIatas(combinedText),
            saleStartEpochMs = saleStartMs,
            saleEndEpochMs = saleEndMs,
            travelWindowText = travelWindow,
            publishedAtEpochMs = parsePublishDateEpochMs(publishDateRaw),
            sourceId = sourceId,
            rawPayload = obj.toString(),
        )
    }

    private fun extractDomOfferCards(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val candidates = doc.select(
            "article, [class*=offer-card], [class*=promo-card], [class*=deal-card], [class*=campaign-card], main section .card",
        )
        val drafts = mutableListOf<PromoDealDraft>()

        for (card in candidates) {
            if (card.hasAttr("role") && card.attr("role").equals("alert", ignoreCase = true)) continue
            if (card.select("article").size > 1 || card.select("h2, h3").size > 1) continue
            val heading = card.selectFirst("h1, h2, h3, h4, [class*=title]")?.text()?.trim()
                ?: continue
            if (heading.length < 4) continue

            val summary = card.select("p, [class*=desc], [class*=summary]")
                .map { it.text().trim() }
                .filter { it.isNotBlank() && it != heading }
                .joinToString(" ")
            val href = card.selectFirst("a[href]")?.attr("href").orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, href)
            val imgSrc = card.selectFirst("img[src]")?.attr("src")
                ?.let { resolveUrl(baseUrl, it) }
                ?.ifBlank { null }

            val combined = "$heading $summary ${card.text()}"
            val (priceLabel, priceHkd) = extractMinPrice(combined)

            drafts.add(
                PromoDealDraft(
                    platform = PromoPlatform.WEBSITE,
                    category = classifyCategory(heading, summary, resolvedUrl),
                    title = heading,
                    summary = summary,
                    url = resolvedUrl,
                    imageUrl = imgSrc,
                    minPriceLabel = priceLabel,
                    minPriceHkd = priceHkd,
                    fareTierHint = extractFareTierHint(combined),
                    promoCode = extractPromoCode(combined),
                    destinationIatas = extractDestinationIatas(combined),
                    sourceId = sourceId,
                ),
            )
        }
        return drafts
    }

    private fun extractDomMediaItems(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val cards = doc.select(
            "article, [class*=press-release-card], [class*=press-card], [class*=news-card], [class*=media-card], main li:has(a)",
        )
        val drafts = mutableListOf<PromoDealDraft>()

        for (card in cards) {
            if (card.select("article").size > 1 || card.select("h2, h3").size > 1) continue
            val titleLink = card.selectFirst("h1 a, h2 a, h3 a, h4 a, [class*=title] a")
            val title = titleLink?.text()?.trim()
                ?: card.selectFirst("h1, h2, h3, h4, [class*=title]")?.text()?.trim()
                ?: continue
            if (title.length < 4) continue

            val href = titleLink?.attr("href")
                ?: card.selectFirst("a[href]")?.attr("href")
                .orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, href)

            val summary = card.select("p, [class*=summary], [class*=excerpt], [class*=desc]")
                .map { it.text().trim() }
                .filter { it.isNotBlank() && it != title }
                .joinToString(" ")

            val dateNode = card.selectFirst("time, [class*=date]")
            val rawDate = dateNode?.attr("datetime")?.ifBlank { dateNode.text() }
                ?: dateNode?.text()
                ?: card.text()
            val publishedAt = parsePublishDateEpochMs(rawDate)

            val combined = "$title $summary"
            val (priceLabel, priceHkd) = extractMinPrice(combined)

            drafts.add(
                PromoDealDraft(
                    platform = PromoPlatform.MEDIA_CENTRE,
                    category = classifyCategory(title, summary, resolvedUrl),
                    title = title,
                    summary = summary,
                    url = resolvedUrl,
                    minPriceLabel = priceLabel,
                    minPriceHkd = priceHkd,
                    fareTierHint = extractFareTierHint(combined),
                    promoCode = extractPromoCode(combined),
                    destinationIatas = extractDestinationIatas(combined),
                    publishedAtEpochMs = publishedAt,
                    sourceId = sourceId,
                ),
            )
        }
        return drafts
    }

    private fun extractDomAlerts(
        doc: Document,
        baseUrl: String,
        sourceId: Long?,
    ): List<PromoDealDraft> {
        val alertNodes = doc.select(
            "[role=alert], [class*=travel-alert], [class*=important-alert], [data-testid*=alert], [class*=notice-banner]",
        )
        val drafts = mutableListOf<PromoDealDraft>()
        for (node in alertNodes) {
            val fullText = cleanAlertText(node)
            if (fullText.length < 8) continue
            val href = node.selectFirst("a[href]")?.attr("href").orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, href)

            val heading = node.selectFirst("h1, h2, h3, h4, strong")?.text()?.trim()
                ?.trimEnd(':', '：')
                ?.takeIf { it.length >= 4 }
            val title = if (heading != null && heading.length >= 12) {
                heading
            } else {
                fullText.take(60)
            }
            val summary = if (fullText.startsWith(title)) {
                fullText.removePrefix(title).trimStart(':', '：', ' ')
            } else {
                fullText
            }

            drafts.add(
                PromoDealDraft(
                    platform = PromoPlatform.WEBSITE,
                    category = PromoCategory.TRAVEL_ALERT,
                    title = title,
                    summary = summary.ifBlank { fullText },
                    url = resolvedUrl,
                    destinationIatas = extractDestinationIatas(fullText),
                    sourceId = sourceId,
                ),
            )
        }
        return drafts
    }

    private fun cleanAlertText(node: Element): String {
        val clone = node.clone()
        clone.select("a").forEach { link ->
            val t = link.text().trim()
            if (t in setOf("查看詳情", "查看详情", "了解更多", "Learn more", "Read more")) {
                link.remove()
            }
        }
        return clone.text().replace(Regex("""\s+"""), " ").trim()
    }

    private fun deduplicateDrafts(drafts: List<PromoDealDraft>): List<PromoDealDraft> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<PromoDealDraft>()
        for (draft in drafts) {
            if (isBlockedSocialOrChromeDraft(draft.title, draft.url)) continue
            val normUrl = draft.url.trim().lowercase(Locale.US).trimEnd('/')
            val normTitle = draft.title.trim().lowercase(Locale.ROOT)
            val key = if (normUrl.isBlank() || isListingPageUrl(normUrl)) {
                "$normUrl|$normTitle"
            } else {
                normUrl
            }
            if (seen.add(key)) {
                result.add(draft)
            }
        }
        return result
    }

    private fun isListingPageUrl(normalizedUrl: String): Boolean {
        val path = runCatching { URI(normalizedUrl).rawPath }.getOrNull()
            ?.trimEnd('/')
            ?.lowercase(Locale.US)
            ?: return false
        return path.endsWith("/offers") ||
            path.endsWith("/travel-alerts") ||
            path.endsWith("/media-centre") ||
            path == "/zh-hk" ||
            path == "/zh-cn" ||
            path == "/en-hk"
    }

    private fun cleanRichText(raw: String): String {
        return Jsoup.parseBodyFragment(raw)
            .text()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun firstString(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val elem = obj[key]
            if (elem is JsonPrimitive && elem.isString) {
                val value = elem.contentOrNull
                if (!value.isNullOrBlank()) return value
            }
        }
        val fields = obj["fields"] as? JsonObject ?: return null
        for (key in keys) {
            val fieldElem = fields[key] ?: continue
            if (fieldElem is JsonPrimitive && fieldElem.isString) {
                val value = fieldElem.contentOrNull
                if (!value.isNullOrBlank()) return value
            } else if (fieldElem is JsonObject) {
                val valueElem = fieldElem["value"]
                if (valueElem is JsonPrimitive && valueElem.isString) {
                    val value = valueElem.contentOrNull
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
        return null
    }

    private fun firstUrlString(obj: JsonObject): String? {
        val fields = obj["fields"] as? JsonObject
        val ctaHref = fields?.get("cta")
            ?.let { it as? JsonObject }
            ?.get("value")
            ?.let { it as? JsonObject }
            ?.get("href")
            ?.let { it as? JsonPrimitive }
            ?.contentOrNull
        if (!ctaHref.isNullOrBlank()) return ctaHref
        return firstString(obj, URL_KEYS)
    }

    private fun firstImageString(obj: JsonObject): String? {
        val fields = obj["fields"] as? JsonObject
        if (fields != null) {
            for (imgKey in SITECORE_IMAGE_KEYS) {
                val imgObj = fields[imgKey] as? JsonObject ?: continue
                val src = (imgObj["value"] as? JsonObject)?.get("src")
                    ?.let { it as? JsonPrimitive }?.contentOrNull
                    ?: (imgObj["src"] as? JsonPrimitive)?.contentOrNull
                if (!src.isNullOrBlank()) return src
            }
        }
        return firstString(obj, IMAGE_KEYS)
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        return runCatching { URI(baseUrl).resolve(trimmed).toString() }
            .getOrDefault(trimmed)
    }

    private fun parseEnglishMonth(raw: String): Int? = when (raw.lowercase(Locale.US).take(3)) {
        "jan" -> 1
        "feb" -> 2
        "mar" -> 3
        "apr" -> 4
        "may" -> 5
        "jun" -> 6
        "jul" -> 7
        "aug" -> 8
        "sep" -> 9
        "oct" -> 10
        "nov" -> 11
        "dec" -> 12
        else -> null
    }

    companion object {
        const val OFFICIAL_BASE_URL = "https://www.hkexpress.com"
        const val OFFICIAL_OFFERS_HK_URL = "https://www.hkexpress.com/zh-hk/offers"
        const val OFFICIAL_OFFERS_CN_URL = "https://www.hkexpress.com/zh-cn/offers"
        const val OFFICIAL_HOME_CN_URL = "https://www.hkexpress.com/zh-cn"
        const val OFFICIAL_MEDIA_HK_URL = "https://www.hkexpress.com/zh-hk/about-us/media-centre"
        const val OFFICIAL_ALERTS_HK_URL = "https://www.hkexpress.com/zh-hk/plan-your-trip/travel-alerts"
        const val OFFICIAL_ALERTS_CN_URL = "https://www.hkexpress.com/zh-cn/plan-your-trip/travel-alerts"

        private val HK_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")

        private val OFFER_COLLECTION_KEYS = setOf("offer", "promo", "campaign", "deal", "fare")
        private val ALERT_COLLECTION_KEYS = setOf("alert", "notice", "advisory", "travelalert")
        private val MEDIA_COLLECTION_KEYS = setOf("press", "news", "media", "article", "release")
        private val NOISE_KEY_FRAGMENTS = setOf("social", "footer", "header", "nav", "menu", "breadcrumb")

        private val TITLE_KEYS = listOf("title", "headline", "heading", "name")
        private val SUMMARY_KEYS = listOf("summary", "description", "subtitle", "excerpt", "body", "content")
        private val URL_KEYS = listOf("ctaUrl", "url", "link", "href", "slug", "path")
        private val IMAGE_KEYS = listOf("imageUrl", "image", "thumbnail", "bannerImage", "heroImage")
        private val SITECORE_IMAGE_KEYS = listOf("mobileImage", "desktopImage", "image", "thumbnail", "bannerImage", "heroImage")
        private val PRICE_KEYS = listOf("priceText", "priceLabel", "minPrice", "price", "fareText")
        private val BOOKING_PERIOD_KEYS = listOf("bookingPeriod", "salePeriod", "bookingWindow", "validPeriod")
        private val TRAVEL_PERIOD_KEYS = listOf("travelPeriod", "travelWindow", "flightPeriod")
        private val PUBLISH_DATE_KEYS = listOf("publishDate", "publishedAt", "datetime", "date", "createdAt")

        private val BLOCKED_SOCIAL_TOKENS = listOf(
            "linkedin", "youtube", "youtu.be", "weibo", "xiaohongshu", "xhslink",
            "wechat", "weixin", "facebook", "instagram", "tiktok", "twitter",
        )
        private val BLOCKED_X_DOMAIN_REGEX = Regex("""(?:^|[^a-z0-9])x\.com(?:[^a-z0-9]|$)""", RegexOption.IGNORE_CASE)

        fun isBlockedSocialOrChromeDraft(title: String, url: String): Boolean {
            val combined = "$title $url".lowercase(Locale.ROOT)
            if (BLOCKED_SOCIAL_TOKENS.any { combined.contains(it) }) return true
            return BLOCKED_X_DOMAIN_REGEX.containsMatchIn(combined)
        }

        private val HKD_PRICE_REGEX = Regex(
            """(?:HK\$|HKD|港幣|港币)\s*([0-9][0-9,]*)(?:\s*(?:起|\+|up))?""",
            RegexOption.IGNORE_CASE,
        )
        private val CNY_PRICE_REGEX = Regex(
            """(?:CNY|RMB|¥|￥)\s*([0-9][0-9,]*)(?:\s*(?:起|\+|up))?""",
            RegexOption.IGNORE_CASE,
        )
        private val PROMO_CODE_REGEX = Regex(
            """(?:(?:優惠碼|优惠码|折扣碼|折扣码|Promo\s*Code|Coupon\s*Code)[\s:：#\-]*([A-Z0-9]{4,20})\b|\bCode[\s:：#\-]+([A-Z0-9]{4,20})\b)""",
            RegexOption.IGNORE_CASE,
        )
        private val PROMO_CODE_STOPWORDS = setOf(
            "CODE", "ONLY", "FROM", "WITH", "HERE", "FREE", "MORE",
        )
        private val IATA_TOKEN_REGEX = Regex("""\b([A-Z]{3})\b""")
        private val DATE_TIME_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})[T\s]+(\d{1,2}):(\d{2})""")
        private val ISO_DATE_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
        private val ZH_DATE_REGEX = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
        private val EN_DATE_REGEX = Regex(
            """(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{4})""",
            RegexOption.IGNORE_CASE,
        )

        private val TRAVEL_ALERT_KEYWORDS = listOf(
            "重要旅遊提示", "重要旅游提示", "重要出行", "出行通知", "旅遊提示", "旅游提示",
            "二號客運大樓", "二号客运大楼", "terminal 2", "t2 u", "t2 · u",
            "外置充電器", "行動電源", "充电宝", "尿袋", "powerbank", "power bank",
            "颱風", "台风", "typhoon", "travel alert", "travel-alert", "important-travel",
            "航班變動", "航班变动", "值機安排", "值机安排", "行李規定", "行李规定",
        )

        private val PARTNER_KEYWORDS = listOf(
            "klook", "kkday", "agoda", "booking.com", "expedia", "trip.com",
            "chubb", "安達保險", "安达保险", "旅遊保險", "旅游保险", "travel insurance", "insurance",
            "axa", "安盛", "food-and-drinks", "winter-menu", "merchandise", "限定商品",
            "昂坪", "ngong-ping", "baggage-worries", "行李无忧", "行李無憂",
            "hsbc", "滙豐", "汇丰", "信用卡", "credit card", "獎賞錢", "奖赏钱",
            "租車", "租车", "rental car", "car rental",
            "機場快線", "机场快线", "跨境巴士", "接駁巴士", "airport express",
            "景點門票", "景点门票", "合作酒店", "esim", "sim card", "wifi蛋",
        )

        private val AIRFARE_STRONG_KEYWORDS = listOf(
            "快閃機票", "快闪机票", "單程", "单程", "閃促", "闪促", "機票優惠", "机票优惠",
            "flash sale", "one-way", "ultra lite", "輕便飛", "轻便飞",
        )

        private val NEW_ROUTE_KEYWORDS = listOf(
            "新航線", "新航线", "全新直飛", "全新直飞", "全新航線", "全新航线",
            "開通", "开通", "開航", "开航", "首航", "new route", "new destination", "inaugural",
        )

        private val CITY_TO_IATA_HINTS = listOf(
            "東京" to "NRT", "东京" to "NRT", "羽田" to "HND", "大阪" to "KIX",
            "福岡" to "FUK", "福冈" to "FUK", "名古屋" to "NGO", "沖繩" to "OKA", "冲绳" to "OKA",
            "高松" to "TAK", "廣島" to "HIJ", "广岛" to "HIJ", "仙台" to "SDJ",
            "靜岡" to "FSZ", "静冈" to "FSZ", "小松" to "KMQ", "石垣" to "ISG",
            "首爾" to "ICN", "首尔" to "ICN", "釜山" to "PUS", "濟州" to "CJU", "济州" to "CJU",
            "大邱" to "TAE", "台北" to "TPE", "台中" to "RMQ", "高雄" to "KHH", "花蓮" to "HUN", "花莲" to "HUN",
            "曼谷" to "BKK", "清邁" to "CNX", "清迈" to "CNX", "布吉" to "HKT", "普吉" to "HKT",
            "峴港" to "DAD", "岘港" to "DAD", "河內" to "HAN", "河内" to "HAN", "富國島" to "PQC", "富国岛" to "PQC",
            "馬尼拉" to "MNL", "马尼拉" to "MNL", "克拉克" to "CRK",
            "吉隆坡" to "KUL", "檳城" to "PEN", "槟城" to "PEN", "亞庇" to "BKI", "亚庇" to "BKI",
            "北京" to "PKX", "寧波" to "NGB", "宁波" to "NGB", "三亞" to "SYX", "三亚" to "SYX",
            "常州" to "CZX", "無錫" to "WUX", "无锡" to "WUX", "義烏" to "YIW", "义乌" to "YIW",
        )
    }
}
