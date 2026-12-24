package com.kelvinyuu.uofaretracker.core.domain.calculator

import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import java.net.URI
import java.security.MessageDigest
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Deterministic SHA-256 deduplicator for promotions and announcements.
 *
 * Normalizes URLs (stripping tracking query params, fragments, and trailing slashes),
 * normalizes titles (Unicode NFKC, case-folding, punctuation/whitespace collapsing),
 * and combines with the HKT booking/publish day to prevent duplicate feed items.
 */
object PromoDeduplicator {

    private val HKT_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
    private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val TRACKING_PARAM_PREFIXES = listOf("utm_", "xhs_", "mc_")
    private val TRACKING_PARAM_EXACT = setOf(
        "fbclid",
        "gclid",
        "msclkid",
        "spm",
        "from",
        "ref",
        "referrer",
        "share_token",
        "igshid",
        "source",
        "channel",
    )

    private val PUNCTUATION_REGEX = Regex("[\\p{P}\\p{S}]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Computes a 64-character lowercase hexadecimal SHA-256 content hash for a [PromoDealDraft].
     */
    fun computeContentHash(draft: PromoDealDraft): String {
        return computeContentHash(
            url = draft.url,
            title = draft.title,
            saleStartEpochMs = draft.saleStartEpochMs,
            publishedAtEpochMs = draft.publishedAtEpochMs,
        )
    }

    /**
     * Computes a 64-character lowercase hexadecimal SHA-256 content hash from normalized URL,
     * normalized title, and HKT booking/publish date.
     */
    fun computeContentHash(
        url: String?,
        title: String,
        saleStartEpochMs: Long? = null,
        publishedAtEpochMs: Long? = null,
    ): String {
        val normUrl = normalizeUrl(url)
        val normTitle = normalizeTitle(title)
        val dayKey = formatBookingDay(saleStartEpochMs ?: publishedAtEpochMs)
        val canonical = "$normUrl|$normTitle|$dayKey"
        return sha256Hex(canonical)
    }

    /**
     * Normalizes a URL by lowercasing scheme & host, upgrading http -> https, removing tracking
     * query parameters, sorting remaining query parameters, removing fragments, and stripping
     * trailing slashes.
     */
    fun normalizeUrl(url: String?): String {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""

        return try {
            val uri = URI(trimmed)
            val rawScheme = uri.scheme?.lowercase(Locale.US)
            val scheme = when (rawScheme) {
                null, "http", "https" -> "https"
                else -> rawScheme
            }
            val host = uri.host?.lowercase(Locale.US) ?: return trimmed.lowercase(Locale.US).trimEnd('/')
            val port = if (uri.port == -1 || uri.port == 80 || uri.port == 443) "" else ":${uri.port}"
            val cleanPath = (uri.rawPath ?: "")
                .replace(Regex("/+"), "/")
                .trimEnd('/')
                .lowercase(Locale.US)

            val filteredQuery = uri.rawQuery
                ?.split('&')
                ?.asSequence()
                ?.filter { it.isNotBlank() }
                ?.filterNot { param ->
                    val key = param.substringBefore('=').lowercase(Locale.US)
                    key in TRACKING_PARAM_EXACT || TRACKING_PARAM_PREFIXES.any { key.startsWith(it) }
                }
                ?.sorted()
                ?.joinToString("&")
                .orEmpty()

            buildString {
                append(scheme)
                append("://")
                append(host)
                append(port)
                append(cleanPath)
                if (filteredQuery.isNotEmpty()) {
                    append('?')
                    append(filteredQuery)
                }
            }
        } catch (_: Exception) {
            trimmed.lowercase(Locale.US)
                .substringBefore('#')
                .trimEnd('/')
        }
    }

    /**
     * Normalizes a promo title via Unicode NFKC, lowercasing, stripping punctuation/symbol noise,
     * and collapsing whitespace.
     */
    fun normalizeTitle(title: String): String {
        if (title.isBlank()) return ""
        val nfkc = Normalizer.normalize(title, Normalizer.Form.NFKC)
        return nfkc
            .lowercase(Locale.ROOT)
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    /**
     * Formats an epoch timestamp into an HKT (`Asia/Hong_Kong`) `YYYY-MM-DD` key, or `"undated"`
     * when null.
     */
    fun formatBookingDay(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "undated"
        return Instant.ofEpochMilli(epochMs)
            .atZone(HKT_ZONE)
            .toLocalDate()
            .format(DAY_FORMATTER)
    }

    /**
     * Deduplicates a list of [PromoDealDraft] preserving first-seen order by [computeContentHash].
     */
    fun deduplicateDrafts(drafts: List<PromoDealDraft>): List<PromoDealDraft> {
        val seen = HashSet<String>(drafts.size)
        return drafts.filter { draft -> seen.add(computeContentHash(draft)) }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(Character.forDigit((b.toInt() ushr 4) and 0xF, 16))
            sb.append(Character.forDigit(b.toInt() and 0xF, 16))
        }
        return sb.toString()
    }
}
