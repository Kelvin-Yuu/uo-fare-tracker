package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedSegmentDraft(
    val flightNumber: String,
    val originIata: String,
    val destinationIata: String,
    val departureDateTimeIso: String?,
    val arrivalDateTimeIso: String?,
    val departureEpochMillis: Long?,
    val arrivalEpochMillis: Long?,
)

data class ParsedPassengerDraft(
    val name: String,
    val fareTier: UoFareTier?,
    val checkedBagKg: Int?,
)

data class ParsedBookingDraft(
    val pnr: String?,
    val segments: List<ParsedSegmentDraft>,
    val passengers: List<ParsedPassengerDraft>,
    val detectedFareTier: UoFareTier?,
    val checkedBagKg: Int?,
    val totalPaidAmount: Double?,
    val currency: CurrencyCode?,
    val rawText: String,
)

/**
 * Offline regex/heuristic parser for pasted HK Express booking confirmation emails,
 * SMS alerts, or WeChat booking messages.
 */
@Singleton
class BookingConfirmationTextParser @Inject constructor() {

    fun parse(rawText: String, defaultZoneId: ZoneId = ZoneId.of("Asia/Hong_Kong")): ParsedBookingDraft {
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')

        val pnr = extractPnr(normalized)
        val segments = extractSegments(normalized, defaultZoneId)
        val globalTier = detectFareTier(normalized)
        val globalBagKg = extractBaggageKg(normalized)
        val passengers = extractPassengers(normalized, globalTier, globalBagKg)
        val (amount, currency) = extractPaidAmount(normalized)

        return ParsedBookingDraft(
            pnr = pnr,
            segments = segments,
            passengers = passengers,
            detectedFareTier = globalTier ?: passengers.firstNotNullOfOrNull { it.fareTier },
            checkedBagKg = globalBagKg ?: passengers.firstNotNullOfOrNull { it.checkedBagKg },
            totalPaidAmount = amount,
            currency = currency,
            rawText = rawText,
        )
    }

    internal fun extractPnr(text: String): String? {
        // 1. Prefer explicitly labeled PNR / Booking Reference
        val labeledMatch = LABELED_PNR_REGEX.find(text)
        if (labeledMatch != null) {
            val candidate = labeledMatch.groupValues[1].uppercase(Locale.US)
            if (isValidPnrCandidate(candidate)) return candidate
        }

        // 2. Fallback: standalone 6-char uppercase alphanumeric token containing at least 1 letter & 1 digit
        val standaloneCandidates = STANDALONE_PNR_REGEX.findAll(text)
            .map { it.groupValues[1].uppercase(Locale.US) }
            .filter { isValidPnrCandidate(it) }
            .toList()

        // Prefer tokens with both digits and letters (typical Amadeus/Navitaire PNR)
        return standaloneCandidates.firstOrNull { token ->
            token.any { it.isDigit() } && token.any { it.isLetter() }
        } ?: standaloneCandidates.firstOrNull()
    }

    private fun isValidPnrCandidate(token: String): Boolean {
        if (token.length != 6) return false
        if (!token.all { it in 'A'..'Z' || it in '0'..'9' }) return false
        if (token in PNR_BLACKLIST) return false
        if (token.all { it.isDigit() }) return false
        if (token.startsWith("UO") && token.drop(2).all { it.isDigit() }) return false
        return true
    }

