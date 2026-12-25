package com.kelvinyuu.uofaretracker.ui.trips

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.BookingChannel
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.parser.AiBookingExtractionResult
import com.kelvinyuu.uofaretracker.core.parser.OcrExtractionResult
import com.kelvinyuu.uofaretracker.core.parser.ParsedBookingDraft
import com.kelvinyuu.uofaretracker.ui.common.currentAppLocale
import com.kelvinyuu.uofaretracker.ui.common.localizedBaggageWarning
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import com.kelvinyuu.uofaretracker.ui.theme.UoWarningAmber
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

private val FORM_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val FORM_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private data class SegmentFormItem(
    val localKey: Int,
    val flightNumber: String,
    val originIata: String,
    val destinationIata: String,
    val depDate: LocalDate,
    val depTime: LocalTime,
    val arrDate: LocalDate,
    val arrTime: LocalTime,
    val checkInReminderEnabled: Boolean = true,
)

private data class PassengerFormItem(
    val localKey: Int,
    val name: String,
    val fareTier: UoFareTier,
    val hasCabinBag: Boolean,
    val checkedBagKg: Int,
    val seatNumber: String,
)

private enum class DateTimePickTarget {
    DEP_DATE,
    DEP_TIME,
    ARR_DATE,
    ARR_TIME,
}

private data class ActiveDateTimePicker(
    val segmentIndex: Int,
    val target: DateTimePickTarget,
)

