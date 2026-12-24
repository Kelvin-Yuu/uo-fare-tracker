package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * HK Express 4-tier fare structure with exact cabin bag, checked baggage, and seat allowances.
 *
 * Important HK Express rule:
 * - [ULTRA_LITE] and [ESSENTIAL] include ONLY 1 small personal item (40×25×20 cm, 7 kg, under seat)
 *   and do NOT include an overhead cabin bag.
 * - [LITE] and [MAX] include 1 small personal item + 1 cabin bag (56×36×23 cm), combined 7 kg.
 * - Oversize or extra baggage at the boarding gate incurs a HK$800/piece penalty.
 */
@Serializable
enum class UoFareTier(
    val displayNameZh: String,
    val displayNameZhHant: String,
    val displayNameEn: String,
    val includesCabinBag: Boolean,
    val checkedBagKg: Int,
    val includesStandardSeat: Boolean,
    val cabinSizeLimitCm: String,
    val gateOversizeFeeHkd: Int = 800,
    val baggageWarningZh: String,
) {
    ULTRA_LITE(
        displayNameZh = "轻便飞",
        displayNameZhHant = "輕便飛",
        displayNameEn = "Ultra Lite",
        includesCabinBag = false,
        checkedBagKg = 0,
        includesStandardSeat = false,
        cabinSizeLimitCm = "40×25×20 cm",
        gateOversizeFeeHkd = 800,
        baggageWarningZh = "仅含1件随身物品（40×25×20 cm，限重7kg，须放前座下）；不含登机箱！登机口超规补费高达 HK\$800/件。",
    ),
    LITE(
        displayNameZh = "经济飞",
        displayNameZhHant = "經濟飛",
        displayNameEn = "Lite",
        includesCabinBag = true,
        checkedBagKg = 0,
        includesStandardSeat = false,
        cabinSizeLimitCm = "56×36×23 cm",
        gateOversizeFeeHkd = 800,
        baggageWarningZh = "含1件登机行李（56×36×23 cm）+ 1件随身物品，合计限重7kg；不含托运行李。登机口超规/超重补费高达 HK\$800/件。",
    ),
    ESSENTIAL(
        displayNameZh = "随心飞",
        displayNameZhHant = "隨心飛",
        displayNameEn = "Essential",
        includesCabinBag = false,
        checkedBagKg = 20,
        includesStandardSeat = false,
        cabinSizeLimitCm = "40×25×20 cm",
        gateOversizeFeeHkd = 800,
        baggageWarningZh = "注意：含20kg托运行李及1件随身物品（40×25×20 cm，7kg），但不含登机箱！带登机箱到登机口补费高达 HK\$800/件。",
    ),
    MAX(
        displayNameZh = "无忧飞",
        displayNameZhHant = "無憂飛",
        displayNameEn = "Max",
        includesCabinBag = true,
        checkedBagKg = 32,
        includesStandardSeat = true,
        cabinSizeLimitCm = "56×36×23 cm",
        gateOversizeFeeHkd = 800,
        baggageWarningZh = "含1件登机行李（56×36×23 cm）+ 1件随身物品（合计7kg）、32kg托运行李及免费标准选座。超规行李登机口补费 HK\$800/件。",
    );

    companion object {
        fun fromRaw(raw: String?): UoFareTier? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("ultra") || normalized.contains("轻便") || normalized.contains("輕便") -> ULTRA_LITE
                normalized.contains("essential") || normalized.contains("随心") || normalized.contains("隨心") -> ESSENTIAL
                normalized.contains("max") || normalized.contains("无忧") || normalized.contains("無憂") -> MAX
                normalized.contains("lite") || normalized.contains("经济") || normalized.contains("經濟") -> LITE
                else -> entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            }
        }

        fun fromNameOrDefault(name: String?, default: UoFareTier = ULTRA_LITE): UoFareTier {
            return fromRaw(name) ?: default
        }
    }
}
