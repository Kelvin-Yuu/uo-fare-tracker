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

        // 2. Fallback: standalone 6-char uppercase alphanumeric token containing BOTH letter & digit
        val standaloneCandidates = STANDALONE_PNR_REGEX.findAll(text)
            .map { it.groupValues[1].uppercase(Locale.US) }
            .filter { isValidPnrCandidate(it) && it.any { c -> c.isDigit() } && it.any { c -> c.isLetter() } }
            .toList()

        return standaloneCandidates.firstOrNull()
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

            // Combine backward + current + forward lines around the flight number without crossing another segment
            val backwardLines = mutableListOf<String>()
            var lookback = index - 1
            while (lookback >= 0 && backwardLines.size < MAX_SEGMENT_LOOKBACK_LINES) {
                val prevLine = lines[lookback].trim()
                if (FLIGHT_NUMBER_REGEX.containsMatchIn(prevLine)) break
                if (prevLine.isNotEmpty()) {
                    backwardLines.add(0, prevLine)
                    if (SEGMENT_HEADER_BOUNDARY_REGEX.containsMatchIn(prevLine)) break
                }
                lookback--
            }

            val forwardLines = mutableListOf<String>()
            var lookahead = index + 1
            while (lookahead < lines.size && forwardLines.size < MAX_SEGMENT_LOOKAHEAD_LINES) {
                val nextLine = lines[lookahead].trim()
                if (FLIGHT_NUMBER_REGEX.containsMatchIn(nextLine)) break
                if (nextLine.isNotEmpty()) {
                    if (SEGMENT_HEADER_BOUNDARY_REGEX.containsMatchIn(nextLine)) break
                    forwardLines.add(nextLine)
                }
                lookahead++
            }

            val contextWindow = (backwardLines + line.trim() + forwardLines).joinToString(" ")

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

        // Fallback: match city/airport names in Chinese or English ordered by appearance
        val cityHits = mutableListOf<Pair<Int, String>>()
        for ((keyword, iata) in CITY_NAME_TO_IATA) {
            var searchFrom = 0
            while (searchFrom < text.length) {
                val idx = text.indexOf(keyword, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                cityHits.add(idx to iata)
                searchFrom = idx + keyword.length
            }
        }
        val orderedCityIatas = cityHits.sortedBy { it.first }.map { it.second }
        if (orderedCityIatas.size >= 2) {
            val first = orderedCityIatas[0]
            val second = orderedCityIatas.firstOrNull { it != first }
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
        val dates = extractDatesOnly(text, defaultYear = LocalDate.now(ZoneId.of("Asia/Hong_Kong")).year)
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

    private fun extractDatesOnly(text: String, defaultYear: Int): List<LocalDate> {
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

        for (match in ZH_MONTH_DAY_REGEX.findAll(text)) {
            runCatching {
                LocalDate.of(
                    defaultYear,
                    match.groupValues[1].toInt(),
                    match.groupValues[2].toInt(),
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
        if (dates.isNotEmpty()) return dates

        for (match in EN_MONTH_DAY_YEAR_REGEX.findAll(text)) {
            val month = parseEnglishMonth(match.groupValues[1]) ?: continue
            val day = match.groupValues[2].toIntOrNull() ?: continue
            val year = match.groupValues[3].toIntOrNull() ?: defaultYear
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
        val filteredLines = text.lines()
            .filterNot { line -> BAGGAGE_FEE_DISCLAIMER_REGEX.containsMatchIn(line) }
            .joinToString("\n")
        val anyMatch = GENERIC_AMOUNT_REGEX.find(filteredLines)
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

        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.isBlank()) {
                if (inPassengerSection && passengers.isNotEmpty()) {
                    inPassengerSection = false
                }
                continue
            }

            // HK Express "Your Itinerary" renders standalone passenger accordion headers like "MR CHAN TAI MAN"
            val titledMatch = STANDALONE_TITLED_PASSENGER_REGEX.matchEntire(line)
            if (titledMatch != null) {
                val name = titledMatch.groupValues[1].trim()
                    .replace("/", " ")
                    .replace(Regex("""\s+"""), " ")
                if (name.length >= 2 &&
                    name.uppercase(Locale.US) !in PASSENGER_NOISE_WORDS &&
                    !PASSENGER_NOISE_LINE_REGEX.containsMatchIn(name)
                ) {
                    var blockTier: UoFareTier? = null
                    var blockBagKg: Int? = null
                    var scanned = 0
                    var j = i + 1
                    while (j < lines.size && scanned < MAX_PASSENGER_BLOCK_SCAN_LINES) {
                        val blockLine = lines[j].trim()
                        if (blockLine.isNotEmpty()) {
                            if (STANDALONE_TITLED_PASSENGER_REGEX.matches(blockLine) ||
                                PASSENGER_BLOCK_STOP_REGEX.containsMatchIn(blockLine)
                            ) {
                                break
                            }
                            if (blockTier == null) {
                                blockTier = detectFareTier(blockLine)
                            }
                            val lineBag = extractCheckedBaggageKgFromLine(blockLine)
                            if (lineBag != null) {
                                blockBagKg = maxOf(blockBagKg ?: 0, lineBag)
                            }
                            scanned++
                        }
                        j++
                    }

                    val tier = detectFareTier(line) ?: blockTier ?: fallbackTier
                    val bagKg = extractCheckedBaggageKgFromLine(line) ?: blockBagKg ?: when (tier) {
                        UoFareTier.ESSENTIAL -> 20
                        UoFareTier.MAX -> 32
                        UoFareTier.ULTRA_LITE, UoFareTier.LITE -> 0
                        null -> fallbackBagKg
                    }
                    passengers.add(
                        ParsedPassengerDraft(
                            name = name,
                            fareTier = tier,
                            checkedBagKg = bagKg,
                        ),
                    )
                    continue
                }
            }

            if (!PASSENGER_ACTION_LINE_REGEX.containsMatchIn(line) && PASSENGER_SECTION_HEADER_REGEX.containsMatchIn(line)) {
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

    private fun extractCheckedBaggageKgFromLine(line: String): Int? {
        if (CABIN_BAGGAGE_LINE_REGEX.containsMatchIn(line) && !CHECKED_BAGGAGE_HINT_REGEX.containsMatchIn(line)) {
            return null
        }
        val match = BAGGAGE_KG_REGEX.find(line) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun parsePassengerLine(
        line: String,
        fallbackTier: UoFareTier?,
        fallbackBagKg: Int?,
    ): ParsedPassengerDraft? {
        val cleaned = line
            .replace(Regex("""^\d+[.)、\s]+"""), "")
            .replace(Regex("""^(?:Mr|Ms|Mrs|Miss|Mstr|Dr)\.?\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return null

        val nameMatch = PASSENGER_NAME_REGEX.find(cleaned) ?: return null
        val name = nameMatch.groupValues[1].trim()
            .replace(Regex("""\s+(?:Mr|Ms|Mrs|Miss|Mstr)$""", RegexOption.IGNORE_CASE), "")
            .replace("/", " ")
            .replace(Regex("""\s+"""), " ")
        if (name.length < 2 ||
            name.uppercase(Locale.US) in PASSENGER_NOISE_WORDS ||
            PASSENGER_NOISE_LINE_REGEX.containsMatchIn(name)
        ) return null

        val lineTier = detectFareTier(cleaned) ?: fallbackTier
        val lineBag = extractCheckedBaggageKgFromLine(cleaned) ?: when (lineTier) {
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
        private const val MAX_SEGMENT_LOOKBACK_LINES = 6
        private const val MAX_SEGMENT_LOOKAHEAD_LINES = 8
        private const val MAX_PASSENGER_BLOCK_SCAN_LINES = 40
        private val ISO_LOCAL_DT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME

        private val LABELED_PNR_REGEX = Regex(
            """(?:PNR|Booking\s*(?:Ref(?:erence)?|Number)|Record\s*Locator|Confirmation\s*(?:Code|No\.?)|预订参考编号|預訂參考編號|预订参考号|預訂參考號|订座编号|訂位編號|订位编号|订单编号|訂單編號|预订编号|預訂編號|参考号|參考號|订单号|確認碼)[\s:：#\-/\r\n]*([A-Z0-9]{6})\b""",
            RegexOption.IGNORE_CASE,
        )
        private val STANDALONE_PNR_REGEX = Regex("""\b([A-Z0-9]{6})\b""")
        private val FLIGHT_NUMBER_REGEX = Regex("""\bUO\s*(\d{2,4})\b""", RegexOption.IGNORE_CASE)
        private val SEGMENT_HEADER_BOUNDARY_REGEX = Regex(
            """^(?:去程|出发|出發|回程|第\s*\d+\s*程|Outbound|Return|Inbound|Leg\s*\d+|Flight\s*\d+)""",
            RegexOption.IGNORE_CASE,
        )
        private val AIRPORT_PAIR_REGEX = Regex("""\b([A-Z]{3})\s*(?:->|→|–|—|-|至|到|to)\s*([A-Z]{3})\b""")
        private val KNOWN_IATA_TOKEN_REGEX = Regex("""\b([A-Z]{3})\b""")

        private val ISO_DATE_TIME_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})[T\s]+(\d{1,2}):(\d{2})""")
        private val ZH_DATE_TIME_REGEX = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日?\s+(\d{1,2}):(\d{2})""")
        private val EN_DATE_TIME_REGEX = Regex(
            """(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*,?\s+(\d{4})[\s,]+(\d{1,2}):(\d{2})""",
            RegexOption.IGNORE_CASE,
        )
        private val ISO_DATE_ONLY_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
        private val ZH_DATE_ONLY_REGEX = Regex("""(\d{4})\s*年\s*(\d{1,2})\s*月\s*(\d{1,2})\s*日?""")
        private val ZH_MONTH_DAY_REGEX = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
        private val EN_DATE_ONLY_REGEX = Regex(
            """(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*,?\s+(\d{4})""",
            RegexOption.IGNORE_CASE,
        )
        private val EN_MONTH_DAY_YEAR_REGEX = Regex(
            """(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{1,2})(?:,?\s+(\d{4}))?""",
            RegexOption.IGNORE_CASE,
        )
        private val TIME_ONLY_REGEX = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")

        private val BAGGAGE_KG_REGEX = Regex("""(\d{1,2})\s*(?:kg|KG|公斤|千克)""", RegexOption.IGNORE_CASE)
        private val BAGGAGE_FEE_DISCLAIMER_REGEX = Regex(
            """(?:登机口|登機口|gate|超标|超規|oversized|附加费|附加費)""",
            RegexOption.IGNORE_CASE,
        )
        private val LABELED_AMOUNT_REGEX = Regex(
            """(?:Total\s*Paid|Total\s*Amount|Total|实付总金额|實付總金額|总金额|總金額|合计|合計|实付|總計|总计)[^0-9A-Z¥￥]*(HK\$|HKD|MOP\$|MOP|CNY|RMB|¥|￥)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE,
        )
        private val GENERIC_AMOUNT_REGEX = Regex(
            """(HK\$|HKD|MOP\$|MOP|CNY|RMB|¥|￥)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            RegexOption.IGNORE_CASE,
        )

        private val PASSENGER_ACTION_LINE_REGEX = Regex(
            """^(?:更新|修改|查看|管理)""",
            RegexOption.IGNORE_CASE,
        )
        private val PASSENGER_SECTION_HEADER_REGEX = Regex(
            """^(?:乘机人(?:资料|信息|姓名|列表)?|乘機人(?:資料|資訊|姓名|列表)?|旅客(?:资料|信息|資料|資訊|姓名|列表)?|乘客(?:资料|資料|姓名|列表)?|Passengers?(?:\s*Details|\s*Name|\s*List)?|Travellers?|Guests?)(?:\s*[/／\s]\s*(?:Passengers?(?:\s*Details|\s*Name|\s*List)?|Travellers?|Guests?|乘机人|旅客|乘客))?(?:\s*[:：].*|\s*$)""",
            RegexOption.IGNORE_CASE,
        )
        private val STANDALONE_TITLED_PASSENGER_REGEX = Regex(
            """^(?:MR|MRS|MS|MISS|MSTR|DR|Mr|Mrs|Ms|Miss|Mstr|Dr)\.?\s+([A-Z][A-Za-z'\-/]*(?:\s+[A-Z][A-Za-z'\-/]*){1,5})(?:\s*[\(（][^\)）]*[\)）])?\s*$""",
        )
        private val PASSENGER_BLOCK_STOP_REGEX = Regex(
            """^(?:总计|總計|合计|合計|实付|實付|支付详情|支付詳情|付款方式|付款方法|付款日期|Total\s*Paid|Total\s*Amount|Total\s*[:：]|Payment\s*Details)""",
            RegexOption.IGNORE_CASE,
        )
        private val CABIN_BAGGAGE_LINE_REGEX = Regex(
            """(?:登机行李|登機行李|随身物品|隨身物品|手提行李|cabin\s*bag|carry[\-\s]?on|personal\s*item)""",
            RegexOption.IGNORE_CASE,
        )
        private val CHECKED_BAGGAGE_HINT_REGEX = Regex(
            """(?:托运|託運|寄舱|寄艙|checked)""",
            RegexOption.IGNORE_CASE,
        )
        private val PASSENGER_NOISE_LINE_REGEX = Regex(
            """(?:附加费|附加費|离境税|離境稅|保安费|保安費|建设费|建設費|服务费|服務費|手续费|手續費|税项|稅項|行李|随身物品|隨身物品|票价|票價|总计|總計|支付|付款|币种|幣種|已通过|已通過|客运大楼|客運大樓|航站楼|航站樓|成人|儿童|兒童|婴儿|嬰兒|行程|航班|确认|確認|订单|訂單|Tax|Fee|Charge|Surcharge|Baggage|Cabin|Payment|Total|Confirmed)""",
            RegexOption.IGNORE_CASE,
        )
        private val STOP_SECTION_REGEX = Regex(
            """^(?:去程|出发|出發|回程|Outbound|Return|Inbound|航班|Flight|实付|总计|總計|支付详情|支付詳情|付款|票价|票價|费用|費用|税项|稅項|Payment|Total|温馨提示|溫馨提示)""",
            RegexOption.IGNORE_CASE,
        )
        private val PASSENGER_NAME_REGEX = Regex(
            """^([A-Z][A-Z/\s]{2,40}|[\u4e00-\u9fa5]{2,8})(?:\s*[\(（\-|]|$)""",
        )

        private val CITY_NAME_TO_IATA: List<Pair<String, String>> = listOf(
            "东京成田" to "NRT", "東京成田" to "NRT", "成田" to "NRT", "Narita" to "NRT",
            "东京羽田" to "HND", "東京羽田" to "HND", "羽田" to "HND", "Haneda" to "HND",
            "东京" to "NRT", "東京" to "NRT", "Tokyo" to "NRT",
            "大阪关西" to "KIX", "大阪關西" to "KIX", "关西" to "KIX", "關西" to "KIX", "大阪" to "KIX", "Osaka" to "KIX", "Kansai" to "KIX",
            "香港" to "HKG", "Hong Kong" to "HKG",
            "福冈" to "FUK", "福岡" to "FUK", "Fukuoka" to "FUK",
            "名古屋" to "NGO", "Nagoya" to "NGO",
            "冲绳" to "OKA", "沖繩" to "OKA", "那霸" to "OKA", "Okinawa" to "OKA",
            "高松" to "TAK", "Takamatsu" to "TAK",
            "广岛" to "HIJ", "廣島" to "HIJ", "Hiroshima" to "HIJ",
            "仙台" to "SDJ", "Sendai" to "SDJ",
            "静冈" to "FSZ", "靜岡" to "FSZ", "Shizuoka" to "FSZ",
            "小松" to "KMQ", "Komatsu" to "KMQ",
            "石垣" to "ISG", "Ishigaki" to "ISG",
            "首尔" to "ICN", "首爾" to "ICN", "仁川" to "ICN", "Seoul" to "ICN", "Incheon" to "ICN",
            "釜山" to "PUS", "Busan" to "PUS",
            "济州" to "CJU", "濟州" to "CJU", "Jeju" to "CJU",
            "大邱" to "TAE", "Daegu" to "TAE",
            "台北" to "TPE", "桃园" to "TPE", "桃園" to "TPE", "Taipei" to "TPE",
            "台中" to "RMQ", "Taichung" to "RMQ",
            "高雄" to "KHH", "Kaohsiung" to "KHH",
            "花莲" to "HUN", "花蓮" to "HUN", "Hualien" to "HUN",
            "素万那普" to "BKK", "素萬那普" to "BKK", "Suvarnabhumi" to "BKK",
            "廊曼" to "DMK", "Don Mueang" to "DMK",
            "曼谷" to "BKK", "Bangkok" to "BKK",
            "清迈" to "CNX", "清邁" to "CNX", "Chiang Mai" to "CNX",
            "普吉" to "HKT", "布吉" to "HKT", "Phuket" to "HKT",
            "岘港" to "DAD", "峴港" to "DAD", "Da Nang" to "DAD",
            "河内" to "HAN", "河內" to "HAN", "Hanoi" to "HAN",
            "富国岛" to "PQC", "富國島" to "PQC", "Phu Quoc" to "PQC",
            "马尼拉" to "MNL", "馬尼拉" to "MNL", "Manila" to "MNL",
            "克拉克" to "CRK", "Clark" to "CRK",
            "吉隆坡" to "KUL", "Kuala Lumpur" to "KUL",
            "槟城" to "PEN", "檳城" to "PEN", "Penang" to "PEN",
            "亚庇" to "BKI", "亞庇" to "BKI", "Kota Kinabalu" to "BKI",
            "北京" to "PKX", "大兴" to "PKX", "大興" to "PKX", "Beijing" to "PKX",
            "宁波" to "NGB", "寧波" to "NGB", "Ningbo" to "NGB",
            "三亚" to "SYX", "三亞" to "SYX", "Sanya" to "SYX",
            "常州" to "CZX", "Changzhou" to "CZX",
            "无锡" to "WUX", "無錫" to "WUX", "Wuxi" to "WUX",
            "义乌" to "YIW", "義烏" to "YIW", "Yiwu" to "YIW",
            "合肥" to "HFE", "Hefei" to "HFE",
            "南通" to "NTG", "Nantong" to "NTG",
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