    internal fun extractSegments(text: String, defaultZoneId: ZoneId): List<ParsedSegmentDraft> {
        val lines = text.lines()
        val segments = mutableListOf<ParsedSegmentDraft>()

        // Pass 1: line-by-line rich segment extraction when flight number appears on a line
        for (index in lines.indices) {
            val line = lines[index]
            val flightMatches = FLIGHT_NUMBER_REGEX.findAll(line).toList()
            if (flightMatches.isEmpty()) continue

            // Combine current line + following lines up to the next flight number (handles WebView innerText)
            val contextWindow = buildString {
                append(line)
                var lookahead = index + 1
                var appended = 0
                while (lookahead < lines.size && appended < MAX_SEGMENT_LOOKAHEAD_LINES) {
                    val nextLine = lines[lookahead]
                    if (FLIGHT_NUMBER_REGEX.containsMatchIn(nextLine)) break
                    if (nextLine.isNotBlank()) {
                        append(' ').append(nextLine.trim())
                        appended++
                    }
                    lookahead++
                }
            }

            for (flightMatch in flightMatches) {
                val flightNumber = "UO" + flightMatch.groupValues[1]
                val routePair = extractAirportPair(contextWindow)
                val dateTimes = extractDateTimes(contextWindow)
                val depDt = dateTimes.getOrNull(0)
                val arrDt = dateTimes.getOrNull(1)
                if (routePair != null) {
                    segments.add(
                        ParsedSegmentDraft(
                            flightNumber = flightNumber,
                            originIata = routePair.first,
                            destinationIata = routePair.second,
                            departureDateTimeIso = depDt?.format(ISO_LOCAL_DT),
                            arrivalDateTimeIso = arrDt?.format(ISO_LOCAL_DT),
                            departureEpochMillis = depDt?.atZone(defaultZoneId)?.toInstant()?.toEpochMilli(),
                            arrivalEpochMillis = arrDt?.atZone(defaultZoneId)?.toInstant()?.toEpochMilli(),
                        ),
                    )
                }
            }
        }

        if (segments.isNotEmpty()) {
            return segments.distinctBy {
                Triple(it.flightNumber, it.originIata, it.destinationIata) to it.departureDateTimeIso
            }
        }

        // Pass 2: global pairing of flight numbers with airport pairs and datetimes
        val flights = FLIGHT_NUMBER_REGEX.findAll(text).map { "UO" + it.groupValues[1] }.distinct().toList()
        val pairs = extractAllAirportPairs(text)
        val allDateTimes = extractDateTimes(text)

        val count = maxOf(flights.size, pairs.size)
        for (i in 0 until count) {
            val flight = flights.getOrNull(i) ?: "UO"
            val pair = pairs.getOrNull(i) ?: continue
            val depDt = allDateTimes.getOrNull(i * 2) ?: allDateTimes.getOrNull(i)
            val arrDt = allDateTimes.getOrNull(i * 2 + 1)
            segments.add(
                ParsedSegmentDraft(
                    flightNumber = flight,
                    originIata = pair.first,
                    destinationIata = pair.second,
                    departureDateTimeIso = depDt?.format(ISO_LOCAL_DT),
                    arrivalDateTimeIso = arrDt?.format(ISO_LOCAL_DT),
                    departureEpochMillis = depDt?.atZone(defaultZoneId)?.toInstant()?.toEpochMilli(),
                    arrivalEpochMillis = arrDt?.atZone(defaultZoneId)?.toInstant()?.toEpochMilli(),
                ),
            )
        }
        return segments
    }

    internal fun extractAirportPair(text: String): Pair<String, String>? {
        val directMatch = AIRPORT_PAIR_REGEX.find(text)
        if (directMatch != null) {
            val origin = directMatch.groupValues[1].uppercase(Locale.US)
            val dest = directMatch.groupValues[2].uppercase(Locale.US)
            if (isLikelyIata(origin) && isLikelyIata(dest) && origin != dest) {
                return origin to dest
            }
        }

        // Handle formats like "2026-07-15 09:20 HKG (香港) -> 2026-07-15 14:15 KIX (大阪)"
        val iatasInOrder = KNOWN_IATA_TOKEN_REGEX.findAll(text)
            .map { it.value.uppercase(Locale.US) }
            .filter { it in KNOWN_UO_IATAS }
            .toList()
        if (iatasInOrder.size >= 2) {
            val first = iatasInOrder[0]
            val second = iatasInOrder.firstOrNull { it != first }
            if (second != null) return first to second
        }
        return null
    }

    private fun extractAllAirportPairs(text: String): List<Pair<String, String>> {
        val pairs = mutableListOf<Pair<String, String>>()
        for (match in AIRPORT_PAIR_REGEX.findAll(text)) {
            val origin = match.groupValues[1].uppercase(Locale.US)
            val dest = match.groupValues[2].uppercase(Locale.US)
            if (isLikelyIata(origin) && isLikelyIata(dest) && origin != dest) {
                pairs.add(origin to dest)
            }
        }
        if (pairs.isNotEmpty()) return pairs

        val knownTokens = KNOWN_IATA_TOKEN_REGEX.findAll(text)
            .map { it.value.uppercase(Locale.US) }
            .filter { it in KNOWN_UO_IATAS }
            .toList()
        var idx = 0
        while (idx + 1 < knownTokens.size) {
            val a = knownTokens[idx]
            val b = knownTokens[idx + 1]
            if (a != b) {
                pairs.add(a to b)
                idx += 2
            } else {
                idx += 1
            }
        }
        return pairs
    }

    private fun isLikelyIata(code: String): Boolean {
        if (code.length != 3 || !code.all { it in 'A'..'Z' }) return false
        return code !in NON_IATA_3_LETTER_WORDS
    }

