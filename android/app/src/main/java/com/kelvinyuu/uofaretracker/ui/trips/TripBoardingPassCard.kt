package com.kelvinyuu.uofaretracker.ui.trips

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.CheckInReminderCalculator
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.ui.common.currentAppLocale
import com.kelvinyuu.uofaretracker.ui.common.localizedBaggageWarning
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.theme.UoAlertOrange
import com.kelvinyuu.uofaretracker.ui.theme.UoDangerRed
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoInfoBlue
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import com.kelvinyuu.uofaretracker.ui.theme.UoPurpleDark
import com.kelvinyuu.uofaretracker.ui.theme.UoWarningAmber
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TRIP_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val CHECKIN_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)

@Composable
private fun rememberTripDateFormatter(): DateTimeFormatter {
    val locale = currentAppLocale()
    val pattern = if (locale.language.equals("zh", ignoreCase = true)) "MM月dd日 (E)" else "MMM dd (E)"
    return remember(locale) { DateTimeFormatter.ofPattern(pattern, locale) }
}

internal fun copyTripTextToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun readTripTextFromClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
}

/**
 * Launches Android's native Calendar insert intent prefilled with the first upcoming (or first)
 * flight leg, HKG T2 Aisle U location guidance, PNR, and baggage warnings.
 */
