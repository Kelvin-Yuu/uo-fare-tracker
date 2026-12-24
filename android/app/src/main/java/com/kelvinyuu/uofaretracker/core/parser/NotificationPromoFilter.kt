package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import java.util.Locale

/**
 * Filters system notifications from monitored apps (HK Express, WeChat, Xiaohongshu),
 * builds [PromoDealDraft] items when relevant, and evaluates secondary alert rules.
 */
object NotificationPromoFilter {

    private const val PKG_WECHAT = "com.tencent.mm"
    private const val PKG_XHS = "com.xingin.xhs"

    private val HK_EXPRESS_BRAND_KEYWORDS = listOf(
        "hk express", "hkexpress", "香港快运", "香港快運", "快运航空", "快運航空",
    )

    private val UO_FLIGHT_CODE_REGEX = Regex("""\bUO\s*\d{2,4}\b|\bUO\b""", RegexOption.IGNORE_CASE)

    private val PROMO_OR_ALERT_SIGNAL_KEYWORDS = listOf(
        "机票", "機票", "闪促", "閃促", "快闪", "快閃", "特价", "特價", "优惠", "優惠",
        "单程", "單程", "往返", "来回", "來回", "直飞", "直飛", "新航线", "新航線",
        "开通", "開通", "开航", "開航", "优惠码", "優惠碼", "折扣码", "折扣碼",
        "轻便飞", "輕便飛", "经济飞", "經濟飛", "随心飞", "隨心飛", "无忧飞", "無憂飛",
        "出行提示", "旅游提示", "旅遊提示", "航班", "延误", "延誤", "取消", "台风", "颱風",
        "行李", "值机", "值機", "flash sale", "promo", "fare", "one-way", "travel alert",
        "hk$", "hkd", "cny", "rmb", "¥", "￥",
    )

    private val SYSTEM_NOISE_PATTERNS = listOf(
        "正在运行", "正在後台運行", "条新消息", "條新消息", "new message", "messages from",
    )

    fun isMonitoredPackage(packageName: String): Boolean {
        val norm = packageName.trim().lowercase(Locale.US)
        if (norm.isEmpty()) return false
        return norm.contains("hkexpress") || norm == PKG_WECHAT || norm == PKG_XHS
    }

    fun detectPlatform(packageName: String): PromoPlatform {
        val norm = packageName.trim().lowercase(Locale.US)
        return when {
            norm == PKG_WECHAT -> PromoPlatform.WECHAT_SERVICE
            norm == PKG_XHS -> PromoPlatform.XIAOHONGSHU
            else -> PromoPlatform.WEBSITE
        }
    }

    fun filterAndBuildDraft(
        packageName: String,
        title: String?,
        text: String?,
        bigText: String?,
        includePartnerOffers: Boolean,
        postedAtEpochMs: Long,
        parser: HkExpressWebParser,
    ): PromoDealDraft? {
        if (!isMonitoredPackage(packageName)) return null

        val cleanTitle = title?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
        val cleanBig = bigText?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
        val cleanText = text?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
        val summary = cleanBig.ifBlank { cleanText }

        val combined = listOf(cleanTitle, summary).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (combined.length < 6) return null

        val combinedLower = combined.lowercase(Locale.ROOT)
        if (SYSTEM_NOISE_PATTERNS.any { combinedLower.contains(it) }) return null

        val isOfficialApp = packageName.trim().lowercase(Locale.US).contains("hkexpress")
        if (!isOfficialApp) {
            val hasBrand = HK_EXPRESS_BRAND_KEYWORDS.any { combinedLower.contains(it) } ||
                UO_FLIGHT_CODE_REGEX.containsMatchIn(combined)
            if (!hasBrand) return null

            val hasSignal = PROMO_OR_ALERT_SIGNAL_KEYWORDS.any { combinedLower.contains(it) } ||
                parser.extractDestinationIatas(combined).isNotEmpty() ||
                parser.extractPromoCode(combined) != null
            if (!hasSignal) return null
        }

        val category = parser.classifyCategory(
            title = cleanTitle.ifBlank { summary.take(60) },
            summary = summary,
        )
        if (category == PromoCategory.PARTNER_OTHER && !includePartnerOffers) {
            return null
        }

        val finalTitle = cleanTitle.ifBlank { summary.take(60) }
        val (priceLabel, priceHkd) = parser.extractMinPrice(combined)

        return PromoDealDraft(
            platform = detectPlatform(packageName),
            category = category,
            title = finalTitle,
            summary = summary,
            url = "",
            minPriceLabel = priceLabel,
            minPriceHkd = priceHkd,
            fareTierHint = parser.extractFareTierHint(combined),
            promoCode = parser.extractPromoCode(combined),
            destinationIatas = parser.extractDestinationIatas(combined),
            publishedAtEpochMs = postedAtEpochMs,
            rawPayload = combined,
        )
    }

    fun shouldSendSecondaryAlert(
        draft: PromoDealDraft,
        watchedAirports: Set<String>,
        alertEnabled: Boolean,
    ): Boolean {
        if (!alertEnabled) return false
        if (draft.category == PromoCategory.TRAVEL_ALERT || draft.category == PromoCategory.NEW_ROUTE) {
            return true
        }
        if (watchedAirports.isEmpty() || draft.destinationIatas.isEmpty()) {
            return true
        }
        return draft.destinationIatas.any { it in watchedAirports }
    }
}