    internal fun extractDateTimes(text: String): List<LocalDateTime> {
        val results = mutableListOf<LocalDateTime>()

        // Full date + time e.g. 2026-07-15 09:20 or 2026/07/15 09:20 or 15 Jul 2026 09:20
        for (match in ISO_DATE_TIME_REGEX.findAll(text)) {
            val year = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull() ?: continue
            val day = match.groupValues[3].toIntOrNull() ?: continue
            val hour = match.groupValues[4].toIntOrNull() ?: continue
            val minute = match.groupValues[5].toIntOrNull() ?: continue
            runCatching { LocalDateTime.of(year, month, day, hour, minute) }
                .getOrNull()
                ?.let { results.add(it) }
        }
        if (results.isNotEmpty()) return expandSingleDateWithExtraTimes(results, text)

        // Chinese date + time e.g. 2026年7月15日 09:20
        for (match in ZH_DATE_TIME_REGEX.findAll(text)) {
            val year = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull() ?: continue
            val day = match.groupValues[3].toIntOrNull() ?: continue
            val hour = match.groupValues[4].toIntOrNull() ?: continue
            val minute = match.groupValues[5].toIntOrNull() ?: continue
            runCatching { LocalDateTime.of(year, month, day, hour, minute) }
                .getOrNull()
                ?.let { results.add(it) }
        }
        if (results.isNotEmpty()) return expandSingleDateWithExtraTimes(results, text)

        // English dd MMM yyyy HH:mm e.g. 15 Jul 2026 09:20
        for (match in EN_DATE_TIME_REGEX.findAll(text)) {
            val day = match.groupValues[1].toIntOrNull() ?: continue
            val month = parseEnglishMonth(match.groupValues[2]) ?: continue
            val year = match.groupValues[3].toIntOrNull() ?: continue
            val hour = match.groupValues[4].toIntOrNull() ?: continue
            val minute = match.groupValues[5].toIntOrNull() ?: continue
            runCatching { LocalDateTime.of(year, month, day, hour, minute) }
                .getOrNull()
                ?.let { results.add(it) }
        }
        if (results.isNotEmpty()) return expandSingleDateWithExtraTimes(results, text)

        // Fallback: separate date(s) + HH:mm times across lines (common in WebView innerText)
        val dates = extractDatesOnly(text)
        if (dates.isNotEmpty()) {
            val times = TIME_ONLY_REGEX.findAll(text).mapNotNull { m ->
                runCatching {
                    LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
                }.getOrNull()
            }.toList()
            if (times.isNotEmpty()) {
                return times.mapIndexed { idx, time ->
                    val date = dates.getOrElse(idx) { dates.last() }
                    LocalDateTime.of(date, time)
                }
            }
            return dates.map { LocalDateTime.of(it, LocalTime.of(0, 0)) }
        }
        return emptyList()
    }

    private fun extractDatesOnly(text: String): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        for (match in ISO_DATE_ONLY_REGEX.findAll(text)) {
            runCatching {
                LocalDate.of(
                    match.groupValues[1].toInt(),
                    match.groupValues[2].toInt(),
                    match.groupValues[3].toInt(),
                )
            }.getOrNull()?.let { dates.add(it) }
        }
        if (dates.isNotEmpty()) return dates

        for (match in ZH_DATE_ONLY_REGEX.findAll(text)) {
            runCatching {
                LocalDate.of(
                    match.groupValues[1].toInt(),
                    match.groupValues[2].toInt(),
                    match.groupValues[3].toInt(),
                )
            }.getOrNull()?.let { dates.add(it) }
        }
        if (dates.isNotEmpty()) return dates