fun launchFlightCalendarIntent(
    context: Context,
    details: BookingOrderWithDetails,
    airportMap: Map<String, AirportEntity>,
): Boolean {
    val segments = details.sortedSegments
    val primarySegment = segments.firstOrNull { it.departureEpochMs >= System.currentTimeMillis() }
        ?: segments.firstOrNull()
        ?: return false

    val originName = airportMap[primarySegment.originIata]?.localizedName(context) ?: primarySegment.originIata
    val destName = airportMap[primarySegment.destinationIata]?.localizedName(context) ?: primarySegment.destinationIata
    val isHkgOrigin = primarySegment.originIata.equals("HKG", ignoreCase = true)

    val title = "HK Express ${primarySegment.flightNumber} ${primarySegment.originIata}→${primarySegment.destinationIata} ($originName-$destName)"
    val location = if (isHkgOrigin) {
        context.getString(R.string.trips_cal_hkg_location)
    } else {
        val baseLoc = context.getString(R.string.trips_cal_airport_suffix, originName, primarySegment.originIata)
        primarySegment.departureTerminal?.takeIf { it.isNotBlank() }?.let {
            "$baseLoc · $it"
        } ?: baseLoc
    }

    val description = buildString {
        appendLine(context.getString(R.string.trips_cal_pnr, details.order.pnr))
        appendLine(context.getString(R.string.trips_cal_channel, details.order.bookingChannel.localizedName(context)))
        if (isHkgOrigin) {
            appendLine(context.getString(R.string.trips_cal_hkg_tip))
        }
        appendLine()
        appendLine(context.getString(R.string.trips_cal_segments_header))
        segments.forEachIndexed { idx, seg ->
            val depZone = resolveZoneId(seg.originTimezone)
            val arrZone = resolveZoneId(seg.destinationTimezone)
            val depStr = Instant.ofEpochMilli(seg.departureEpochMs).atZone(depZone).format(CHECKIN_TIME_FMT)
            val arrStr = Instant.ofEpochMilli(seg.arrivalEpochMs).atZone(arrZone).format(CHECKIN_TIME_FMT)
            appendLine("${idx + 1}. ${seg.flightNumber} ${seg.originIata} → ${seg.destinationIata} | $depStr - $arrStr")
        }
        if (details.passengers.isNotEmpty()) {
            appendLine()
            appendLine(context.getString(R.string.trips_cal_passengers_header))
            details.passengers.forEach { p ->
                val cabinText = context.getString(
                    if (p.hasCabinBag) R.string.trips_cal_cabin_yes else R.string.trips_cal_cabin_no,
                )
                val checkedText = if (p.checkedBagKg > 0) {
                    context.getString(R.string.trips_cal_checked_yes, p.checkedBagKg)
                } else {
                    context.getString(R.string.trips_cal_checked_no)
                }
                val seatText = p.seatNumber?.takeIf { it.isNotBlank() }?.let {
                    context.getString(R.string.trips_cal_seat_suffix, it)
                }.orEmpty()
                appendLine("- ${p.passengerName} (${p.fareTier.localizedName(context)}): $cabinText / $checkedText$seatText")
            }
            val warnTier = details.passengers.firstOrNull { !it.hasCabinBag }?.fareTier
                ?: details.passengers.first().fareTier
            appendLine(context.getString(R.string.trips_cal_baggage_warn, warnTier.localizedBaggageWarning(context)))
        }
        appendLine()
        append(context.getString(R.string.trips_cal_manage_url, TripsViewModel.MANAGE_BOOKING_URL))
    }

    val beginMs = primarySegment.departureEpochMs
    val endMs = if (primarySegment.arrivalEpochMs > beginMs) {
        primarySegment.arrivalEpochMs
    } else {
        beginMs + 3L * 3_600_000L
    }

    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.Events.EVENT_LOCATION, location)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
    }

    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardingPassTripCard(
    details: BookingOrderWithDetails,
    airportMap: Map<String, AirportEntity>,
    primaryCurrency: CurrencyCode,
    ratesPerHkd: Map<CurrencyCode, Double>,
    onCopyPnr: (String) -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onOpenManageBooking: () -> Unit,
    onOpenFlightStatus: () -> Unit,
    onSyncCalendar: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val order = details.order
    val segments = details.sortedSegments
    val passengers = details.passengers
    val nowMs = System.currentTimeMillis()
    var showMenu by remember(order.id) { mutableStateOf(false) }

    val convertedPaidMinor = ExchangeRateConverter.convertMinorUnits(
        amountMinor = order.totalPaidMinor,
        from = order.currencyCode,
        to = primaryCurrency,
        rates = ratesPerHkd,
    )
    val primaryPaidText = primaryCurrency.formatMinorUnits(convertedPaidMinor)
    val originalPaidText = if (order.currencyCode != primaryCurrency && order.totalPaidMinor > 0L) {
        stringResource(R.string.trips_bp_orig_paid, order.currencyCode.formatMinorUnits(order.totalPaidMinor))
    } else null

    val reminderEnabled = segments.any { it.checkInReminderEnabled }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Boarding pass UO Purple header band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(UoPurple, UoPurpleDark),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.trips_bp_pnr_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onCopyPnr(order.pnr) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = order.pnr.ifBlank { "------" },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.trips_bp_copy_pnr_cd),
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (order.totalPaidMinor > 0L) {
                                Text(
                                    text = primaryPaidText,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                if (originalPaidText != null) {
                                    Text(
                                        text = originalPaidText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.trips_bp_options_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.trips_bp_edit_trip)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onEdit()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.trips_bp_delete_trip),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onDelete()
                                    },
                                )
                            }
                        }
                    }

                    // Channel + passenger count + cancelled pill row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HeaderWhitePill(text = order.bookingChannel.localizedName())
                        HeaderWhitePill(
                            text = stringResource(
                                R.string.trips_bp_pax_count,
                                passengers.size.coerceAtLeast(1),
                            ),
                        )
                        HeaderWhitePill(text = stringResource(R.string.trips_bp_seg_count, segments.size))
                        if (order.isCancelled) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = UoDangerRed,
                            ) {
                                Text(
                                    text = stringResource(R.string.trips_bp_cancelled),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Flight segments list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                segments.forEachIndexed { index, segment ->
                    if (index > 0) {
                        TicketDashedDivider()
                    }
                    FlightSegmentBlock(
                        segment = segment,
                        segmentIndex = index,
                        totalSegments = segments.size,
                        airportMap = airportMap,
                        nowMs = nowMs,
                    )
                }

                // Online check-in reminder switch row
                if (segments.isNotEmpty() && !order.isCancelled) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = if (reminderEnabled) UoPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.trips_bp_reminder_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(
                                        if (reminderEnabled) {
                                            R.string.trips_bp_reminder_on_desc
                                        } else {
                                            R.string.trips_bp_reminder_off_desc
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = onToggleReminder,
                            )
                        }
                    }
                }

                TicketDashedDivider()

                // 3. Multi-passenger & UO 4-tier baggage trap section
                PassengerBaggageSection(passengers = passengers)

                if (order.notes.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.trips_bp_notes, order.notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // 4. Quick Action Row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenManageBooking,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.trips_bp_manage_booking_btn),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenFlightStatus,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlightTakeoff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.trips_bp_flight_status_btn), style = MaterialTheme.typography.labelMedium)
                        }

                        FilledTonalButton(
                            onClick = onSyncCalendar,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = if (order.calendarSynced) {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = UoDealTeal.copy(alpha = 0.16f),
                                    contentColor = UoDealTeal,
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors()
                            },
                        ) {
                            Icon(
                                imageVector = if (order.calendarSynced) {
                                    Icons.Rounded.EventAvailable
                                } else {
                                    Icons.Rounded.CalendarMonth
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (order.calendarSynced) {
                                        R.string.trips_bp_calendar_synced
                                    } else {
                                        R.string.trips_bp_calendar_sync
                                    },
                                ),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlightSegmentBlock(
    segment: FlightSegmentEntity,
    segmentIndex: Int,
    totalSegments: Int,
    airportMap: Map<String, AirportEntity>,
    nowMs: Long,
) {
    val originAirport = airportMap[segment.originIata]
    val destAirport = airportMap[segment.destinationIata]
    val originZone = resolveZoneId(originAirport?.timezone ?: segment.originTimezone)
    val destZone = resolveZoneId(destAirport?.timezone ?: segment.destinationTimezone)

    val depZoned = Instant.ofEpochMilli(segment.departureEpochMs).atZone(originZone)
    val arrZoned = Instant.ofEpochMilli(segment.arrivalEpochMs).atZone(destZone)
    val nextDayDiff = Duration.between(
        depZoned.toLocalDate().atStartOfDay(),
        arrZoned.toLocalDate().atStartOfDay(),
    ).toDays().toInt()

    val tripDateFmt = rememberTripDateFormatter()
    val legTag = when {
        totalSegments == 1 -> stringResource(R.string.trips_bp_leg_single)
        totalSegments == 2 && segmentIndex == 0 -> stringResource(R.string.trips_bp_leg_outbound)
        totalSegments == 2 && segmentIndex == 1 -> stringResource(R.string.trips_bp_leg_return)
        else -> stringResource(R.string.trips_bp_leg_nth, segmentIndex + 1)
    }

    val countdownText = formatCountdownText(segment.departureEpochMs, nowMs)
    val durationText = formatFlightDuration(segment.departureEpochMs, segment.arrivalEpochMs)

    val timeline = remember(segment.originIata, segment.departureEpochMs, originAirport?.supportsOnlineCheckIn) {
        CheckInReminderCalculator.calculate(
            originIata = segment.originIata,
            departureEpochMs = segment.departureEpochMs,
            supportsOnlineCheckInOverride = originAirport?.supportsOnlineCheckIn,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Flight number + leg badge + countdown badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = segment.flightNumber,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = legTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (segment.departureEpochMs > nowMs) {
                    UoAlertOrange.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (segment.departureEpochMs > nowMs) {
                        UoAlertOrange
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }

        // Airport hero row: Origin -> Plane -> Destination
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Origin
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = segment.originIata,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = originAirport?.localizedName() ?: segment.originIata,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = depZoned.format(TRIP_TIME_FMT),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = depZoned.format(tripDateFmt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Center flight line + duration
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flight,
                    contentDescription = null,
                    tint = UoPurple,
                    modifier = Modifier.size(22.dp),
                )
                if (durationText != null) {
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Destination
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = segment.destinationIata,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                )
                Text(
                    text = destAirport?.localizedName() ?: segment.destinationIata,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = arrZoned.format(TRIP_TIME_FMT),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (nextDayDiff > 0) {
                        Text(
                            text = stringResource(R.string.trips_bp_next_day, nextDayDiff),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = UoAlertOrange,
                        )
                    }
                }
                Text(
                    text = arrZoned.format(tripDateFmt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // HKG Terminal 2 Aisle U Highlighted Banner
        if (timeline.isHkgDeparture) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = UoPurple.copy(alpha = 0.11f),
                border = BorderStroke(1.2.dp, UoPurple.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = UoPurple,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.trips_bp_hkg_t2_banner_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = UoPurple,
                        )
                        Text(
                            text = stringResource(R.string.trips_bp_hkg_t2_banner_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Online Check-In status banner (T-48h open time or unsupported origin warning)
        if (!timeline.supportsOnlineCheckIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.trip_checkin_not_supported),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        } else {
            val openMs = timeline.onlineCheckInOpenEpochMs
            val isOpenNow = openMs != null && nowMs >= openMs && nowMs < segment.departureEpochMs
            val openText = openMs?.let {
                Instant.ofEpochMilli(it).atZone(originZone).format(CHECKIN_TIME_FMT)
            }.orEmpty()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isOpenNow) {
                    UoDealTeal.copy(alpha = 0.14f)
                } else {
                    UoInfoBlue.copy(alpha = 0.09f)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isOpenNow) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (isOpenNow) UoDealTeal else UoInfoBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isOpenNow) {
                            stringResource(R.string.trips_bp_checkin_open_now)
                        } else {
                            stringResource(R.string.trips_bp_checkin_open_at, openText)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOpenNow) UoDealTeal else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassengerBaggageSection(
    passengers: List<PassengerAllowanceEntity>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Luggage,
                contentDescription = null,
                tint = UoPurple,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.trips_bp_pax_baggage_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        if (passengers.isEmpty()) {
            Text(
                text = stringResource(R.string.trips_bp_no_pax_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return
        }

        passengers.forEach { passenger ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = passenger.passengerName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = passenger.fareTier.localizedName(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (passenger.hasCabinBag) {
                                UoDealTeal.copy(alpha = 0.14f)
                            } else {
                                UoDangerRed.copy(alpha = 0.13f)
                            },
                        ) {
                            Text(
                                text = stringResource(
                                    if (passenger.hasCabinBag) {
                                        R.string.trips_bp_cabin_yes
                                    } else {
                                        R.string.trips_bp_cabin_no
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (passenger.hasCabinBag) UoDealTeal else UoDangerRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (passenger.checkedBagKg > 0) {
                                UoPurple.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = if (passenger.checkedBagKg > 0) {
                                    stringResource(R.string.trips_bp_checked_yes, passenger.checkedBagKg)
                                } else {
                                    stringResource(R.string.trips_bp_checked_no)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (passenger.checkedBagKg > 0) {
                                    UoPurple
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        passenger.seatNumber?.takeIf { it.isNotBlank() }?.let { seat ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = UoInfoBlue.copy(alpha = 0.12f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AirlineSeatReclineNormal,
                                        contentDescription = null,
                                        tint = UoInfoBlue,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.trips_bp_seat, seat),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = UoInfoBlue,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Baggage trap warning banner (prominent amber/red when any passenger lacks overhead cabin bag)
        val noCabinBagPassenger = passengers.firstOrNull { !it.hasCabinBag }
        val warningTier = noCabinBagPassenger?.fareTier ?: passengers.first().fareTier
        val isHighRisk = noCabinBagPassenger != null

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isHighRisk) {
                UoWarningAmber.copy(alpha = 0.18f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = if (isHighRisk) {
                BorderStroke(1.2.dp, UoWarningAmber.copy(alpha = 0.7f))
            } else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (isHighRisk) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (isHighRisk) {
                        Text(
                            text = stringResource(
                                R.string.trips_bp_baggage_trap_title,
                                warningTier.localizedName(),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                        )
                    }
                    Text(
                        text = warningTier.localizedBaggageWarning(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHighRisk) {
                            Color(0xFF78350F)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderWhitePill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.18f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun TicketDashedDivider(modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        drawLine(
            color = lineColor,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
        )
    }
}

private fun resolveZoneId(rawZone: String): ZoneId {
    return runCatching { ZoneId.of(rawZone) }.getOrDefault(TripsViewModel.HKT_ZONE)
}

@Composable
private fun formatCountdownText(departureEpochMs: Long, nowMs: Long): String {
    val diffMs = departureEpochMs - nowMs
    if (diffMs <= 0L) return stringResource(R.string.trips_bp_departed)
    val totalMinutes = diffMs / 60_000L
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> stringResource(R.string.trips_bp_countdown_days, days, hours)
        hours > 0 -> stringResource(R.string.trips_bp_countdown_hours, hours, minutes)
        else -> stringResource(R.string.trips_bp_countdown_mins, minutes.coerceAtLeast(1))
    }
}

private fun formatFlightDuration(depMs: Long, arrMs: Long): String? {
    val diffMin = (arrMs - depMs) / 60_000L
    if (diffMin <= 0L || diffMin > 24 * 60L) return null
    val h = diffMin / 60
    val m = diffMin % 60
    return "${h}h ${m}m"
}
