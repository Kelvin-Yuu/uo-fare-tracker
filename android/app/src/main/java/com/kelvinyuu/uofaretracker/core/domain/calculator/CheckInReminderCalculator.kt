package com.kelvinyuu.uofaretracker.core.domain.calculator

import java.util.Locale

/**
 * Kind of scheduled check-in notification prior to flight departure.
 */
enum class CheckInReminderKind {
    ONLINE_CHECK_IN_48H,
    BAGGAGE_TERMINAL_24H,
}

/**
 * Concrete reminder schedule point derived from a [CheckInTimeline].
 */
data class CheckInReminderTrigger(
    val kind: CheckInReminderKind,
    val triggerAtEpochMs: Long,
    val titleZh: String,
    val messageZh: String,
)

/**
 * Computed HK Express check-in and boarding milestones for a flight segment.
 */
data class CheckInTimeline(
    val originIata: String,
    val departureEpochMs: Long,
    val supportsOnlineCheckIn: Boolean,
    val onlineCheckInOpenEpochMs: Long?,
    val t48hEpochMs: Long,
    val baggageAndTerminalCheckEpochMs: Long,
    val selfBagDropCloseEpochMs: Long,
    val counterCloseEpochMs: Long,
    val gateCloseEpochMs: Long,
    val isHkgDeparture: Boolean,
    val terminalGuidanceZh: String?,
    val checkInGuidanceZh: String,
)

/**
 * Pure Kotlin check-in and airport deadline calculator for HK Express flights.
 *
 * Milestones relative to scheduled departure:
 * - T-48h: Online check-in opens (unless origin does not support online check-in)
 * - T-24h: Baggage allowance & terminal (HKG T2) confirmation reminder
 * - T-75m: Self bag drop closes
 * - T-60m: Airport check-in counter closes
 * - T-30m: Boarding gate closes
 */
object CheckInReminderCalculator {

    const val MILLIS_PER_MINUTE: Long = 60_000L
    const val MILLIS_PER_HOUR: Long = 60L * MILLIS_PER_MINUTE

    const val ONLINE_CHECK_IN_LEAD_MS: Long = 48L * MILLIS_PER_HOUR
    const val BAGGAGE_CHECK_LEAD_MS: Long = 24L * MILLIS_PER_HOUR
    const val SELF_BAG_DROP_CLOSE_LEAD_MS: Long = 75L * MILLIS_PER_MINUTE
    const val COUNTER_CLOSE_LEAD_MS: Long = 60L * MILLIS_PER_MINUTE
    const val GATE_CLOSE_LEAD_MS: Long = 30L * MILLIS_PER_MINUTE

    const val HKG_TERMINAL_GUIDANCE_ZH: String = "香港国际机场二号客运大楼 T2 · U 区值机"

    /**
     * HK Express departure airports where online check-in is NOT supported and passengers
     * must check in at the airport counter.
     */
    val ONLINE_CHECK_IN_UNSUPPORTED_ORIGINS: Set<String> = setOf(
        "PQC", // Phu Quoc
        "NGB", // Ningbo
        "SYX", // Sanya
        "CZX", // Changzhou
        "WUX", // Wuxi
        "YIW", // Yiwu
    )

    fun isOnlineCheckInSupported(originIata: String): Boolean {
        return originIata.trim().uppercase(Locale.US) !in ONLINE_CHECK_IN_UNSUPPORTED_ORIGINS
    }

