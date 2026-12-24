package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Sales channel where a booked HK Express order was purchased.
 */
@Serializable
enum class BookingChannel(
    val displayNameZhHans: String,
    val displayNameZhHant: String,
    val displayNameEn: String,
) {
    OFFICIAL_WEB(
        displayNameZhHans = "官网",
        displayNameZhHant = "官網",
        displayNameEn = "Official Website",
    ),
    WECHAT_MINI(
        displayNameZhHans = "微信小程序",
        displayNameZhHant = "微信小程式",
        displayNameEn = "WeChat Mini Program",
    ),
    OFFICIAL_APP(
        displayNameZhHans = "HK Express App",
        displayNameZhHant = "HK Express App",
        displayNameEn = "HK Express App",
    ),
    OTA(
        displayNameZhHans = "第三方平台 (OTA)",
        displayNameZhHant = "第三方平台 (OTA)",
        displayNameEn = "OTA / Travel Agency",
    );

    companion object {
        fun fromNameOrDefault(name: String?, default: BookingChannel = OFFICIAL_WEB): BookingChannel {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
