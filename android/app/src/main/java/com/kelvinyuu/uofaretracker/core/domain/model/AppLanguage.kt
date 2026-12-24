package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Supported UI localization modes. Simplified Chinese ([ZH_HANS]) is the default.
 */
@Serializable
enum class AppLanguage(
    val languageTag: String,
    val displayName: String,
) {
    ZH_HANS(languageTag = "zh-Hans", displayName = "简体中文"),
    ZH_HANT(languageTag = "zh-Hant-HK", displayName = "繁體中文"),
    EN(languageTag = "en", displayName = "English"),
    SYSTEM(languageTag = "", displayName = "跟随系统");

    companion object {
        fun fromNameOrDefault(name: String?, default: AppLanguage = ZH_HANS): AppLanguage {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