    fun calculate(
        originIata: String,
        departureEpochMs: Long,
        supportsOnlineCheckInOverride: Boolean? = null,
    ): CheckInTimeline {
        val normalizedOrigin = originIata.trim().uppercase(Locale.US)
        val supportsOnline = supportsOnlineCheckInOverride ?: isOnlineCheckInSupported(normalizedOrigin)
        val isHkg = normalizedOrigin == "HKG"

        val t48h = departureEpochMs - ONLINE_CHECK_IN_LEAD_MS
        val t24h = departureEpochMs - BAGGAGE_CHECK_LEAD_MS
        val selfBagDropClose = departureEpochMs - SELF_BAG_DROP_CLOSE_LEAD_MS
        val counterClose = departureEpochMs - COUNTER_CLOSE_LEAD_MS
        val gateClose = departureEpochMs - GATE_CLOSE_LEAD_MS

        val terminalGuidance = if (isHkg) HKG_TERMINAL_GUIDANCE_ZH else null
        val checkInGuidance = if (supportsOnline) {
            if (isHkg) {
                "支持起飞前 48 小时网上值机。香港出发请前往 $HKG_TERMINAL_GUIDANCE_ZH；自助行李托运于起飞前 75 分钟截止，柜台于起飞前 60 分钟关闭，登机口于起飞前 30 分钟关闭。"
            } else {
                "支持起飞前 48 小时网上值机。自助托运于起飞前 75 分钟截止，人工柜台于起飞前 60 分钟关闭，登机口于起飞前 30 分钟关闭。"
            }
        } else {
            "$normalizedOrigin 航点暂不支持网上值机，请务必预留充足时间提前 2–3 小时前往机场人工柜台办理值机与托运（柜台于起飞前 60 分钟关闭，登机口于起飞前 30 分钟关闭）。"
        }

        return CheckInTimeline(
            originIata = normalizedOrigin,
            departureEpochMs = departureEpochMs,
            supportsOnlineCheckIn = supportsOnline,
            onlineCheckInOpenEpochMs = if (supportsOnline) t48h else null,
            t48hEpochMs = t48h,
            baggageAndTerminalCheckEpochMs = t24h,
            selfBagDropCloseEpochMs = selfBagDropClose,
            counterCloseEpochMs = counterClose,
            gateCloseEpochMs = gateClose,
            isHkgDeparture = isHkg,
            terminalGuidanceZh = terminalGuidance,
            checkInGuidanceZh = checkInGuidance,
        )
    }

    /**
     * Returns future notification triggers (T-48h online check-in if supported, plus T-24h baggage/terminal check).
     */
    fun upcomingReminders(
        timeline: CheckInTimeline,
        flightNumber: String,
        destinationIata: String,
        nowEpochMs: Long,
    ): List<CheckInReminderTrigger> = buildList {
        val routeLabel = "${timeline.originIata} → ${destinationIata.trim().uppercase(Locale.US)}"
        val t48h = timeline.onlineCheckInOpenEpochMs
        if (timeline.supportsOnlineCheckIn && t48h != null && t48h > nowEpochMs) {
            add(
                CheckInReminderTrigger(
                    kind = CheckInReminderKind.ONLINE_CHECK_IN_48H,
                    triggerAtEpochMs = t48h,
                    titleZh = "$flightNumber 网上值机已开放 (T-48h)",
                    messageZh = "$routeLabel 现可办理网上值机。${timeline.terminalGuidanceZh?.let { "出发提示：$it。" } ?: ""}",
                )
            )
        }
        if (timeline.baggageAndTerminalCheckEpochMs > nowEpochMs) {
            val terminalNote = timeline.terminalGuidanceZh?.let { "请前往 $it。" }
                ?: if (!timeline.supportsOnlineCheckIn) {
                    "${timeline.originIata} 暂不支持网上值机，请提前前往机场柜台办理。"
                } else {
                    "请核对行李尺寸/限重，避免登机口 HK\$800 超规补费。"
                }
            add(
                CheckInReminderTrigger(
                    kind = CheckInReminderKind.BAGGAGE_TERMINAL_24H,
                    triggerAtEpochMs = timeline.baggageAndTerminalCheckEpochMs,
                    titleZh = "$flightNumber 行李与出发前核对 (T-24h)",
                    messageZh = "$routeLabel 将于 24 小时后起飞。$terminalNote",
                )
            )
        }
    }
}
