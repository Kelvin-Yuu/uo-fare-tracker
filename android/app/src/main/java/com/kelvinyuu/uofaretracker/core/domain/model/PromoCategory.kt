package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Promotion & announcement category.
 *
 * By default the feed focuses on [FLASH_SALE], [NEW_ROUTE], and [TRAVEL_ALERT].
 * Non-flight partner deals ([PARTNER_OTHER], e.g. Klook, hotels, credit cards, insurance)
 * are hidden unless explicitly opted in by the user.
 */
@Serializable
enum class PromoCategory(
    val displayNameZhHans: String,
    val displayNameZhHant: String,
    val displayNameEn: String,
    val isDefaultIncluded: Boolean,
) {
    FLASH_SALE(
        displayNameZhHans = "机票闪促",
        displayNameZhHant = "機票閃促",
        displayNameEn = "Flash Sale",
        isDefaultIncluded = true,
    ),
    NEW_ROUTE(
        displayNameZhHans = "新航线",
        displayNameZhHant = "新航線",
        displayNameEn = "New Route",
        isDefaultIncluded = true,
    ),
    TRAVEL_ALERT(
        displayNameZhHans = "出行通告",
        displayNameZhHant = "出行通告",
        displayNameEn = "Travel Alert",
        isDefaultIncluded = true,
    ),
    PARTNER_OTHER(
        displayNameZhHans = "合作/其他",
        displayNameZhHant = "合作/其他",
        displayNameEn = "Partner / Other",
        isDefaultIncluded = false,
    );

    companion object {
        fun fromNameOrDefault(name: String?, default: PromoCategory = FLASH_SALE): PromoCategory {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