        for (match in EN_DATE_ONLY_REGEX.findAll(text)) {
            val day = match.groupValues[1].toIntOrNull() ?: continue
            val month = parseEnglishMonth(match.groupValues[2]) ?: continue
            val year = match.groupValues[3].toIntOrNull() ?: continue
            runCatching { LocalDate.of(year, month, day) }
                .getOrNull()?.let { dates.add(it) }
        }
        return dates
    }

    private fun expandSingleDateWithExtraTimes(
        results: List<LocalDateTime>,
        text: String,
    ): List<LocalDateTime> {
        if (results.size != 1) return results
        val baseDate = results[0].toLocalDate()
        val allTimes = TIME_ONLY_REGEX.findAll(text).mapNotNull { m ->
            runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull()
        }.toList()
        return if (allTimes.size >= 2) {
            allTimes.map { LocalDateTime.of(baseDate, it) }
        } else {
            results
        }
    }

    internal fun detectFareTier(text: String): UoFareTier? {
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

    internal fun extractBaggageKg(text: String): Int? {
        val match = BAGGAGE_KG_REGEX.find(text) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    internal fun extractPaidAmount(text: String): Pair<Double?, CurrencyCode?> {
        // Prefer explicitly labeled total paid lines first
        val labeledMatch = LABELED_AMOUNT_REGEX.find(text)
        if (labeledMatch != null) {
            val parsed = parseCurrencyAndAmount(labeledMatch.groupValues[1], labeledMatch.groupValues[2])
            if (parsed.first != null) return parsed
        }
        val anyMatch = GENERIC_AMOUNT_REGEX.find(text)
        if (anyMatch != null) {
            return parseCurrencyAndAmount(anyMatch.groupValues[1], anyMatch.groupValues[2])
        }
        return null to null
    }

    private fun parseCurrencyAndAmount(rawCurrency: String, rawNumber: String): Pair<Double?, CurrencyCode?> {
        val amount = rawNumber.replace(",", "").toDoubleOrNull() ?: return null to null
        val upper = rawCurrency.uppercase(Locale.ROOT).trim()
        val currency = when {
            upper.contains("HK") || upper.contains("港") -> CurrencyCode.HKD
            upper.contains("MOP") || upper.contains("澳") -> CurrencyCode.MOP
            upper.contains("CNY") || upper.contains("RMB") || upper.contains("¥") || upper.contains("￥") || upper.contains("人民币") ->
                CurrencyCode.CNY
            else -> CurrencyCode.HKD
        }
        return amount to currency
    }

    internal fun extractPassengers(
        text: String,
        fallbackTier: UoFareTier?,
        fallbackBagKg: Int?,
    ): List<ParsedPassengerDraft> {
        val passengers = mutableListOf<ParsedPassengerDraft>()
        val lines = text.lines()
        var inPassengerSection = false

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isBlank()) {
                if (inPassengerSection && passengers.isNotEmpty()) {
                    inPassengerSection = false
                }
                continue
            }

            if (PASSENGER_SECTION_HEADER_REGEX.containsMatchIn(line)) {
                inPassengerSection = true
                // Check inline passenger name on same line e.g. "乘机人: CHAN TAI MAN" or "乘机人：张三"
                val colonIndex = line.indexOfAny(charArrayOf(':', '：'))
                val inlineValue = if (colonIndex >= 0) line.substring(colonIndex + 1).trim() else ""
                if (inlineValue.isNotBlank() && !PASSENGER_SECTION_HEADER_REGEX.containsMatchIn(inlineValue)) {
                    parsePassengerLine(inlineValue, fallbackTier, fallbackBagKg)?.let { passengers.add(it) }
                }
                continue
            }

            if (inPassengerSection) {
                if (STOP_SECTION_REGEX.containsMatchIn(line)) {
                    inPassengerSection = false
                    continue
                }
                parsePassengerLine(line, fallbackTier, fallbackBagKg)?.let { passengers.add(it) }
            }
        }

        return passengers.distinctBy { it.name.uppercase(Locale.US) }
    }

    private fun parsePassengerLine(
        line: String,
        fallbackTier: UoFareTier?,
        fallbackBagKg: Int?,
    ): ParsedPassengerDraft? {
        val cleaned = line.replace(Regex("""^\d+[.)、\s]+"""), "").trim()
        if (cleaned.isBlank()) return null

        val nameMatch = PASSENGER_NAME_REGEX.find(cleaned) ?: return null
        val name = nameMatch.groupValues[1].trim()
            .replace(Regex("""\s+"""), " ")
        if (name.length < 2 || name.uppercase(Locale.US) in PASSENGER_NOISE_WORDS) return null

        val lineTier = detectFareTier(cleaned) ?: fallbackTier
        val lineBag = extractBaggageKg(cleaned) ?: when (lineTier) {
            UoFareTier.ESSENTIAL -> 20
            UoFareTier.MAX -> 32
            UoFareTier.ULTRA_LITE, UoFareTier.LITE -> 0
            null -> fallbackBagKg
        }

        return ParsedPassengerDraft(
            name = name,
            fareTier = lineTier,
            checkedBagKg = lineBag,
        )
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
        private const val MAX_SEGMENT_LOOKAHEAD_LINES = 8
        private val ISO_LOCAL_DT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME

        private val LABELED_PNR_REGEX = Regex(
            """(?:PNR|Booking\s*Ref(?:erence)?|Confirmation\s*(?:Code|No\.?)|预订参考号|預訂參考號|参考号|參考號|订单号|確認碼|预订编号)[\s:：#\-/]*([A-Z0-9]{6})\b""",
            RegexOption.IGNORE_CASE,
        )
        private val STANDALONE_PNR_REGEX = Regex("""\b([A-Z0-9]{6})\b""")
        private val FLIGHT_NUMBER_REGEX = Regex("""\bUO\s*(\d{2,4})\b""", RegexOption.IGNORE_CASE)
        private val AIRPORT_PAIR_REGEX = Regex("""\b([A-Z]{3})\s*(?:->|→|–|—|-|至|到|to)\s*([A-Z]{3})\b""")
        private val KNOWN_IATA_TOKEN_REGEX = Regex("""\b([A-Z]{3})\b""")

        private val ISO_DATE_TIME_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})[T\s]+(\d{1,2}):(\d{2})""")
        private val ZH_DATE_TIME_REGEX = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日?\s+(\d{1,2}):(\d{2})""")
        private val EN_DATE_TIME_REGEX = Regex(
            """(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{4})[\s,]+(\d{1,2}):(\d{2})""",
            RegexOption.IGNORE_CASE,
        )
        private val ISO_DATE_ONLY_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
        private val ZH_DATE_ONLY_REGEX = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日?""")
        private val EN_DATE_ONLY_REGEX = Regex(
            """(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{4})""",
            RegexOption.IGNORE_CASE,
        )
        private val TIME_ONLY_REGEX = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")

        private val BAGGAGE_KG_REGEX = Regex("""(\d{1,2})\s*(?:kg|KG|公斤|千克)""", RegexOption.IGNORE_CASE)
        private val LABELED_AMOUNT_REGEX = Regex(
            """(?:Total\s*Paid|Total\s*Amount|Total|实付总金额|實付總金額|总金额|總金額|合计|合計|实付)[^0-9A-Z¥￥]*(HK\$|HKD|MOP\$|MOP|CNY|RMB|¥|￥)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE,
        )
        private val GENERIC_AMOUNT_REGEX = Regex(
            """(HK\$|HKD|MOP\$|MOP|CNY|RMB|¥|￥)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE,
        )

        private val PASSENGER_SECTION_HEADER_REGEX = Regex(
            """(?:乘机人(?:资料|信息)?|乘機人(?:資料|資訊)?|旅客(?:资料|信息|資料|資訊)?|乘客(?:姓名)?|Passengers?(?:\s*Details)?|Travellers?)""",
            RegexOption.IGNORE_CASE,
        )
        private val STOP_SECTION_REGEX = Regex(
            """^(?:去程|回程|Outbound|Return|Inbound|航班|Flight|实付|Total|温馨提示)""",
            RegexOption.IGNORE_CASE,
        )
        private val PASSENGER_NAME_REGEX = Regex(
            """^([A-Z][A-Z/\s]{2,40}|[\u4e00-\u9fa5]{2,8})(?:\s*[\(（\-|]|$)""",
        )

        private val PNR_BLACKLIST = setOf(
            "HKEXPR", "FLIGHT", "RETURN", "BOOKED", "TRAVEL", "TICKET", "STATUS",
            "BAGGAG", "CHECKI", "DEPART", "ARRIVE", "ONLINE", "MANAGE", "ADULTS",
            "INFANT", "AMOUNT", "NUMBER", "DETAIL", "NOTICE", "URGENT", "CANCEL",
            "CHANGE", "EXPRESS", "HONGKO", "AIRPOR", "TERMIN", "DIRECT",
        )

        private val NON_IATA_3_LETTER_WORDS = setOf(
            "PNR", "HKD", "CNY", "MOP", "RMB", "USD", "JPY", "KRW", "TWD", "THB",
            "THE", "AND", "FOR", "YOU", "AIR", "NEW", "MAX", "VIA", "ALL", "OFF",
            "TAX", "FEE", "BAG", "SMS", "APP", "URL", "REF", "OUT", "RET", "DAY",
        )

        internal val KNOWN_UO_IATAS = setOf(
            "HKG",
            "NRT", "HND", "KIX", "FUK", "NGO", "OKA", "TAK", "HIJ", "SDJ", "FSZ", "KMQ", "ISG",
            "ICN", "PUS", "CJU", "TAE",
            "TPE", "RMQ", "KHH", "HUN",
            "BKK", "DMK", "CNX", "HKT",
            "DAD", "HAN", "PQC",
            "MNL", "CRK",
            "KUL", "PEN", "BKI",
            "PKX", "NGB", "SYX", "CZX", "WUX", "YIW", "HFE", "NTG",
        )

        private val PASSENGER_NOISE_WORDS = setOf(
            "ADULT", "CHILD", "INFANT", "PASSENGER", "PASSENGERS", "NONE", "N/A",
        )
    }
}
