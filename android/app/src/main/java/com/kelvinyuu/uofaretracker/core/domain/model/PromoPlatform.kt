package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Origin platform where an HK Express promotion, press release, or travel alert was sourced.
 */
@Serializable
enum class PromoPlatform(
    val displayNameZhHans: String,
    val displayNameZhHant: String,
    val displayNameEn: String,
) {
    WEBSITE(
        displayNameZhHans = "官网",
        displayNameZhHant = "官網",
        displayNameEn = "Website",
    ),
    MEDIA_CENTRE(
        displayNameZhHans = "官方新闻稿",
        displayNameZhHant = "官方新聞稿",
        displayNameEn = "Media Centre",
    ),
    WECHAT_SERVICE(
        displayNameZhHans = "微信公众号",
        displayNameZhHant = "微信公眾號",
        displayNameEn = "WeChat Official Account",
    ),
    WECHAT_MINI(
        displayNameZhHans = "微信小程序",
        displayNameZhHant = "微信小程式",
        displayNameEn = "WeChat Mini Program",
    ),
    XIAOHONGSHU(
        displayNameZhHans = "小红书",
        displayNameZhHant = "小紅書",
        displayNameEn = "Xiaohongshu",
    ),
    EMAIL_NEWSLETTER(
        displayNameZhHans = "邮件订阅",
        displayNameZhHant = "電郵通訊",
        displayNameEn = "Email Newsletter",
    ),
    COMMUNITY_RSS(
        displayNameZhHans = "社区 RSS / 订阅",
        displayNameZhHant = "社群 RSS / 訂閱",
        displayNameEn = "Community RSS",
    );

    companion object {
        fun fromNameOrDefault(name: String?, default: PromoPlatform = WEBSITE): PromoPlatform {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