private data class ActiveAirportPicker(
    val segmentIndex: Int,
    val isOrigin: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTripSheet(
    editingTrip: BookingOrderWithDetails?,
    initialImportedText: String? = null,
    autoRunAiOnImport: Boolean = false,
    aiConfigured: Boolean = false,
    airports: List<AirportEntity>,
    airportMap: Map<String, AirportEntity>,
    defaultCurrency: CurrencyCode,
    onParseConfirmationText: (String) -> ParsedBookingDraft,
    onRunOfflineOcr: suspend (Uri) -> Result<OcrExtractionResult>,
    onRunAiBookingExtract: suspend (String, Uri?, Boolean) -> Result<AiBookingExtractionResult>,
    onDismiss: () -> Unit,
    onSaveTrip: (BookingOrderEntity, List<FlightSegmentEntity>, List<PassengerAllowanceEntity>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hktZone = TripsViewModel.HKT_ZONE

    // Default to manual tab when editing an existing trip, smart paste tab when adding new.
    var selectedTabIndex by remember(editingTrip?.order?.id) {
        mutableIntStateOf(if (editingTrip != null) 1 else 0)
    }
    var rawConfirmationText by remember { mutableStateOf(initialImportedText.orEmpty()) }
    var parseBannerText by remember { mutableStateOf<String?>(null) }

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var includeImageMultimodal by remember { mutableStateOf(false) }
    var isOcrRunning by remember { mutableStateOf(false) }
    var isAiRunning by remember { mutableStateOf(false) }
    var aiOrOcrError by remember { mutableStateOf<String?>(null) }

    var nextKeyCounter by remember { mutableIntStateOf(100) }
    fun nextKey(): Int = ++nextKeyCounter

    // Order form fields
    var pnr by remember(editingTrip?.order?.id) {
        mutableStateOf(editingTrip?.order?.pnr.orEmpty())
    }
    var bookingChannel by remember(editingTrip?.order?.id) {
        mutableStateOf(editingTrip?.order?.bookingChannel ?: BookingChannel.OFFICIAL_WEB)
    }
    var totalPaidText by remember(editingTrip?.order?.id) {
        mutableStateOf(
            editingTrip?.order?.totalPaidMinor
                ?.takeIf { it > 0L }
                ?.let { minor ->
                    if (minor % 100L == 0L) (minor / 100L).toString()
                    else String.format(Locale.US, "%.2f", minor / 100.0)
                }.orEmpty(),
        )
    }
    var currencyCode by remember(editingTrip?.order?.id) {
        mutableStateOf(editingTrip?.order?.currencyCode ?: defaultCurrency)
    }
    var notes by remember(editingTrip?.order?.id) {
        mutableStateOf(editingTrip?.order?.notes.orEmpty())
    }

    var segmentForms by remember(editingTrip?.order?.id) {
        val initial = editingTrip?.sortedSegments?.takeIf { it.isNotEmpty() }?.mapIndexed { idx, seg ->
            val depZone = runCatching { ZoneId.of(seg.originTimezone) }.getOrDefault(hktZone)
            val arrZone = runCatching { ZoneId.of(seg.destinationTimezone) }.getOrDefault(hktZone)
            val depDt = Instant.ofEpochMilli(seg.departureEpochMs).atZone(depZone)
            val arrDt = Instant.ofEpochMilli(seg.arrivalEpochMs).atZone(arrZone)
            SegmentFormItem(
                localKey = idx + 1,
                flightNumber = seg.flightNumber,
                originIata = seg.originIata,
                destinationIata = seg.destinationIata,
                depDate = depDt.toLocalDate(),
                depTime = depDt.toLocalTime(),
                arrDate = arrDt.toLocalDate(),
                arrTime = arrDt.toLocalTime(),
                checkInReminderEnabled = seg.checkInReminderEnabled,
            )
        } ?: listOf(
            defaultSegmentForm(localKey = 1),
        )
        mutableStateOf(initial)
    }

    var passengerForms by remember(editingTrip?.order?.id) {
        val initial = editingTrip?.passengers?.takeIf { it.isNotEmpty() }?.mapIndexed { idx, p ->
            PassengerFormItem(
                localKey = idx + 1,
                name = p.passengerName,
                fareTier = p.fareTier,
                hasCabinBag = p.hasCabinBag,
                checkedBagKg = p.checkedBagKg,
                seatNumber = p.seatNumber.orEmpty(),
            )
        } ?: listOf(
            PassengerFormItem(
                localKey = 1,
                name = context.getString(R.string.trips_sheet_pax_default, 1),
                fareTier = UoFareTier.ULTRA_LITE,
                hasCabinBag = UoFareTier.ULTRA_LITE.includesCabinBag,
                checkedBagKg = UoFareTier.ULTRA_LITE.checkedBagKg,
                seatNumber = "",
            ),
        )
        mutableStateOf(initial)
    }

    var validationError by remember { mutableStateOf<String?>(null) }
    var activeAirportPicker by remember { mutableStateOf<ActiveAirportPicker?>(null) }
    var activeDateTimePicker by remember { mutableStateOf<ActiveDateTimePicker?>(null) }

    fun applyParsedBooking(
        draft: ParsedBookingDraft,
        switchToManualIfUseful: Boolean = true,
    ) {
        draft.pnr?.let { pnr = it }
        draft.totalPaidAmount?.let { amt ->
            totalPaidText = if (amt % 1.0 == 0.0) amt.toLong().toString()
            else String.format(Locale.US, "%.2f", amt)
        }
        draft.currency?.let { currencyCode = it }

        if (draft.segments.isNotEmpty()) {
            segmentForms = draft.segments.map { parsedSeg ->
                val depZone = airportMap[parsedSeg.originIata]?.timezone
                    ?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: hktZone
                val arrZone = airportMap[parsedSeg.destinationIata]?.timezone
                    ?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: hktZone

                val depDt = parsedSeg.departureEpochMillis?.let {
                    Instant.ofEpochMilli(it).atZone(hktZone).toLocalDateTime()
                } ?: LocalDateTime.of(LocalDate.now(depZone).plusDays(7), LocalTime.of(9, 0))
                val arrDt = parsedSeg.arrivalEpochMillis?.let {
                    Instant.ofEpochMilli(it).atZone(hktZone).toLocalDateTime()
                } ?: depDt.plusHours(4)

                SegmentFormItem(
                    localKey = nextKey(),
                    flightNumber = parsedSeg.flightNumber.ifBlank { "UO" },
                    originIata = parsedSeg.originIata,
                    destinationIata = parsedSeg.destinationIata,
                    depDate = depDt.toLocalDate(),
                    depTime = depDt.toLocalTime(),
                    arrDate = arrDt.toLocalDate(),
                    arrTime = arrDt.toLocalTime(),
                    checkInReminderEnabled = true,
                )
            }
        }

        if (draft.passengers.isNotEmpty()) {
            passengerForms = draft.passengers.map { parsedP ->
                val tier = parsedP.fareTier ?: draft.detectedFareTier ?: UoFareTier.ULTRA_LITE
                PassengerFormItem(
                    localKey = nextKey(),
                    name = parsedP.name,
                    fareTier = tier,
                    hasCabinBag = tier.includesCabinBag,
                    checkedBagKg = parsedP.checkedBagKg ?: tier.checkedBagKg,
                    seatNumber = "",
                )
            }
        } else if (draft.detectedFareTier != null || draft.checkedBagKg != null) {
            val tier = draft.detectedFareTier ?: UoFareTier.ULTRA_LITE
            passengerForms = listOf(
                PassengerFormItem(
                    localKey = nextKey(),
                    name = passengerForms.firstOrNull()?.name ?: context.getString(R.string.trips_sheet_pax_default, 1),
                    fareTier = tier,
                    hasCabinBag = tier.includesCabinBag,
                    checkedBagKg = draft.checkedBagKg ?: tier.checkedBagKg,
                    seatNumber = "",
                ),
            )
        }

        val summaryParts = buildList {
            draft.pnr?.let { add("PNR $it") }
            if (draft.segments.isNotEmpty()) {
                add(context.getString(R.string.trips_sheet_parse_segments, draft.segments.size))
            }
            if (draft.passengers.isNotEmpty()) {
                add(context.getString(R.string.trips_sheet_parse_passengers, draft.passengers.size))
            }
            draft.detectedFareTier?.let { add(it.localizedName(context)) }
            if (draft.totalPaidAmount != null) {
                val cur = draft.currency ?: currencyCode
                add(cur.format(draft.totalPaidAmount))
            }
        }
        parseBannerText = if (summaryParts.isNotEmpty()) {
            context.getString(R.string.trips_sheet_parse_success, summaryParts.joinToString(" · "))
        } else {
            context.getString(R.string.trips_sheet_parse_failed)
        }
        if (switchToManualIfUseful && (draft.segments.isNotEmpty() || draft.pnr != null)) {
            selectedTabIndex = 1
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null && !isOcrRunning) {
            selectedImageUri = uri
            aiOrOcrError = null
            isOcrRunning = true
            scope.launch {
                onRunOfflineOcr(uri)
                    .onSuccess { ocr ->
                        if (ocr.fullText.isBlank()) {
                            aiOrOcrError = context.getString(R.string.ocr_empty_result)
                        } else {
                            val merged = if (rawConfirmationText.isBlank()) {
                                ocr.fullText
                            } else {
                                "$rawConfirmationText\n${ocr.fullText}"
                            }
                            rawConfirmationText = merged
                            applyParsedBooking(onParseConfirmationText(merged))
                        }
                    }
                    .onFailure { err ->
                        aiOrOcrError = err.localizedMessage ?: context.getString(R.string.ocr_failed_generic)
                    }
                isOcrRunning = false
            }
        }
    }

    LaunchedEffect(initialImportedText, autoRunAiOnImport) {
        if (!initialImportedText.isNullOrBlank()) {
            rawConfirmationText = initialImportedText
            if (autoRunAiOnImport && aiConfigured && !isAiRunning) {
                isAiRunning = true
                aiOrOcrError = null
                onRunAiBookingExtract(initialImportedText, null, false)
                    .onSuccess { res ->
                        applyParsedBooking(res.draft, switchToManualIfUseful = true)
                    }
                    .onFailure { err ->
                        aiOrOcrError = err.localizedMessage ?: context.getString(R.string.ai_extract_failed_generic)
                        applyParsedBooking(
                            onParseConfirmationText(initialImportedText),
                            switchToManualIfUseful = true,
                        )
                    }
                isAiRunning = false
            } else {
                applyParsedBooking(
                    onParseConfirmationText(initialImportedText),
                    switchToManualIfUseful = true,
                )
            }
        }
    }

    fun validateAndSave() {
        val cleanPnr = pnr.trim().uppercase(Locale.US)
        if (cleanPnr.length < 4) {
            validationError = context.getString(R.string.trips_sheet_err_pnr)
            return
        }
        if (segmentForms.isEmpty()) {
            validationError = context.getString(R.string.trips_sheet_err_no_seg)
            return
        }
        for ((idx, seg) in segmentForms.withIndex()) {
            if (seg.flightNumber.trim().length < 3) {
                validationError = context.getString(R.string.trips_sheet_err_flight_no, idx + 1)
                return
            }
            if (seg.originIata == seg.destinationIata) {
                validationError = context.getString(R.string.trips_sheet_err_same_airport, idx + 1)
                return
            }
        }
        if (passengerForms.isEmpty() || passengerForms.all { it.name.isBlank() }) {
            validationError = context.getString(R.string.trips_sheet_err_no_pax)
            return
        }

        val paidMajor = totalPaidText.trim().replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val paidMinor = (paidMajor * 100.0).roundToLong()

        val orderEntity = (editingTrip?.order ?: BookingOrderEntity(pnr = cleanPnr)).copy(
            pnr = cleanPnr,
            bookingChannel = bookingChannel,
            totalPaidMinor = paidMinor,
            currencyCode = currencyCode,
            notes = notes.trim(),
        )

        val segmentEntities = segmentForms.mapIndexed { index, form ->
            val originAirport = airportMap[form.originIata]
            val destAirport = airportMap[form.destinationIata]
            val originZone = originAirport?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: hktZone
            val destZone = destAirport?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: hktZone

            val depEpoch = LocalDateTime.of(form.depDate, form.depTime)
                .atZone(originZone)
                .toInstant()
                .toEpochMilli()
            var arrEpoch = LocalDateTime.of(form.arrDate, form.arrTime)
                .atZone(destZone)
                .toInstant()
                .toEpochMilli()
            if (arrEpoch <= depEpoch) {
                arrEpoch = depEpoch + 3L * 3_600_000L
            }

            FlightSegmentEntity(
                segmentIndex = index,
                flightNumber = form.flightNumber.trim().uppercase(Locale.US),
                originIata = form.originIata.trim().uppercase(Locale.US),
                destinationIata = form.destinationIata.trim().uppercase(Locale.US),
                departureEpochMs = depEpoch,
                arrivalEpochMs = arrEpoch,
                originTimezone = originZone.id,
                destinationTimezone = destZone.id,
                checkInReminderEnabled = form.checkInReminderEnabled,
            )
        }

        val passengerEntities = passengerForms.mapIndexed { index, p ->
            PassengerAllowanceEntity(
                passengerName = p.name.trim().ifBlank { context.getString(R.string.trips_sheet_pax_default, index + 1) },
                fareTier = p.fareTier,
                hasCabinBag = p.hasCabinBag,
                checkedBagKg = p.checkedBagKg.coerceAtLeast(0),
                seatNumber = p.seatNumber.trim().uppercase(Locale.US).ifBlank { null },
            )
        }

        validationError = null
        onSaveTrip(orderEntity, segmentEntities, passengerEntities)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Sheet title bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (editingTrip != null) R.string.trips_sheet_edit_title else R.string.trips_sheet_add_title,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text(stringResource(R.string.trips_sheet_tab_smart_paste)) },
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text(stringResource(R.string.trips_sheet_tab_manual)) },
                )
            }

            if (selectedTabIndex == 0) {
                // Tab 0: Smart Paste Parser
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = UoPurple.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, UoPurple.copy(alpha = 0.25f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.trips_sheet_offline_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = UoPurple,
                            )
                            Text(
                                text = stringResource(R.string.trips_sheet_offline_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = rawConfirmationText,
                        onValueChange = { rawConfirmationText = it },
                        label = { Text(stringResource(R.string.trips_sheet_paste_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.trips_sheet_paste_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        minLines = 7,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                readTripTextFromClipboard(context)?.let { clip ->
                                    rawConfirmationText = clip
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.trips_sheet_paste_clipboard))
                        }

                        Button(
                            onClick = {
                                val parsed = onParseConfirmationText(rawConfirmationText)
                                applyParsedBooking(parsed)
                            },
                            enabled = rawConfirmationText.isNotBlank(),
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.trips_sheet_parse_now))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { galleryPickerLauncher.launch("image/*") },
                            enabled = !isOcrRunning && !isAiRunning,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (isOcrRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isOcrRunning) R.string.ocr_running else R.string.ocr_from_gallery_btn,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                if (isAiRunning) return@FilledTonalButton
                                aiOrOcrError = null
                                isAiRunning = true
                                scope.launch {
                                    onRunAiBookingExtract(
                                        rawConfirmationText,
                                        selectedImageUri,
                                        includeImageMultimodal && selectedImageUri != null,
                                    )
                                        .onSuccess { result ->
                                            applyParsedBooking(result.draft)
                                            parseBannerText = buildString {
                                                append(parseBannerText.orEmpty())
                                                append(" · ")
                                                append(context.getString(R.string.ai_extract_model_tag, result.modelUsed))
                                            }.trim(' ', '·')
                                        }
                                        .onFailure { err ->
                                            aiOrOcrError = err.localizedMessage
                                                ?: context.getString(R.string.ai_extract_failed_generic)
                                        }
                                    isAiRunning = false
                                }
                            },
                            enabled = aiConfigured && !isAiRunning && !isOcrRunning &&
                                (rawConfirmationText.isNotBlank() || (includeImageMultimodal && selectedImageUri != null)),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (isAiRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isAiRunning) R.string.ai_extract_running else R.string.ai_extract_btn,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (selectedImageUri != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { includeImageMultimodal = !includeImageMultimodal },
                        ) {
                            Checkbox(
                                checked = includeImageMultimodal,
                                onCheckedChange = { includeImageMultimodal = it },
                            )
                            Text(
                                text = stringResource(R.string.ai_include_image_multimodal),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (!aiConfigured) {
                        Text(
                            text = stringResource(R.string.ai_not_configured_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!aiOrOcrError.isNullOrBlank()) {
                        Text(
                            text = aiOrOcrError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    TextButton(
                        onClick = { selectedTabIndex = 1 },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(stringResource(R.string.trips_sheet_skip_to_manual))
                    }
                }
            } else {
                // Tab 1: Structured Manual Entry Form
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!parseBannerText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = UoDealTeal.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = parseBannerText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = UoDealTeal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // 1. Order basics
                    Text(
                        text = stringResource(R.string.trips_sheet_sec_order),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = UoPurple,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = pnr,
                            onValueChange = { input ->
                                pnr = input.uppercase(Locale.US)
                                    .filter { it in 'A'..'Z' || it in '0'..'9' }
                                    .take(6)
                            },
                            label = { Text(stringResource(R.string.trips_sheet_pnr_label)) },
                            placeholder = { Text(stringResource(R.string.trips_sheet_pnr_placeholder)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        OutlinedTextField(
                            value = totalPaidText,
                            onValueChange = { input ->
                                totalPaidText = input.filter { it.isDigit() || it == '.' }
                            },
                            label = { Text(stringResource(R.string.trips_sheet_paid_label, currencyCode.symbol)) },
                            placeholder = { Text(stringResource(R.string.trips_sheet_paid_placeholder)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Currency chips
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.trips_sheet_currency_label), style = MaterialTheme.typography.labelMedium)
                        CurrencyCode.entries.forEach { cur ->
                            FilterChip(
                                selected = currencyCode == cur,
                                onClick = { currencyCode = cur },
                                label = { Text("${cur.symbol} ${cur.name}") },
                            )
                        }
                    }

                    // Booking Channel chips
                    Text(stringResource(R.string.trips_sheet_channel_label), style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BookingChannel.entries.forEach { channel ->
                            FilterChip(
                                selected = bookingChannel == channel,
                                onClick = { bookingChannel = channel },
                                label = { Text(channel.localizedName()) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 2. Segments section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.trips_sheet_sec_segments, segmentForms.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = UoPurple,
                        )
                        TextButton(
                            onClick = {
                                val prev = segmentForms.lastOrNull()
                                val nextDepDate = prev?.depDate?.plusDays(3) ?: LocalDate.now(hktZone).plusDays(10)
                                val newSeg = SegmentFormItem(
                                    localKey = nextKey(),
                                    flightNumber = "UO",
                                    originIata = prev?.destinationIata ?: "KIX",
                                    destinationIata = prev?.originIata ?: "HKG",
                                    depDate = nextDepDate,
                                    depTime = LocalTime.of(15, 0),
                                    arrDate = nextDepDate,
                                    arrTime = LocalTime.of(18, 30),
                                    checkInReminderEnabled = true,
                                )
                                segmentForms = segmentForms + newSeg
                            },
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.trips_sheet_add_segment))
                        }
                    }

                    segmentForms.forEachIndexed { index, seg ->
                        SegmentEditorCard(
                            index = index,
                            segment = seg,
                            airportMap = airportMap,
                            canRemove = segmentForms.size > 1,
                            onUpdate = { updated ->
                                segmentForms = segmentForms.toMutableList().apply { this[index] = updated }
                            },
                            onRemove = {
                                segmentForms = segmentForms.toMutableList().apply { removeAt(index) }
                            },
                            onPickOrigin = { activeAirportPicker = ActiveAirportPicker(index, isOrigin = true) },
                            onPickDestination = { activeAirportPicker = ActiveAirportPicker(index, isOrigin = false) },
                            onPickDateTime = { target ->
                                activeDateTimePicker = ActiveDateTimePicker(index, target)
                            },
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 3. Passengers & UO 4-tier baggage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.trips_sheet_sec_passengers, passengerForms.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = UoPurple,
                        )
                        TextButton(
                            onClick = {
                                val lastTier = passengerForms.lastOrNull()?.fareTier ?: UoFareTier.ULTRA_LITE
                                passengerForms = passengerForms + PassengerFormItem(
                                    localKey = nextKey(),
                                    name = context.getString(R.string.trips_sheet_pax_default, passengerForms.size + 1),
                                    fareTier = lastTier,
                                    hasCabinBag = lastTier.includesCabinBag,
                                    checkedBagKg = lastTier.checkedBagKg,
                                    seatNumber = "",
                                )
                            },
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.trips_sheet_add_passenger))
                        }
                    }

                    passengerForms.forEachIndexed { index, passenger ->
                        PassengerEditorCard(
                            index = index,
                            passenger = passenger,
                            canRemove = passengerForms.size > 1,
                            onUpdate = { updated ->
                                passengerForms = passengerForms.toMutableList().apply { this[index] = updated }
                            },
                            onRemove = {
                                passengerForms = passengerForms.toMutableList().apply { removeAt(index) }
                            },
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.trips_sheet_notes_label)) },
                        placeholder = { Text(stringResource(R.string.trips_sheet_notes_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!validationError.isNullOrBlank()) {
                        Text(
                            text = validationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Button(
                        onClick = { validateAndSave() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (editingTrip != null) R.string.trips_sheet_save_edit else R.string.trips_sheet_save_new,
                            ),
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    // Airport picker dialog
    activeAirportPicker?.let { picker ->
        AirportPickerDialog(
            title = stringResource(
                if (picker.isOrigin) R.string.tracker_pick_origin else R.string.tracker_pick_dest,
            ),
            airports = airports,
            onDismiss = { activeAirportPicker = null },
            onSelect = { airport ->
                val idx = picker.segmentIndex
                if (idx in segmentForms.indices) {
                    val current = segmentForms[idx]
                    val updated = if (picker.isOrigin) {
                        current.copy(originIata = airport.iata)
                    } else {
                        current.copy(destinationIata = airport.iata)
                    }
                    segmentForms = segmentForms.toMutableList().apply { this[idx] = updated }
                }
                activeAirportPicker = null
            },
        )
    }

    // Date & Time pickers for segments
    activeDateTimePicker?.let { picker ->
        val seg = segmentForms.getOrNull(picker.segmentIndex)
        if (seg != null) {
            when (picker.target) {
                DateTimePickTarget.DEP_DATE, DateTimePickTarget.ARR_DATE -> {
                    val currentDate = if (picker.target == DateTimePickTarget.DEP_DATE) seg.depDate else seg.arrDate
                    val initialUtc = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
                    DatePickerDialog(
                        onDismissRequest = { activeDateTimePicker = null },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    dateState.selectedDateMillis?.let { millis ->
                                        val pickedDate = Instant.ofEpochMilli(millis)
                                            .atZone(ZoneOffset.UTC)
                                            .toLocalDate()
                                        val updated = if (picker.target == DateTimePickTarget.DEP_DATE) {
                                            val nextArrDate = if (seg.arrDate.isBefore(pickedDate)) pickedDate else seg.arrDate
                                            seg.copy(depDate = pickedDate, arrDate = nextArrDate)
                                        } else {
                                            seg.copy(arrDate = pickedDate)
                                        }
                                        segmentForms = segmentForms.toMutableList().apply {
                                            this[picker.segmentIndex] = updated
                                        }
                                    }
                                    activeDateTimePicker = null
                                },
                            ) { Text(stringResource(R.string.action_confirm)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { activeDateTimePicker = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        },
                    ) {
                        DatePicker(state = dateState)
                    }
                }

                DateTimePickTarget.DEP_TIME, DateTimePickTarget.ARR_TIME -> {
                    val currentTime = if (picker.target == DateTimePickTarget.DEP_TIME) seg.depTime else seg.arrTime
                    val timeState = rememberTimePickerState(
                        initialHour = currentTime.hour,
                        initialMinute = currentTime.minute,
                        is24Hour = true,
                    )
                    AlertDialog(
                        onDismissRequest = { activeDateTimePicker = null },
                        title = {
                            Text(
                                stringResource(
                                    if (picker.target == DateTimePickTarget.DEP_TIME) {
                                        R.string.trips_sheet_pick_dep_time
                                    } else {
                                        R.string.trips_sheet_pick_arr_time
                                    },
                                ),
                            )
                        },
                        text = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TimePicker(state = timeState)
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val pickedTime = LocalTime.of(timeState.hour, timeState.minute)
                                    val updated = if (picker.target == DateTimePickTarget.DEP_TIME) {
                                        seg.copy(depTime = pickedTime)
                                    } else {
                                        seg.copy(arrTime = pickedTime)
                                    }
                                    segmentForms = segmentForms.toMutableList().apply {
                                        this[picker.segmentIndex] = updated
                                    }
                                    activeDateTimePicker = null
                                },
                            ) { Text(stringResource(R.string.action_confirm)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { activeDateTimePicker = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentEditorCard(
    index: Int,
    segment: SegmentFormItem,
    airportMap: Map<String, AirportEntity>,
    canRemove: Boolean,
    onUpdate: (SegmentFormItem) -> Unit,
    onRemove: () -> Unit,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onPickDateTime: (DateTimePickTarget) -> Unit,
) {
    val originName = airportMap[segment.originIata]?.localizedName() ?: segment.originIata
    val destName = airportMap[segment.destinationIata]?.localizedName() ?: segment.destinationIata

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FlightTakeoff,
                    contentDescription = null,
                    tint = UoPurple,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.trips_sheet_seg_title, index + 1),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.trips_sheet_delete_seg_cd),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = segment.flightNumber,
                onValueChange = { input ->
                    onUpdate(segment.copy(flightNumber = input.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(8)))
                },
                label = { Text(stringResource(R.string.trips_sheet_flight_no_label)) },
                placeholder = { Text(stringResource(R.string.trips_sheet_flight_no_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Origin <-> Destination selector row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onPickOrigin,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = segment.originIata,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = originName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = {
                        onUpdate(
                            segment.copy(
                                originIata = segment.destinationIata,
                                destinationIata = segment.originIata,
                            ),
                        )
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.trips_sheet_swap_cd),
                        tint = UoPurple,
                    )
                }

                OutlinedButton(
                    onClick = onPickDestination,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = segment.destinationIata,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = destName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Departure date/time
            Text(stringResource(R.string.trips_sheet_dep_time_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onPickDateTime(DateTimePickTarget.DEP_DATE) },
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(segment.depDate.format(FORM_DATE_FMT), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onPickDateTime(DateTimePickTarget.DEP_TIME) },
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(segment.depTime.format(FORM_TIME_FMT), style = MaterialTheme.typography.labelMedium)
                }
            }

            // Arrival date/time
            Text(stringResource(R.string.trips_sheet_arr_time_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onPickDateTime(DateTimePickTarget.ARR_DATE) },
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(segment.arrDate.format(FORM_DATE_FMT), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onPickDateTime(DateTimePickTarget.ARR_TIME) },
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(segment.arrTime.format(FORM_TIME_FMT), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassengerEditorCard(
    index: Int,
    passenger: PassengerFormItem,
    canRemove: Boolean,
    onUpdate: (PassengerFormItem) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.trips_sheet_pax_title, index + 1),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.trips_sheet_delete_pax_cd),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = passenger.name,
                    onValueChange = { onUpdate(passenger.copy(name = it)) },
                    label = { Text(stringResource(R.string.trips_sheet_pax_name_label)) },
                    placeholder = { Text("CHAN TAI MAN") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                )
                OutlinedTextField(
                    value = passenger.seatNumber,
                    onValueChange = { onUpdate(passenger.copy(seatNumber = it.uppercase(Locale.US).take(5))) },
                    label = { Text(stringResource(R.string.trips_sheet_pax_seat_label)) },
                    placeholder = { Text("12A") },
                    singleLine = true,
                    modifier = Modifier.weight(0.75f),
                )
            }

            Text(stringResource(R.string.trips_sheet_pax_tier_label), style = MaterialTheme.typography.labelSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                UoFareTier.entries.forEach { tier ->
                    FilterChip(
                        selected = passenger.fareTier == tier,
                        onClick = {
                            onUpdate(
                                passenger.copy(
                                    fareTier = tier,
                                    hasCabinBag = tier.includesCabinBag,
                                    checkedBagKg = tier.checkedBagKg,
                                ),
                            )
                        },
                        label = { Text(tier.localizedName()) },
                    )
                }
            }

            Text(stringResource(R.string.trips_sheet_pax_bag_label), style = MaterialTheme.typography.labelSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(0, 20, 32, 40).forEach { kg ->
                    FilterChip(
                        selected = passenger.checkedBagKg == kg,
                        onClick = { onUpdate(passenger.copy(checkedBagKg = kg)) },
                        label = {
                            Text(if (kg == 0) stringResource(R.string.trips_sheet_pax_bag_none) else "${kg}kg")
                        },
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUpdate(passenger.copy(hasCabinBag = !passenger.hasCabinBag)) },
            ) {
                Checkbox(
                    checked = passenger.hasCabinBag,
                    onCheckedChange = { onUpdate(passenger.copy(hasCabinBag = it)) },
                )
                Text(
                    text = stringResource(R.string.trips_sheet_pax_cabin_cb),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (!passenger.hasCabinBag) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = UoWarningAmber.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = passenger.fareTier.localizedBaggageWarning(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AirportPickerDialog(
    title: String,
    airports: List<AirportEntity>,
    onDismiss: () -> Unit,
    onSelect: (AirportEntity) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(airports, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) airports
        else airports.filter { airport ->
            airport.iata.lowercase(Locale.US).contains(q) ||
                airport.nameZhHans.lowercase(Locale.ROOT).contains(q) ||
                airport.nameZhHant.lowercase(Locale.ROOT).contains(q) ||
                airport.nameEn.lowercase(Locale.ROOT).contains(q) ||
                airport.region.lowercase(Locale.US).contains(q)
        }
    }
    val isEnglish = currentAppLocale().language.equals("en", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.trips_sheet_airport_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                ) {
                    items(filtered, key = { it.iata }) { airport ->
                        val counterOnlySuffix = if (!airport.supportsOnlineCheckIn) {
                            stringResource(R.string.trips_sheet_counter_only)
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(airport) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = airport.iata,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = airport.localizedName(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = (if (isEnglish) airport.region else airport.nameEn) + counterOnlySuffix,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = airport.region,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun defaultSegmentForm(localKey: Int): SegmentFormItem {
    val tomorrow = LocalDate.now(TripsViewModel.HKT_ZONE).plusDays(7)
    return SegmentFormItem(
        localKey = localKey,
        flightNumber = "UO686",
        originIata = "HKG",
        destinationIata = "KIX",
        depDate = tomorrow,
        depTime = LocalTime.of(9, 20),
        arrDate = tomorrow,
        arrTime = LocalTime.of(14, 15),
        checkInReminderEnabled = true,
    )
}
