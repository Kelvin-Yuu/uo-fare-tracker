package com.kelvinyuu.uofaretracker.ui.deals

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.ui.theme.UoAlertOrange
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoInfoBlue
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import com.kelvinyuu.uofaretracker.ui.theme.UoWarningAmber
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val HKT_DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd HH:mm")
private val FULL_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun readTextFromClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
}

@Composable
fun CurrencyPillToggle(
    selected: CurrencyCode,
    onSelect: (CurrencyCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CurrencyCode.entries.forEach { currency ->
                val isSelected = currency == selected
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelect(currency) },
                ) {
                    Text(
                        text = currency.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromoDealCard(
    deal: PromoDealEntity,
    primaryCurrency: CurrencyCode,
    ratesPerHkd: Map<CurrencyCode, Double>,
    onToggleBookmark: () -> Unit,
    onCopyPromoCode: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onClickAlarm: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var summaryExpanded by remember(deal.id) { mutableStateOf(false) }
    var showMenu by remember(deal.id) { mutableStateOf(false) }

    val categoryStyle = remember(deal.category) { deal.category.badgeStyle() }
    val platformStyle = remember(deal.platform) { deal.platform.badgeStyle() }

    val borderStroke = when (deal.category) {
        PromoCategory.TRAVEL_ALERT -> BorderStroke(1.2.dp, UoWarningAmber.copy(alpha = 0.65f))
        PromoCategory.NEW_ROUTE -> BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.45f))
        else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top badge row: platform + category + bookmark + overflow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DealBadgePill(
                    text = deal.platform.shortLabelZh(),
                    containerColor = platformStyle.container,
                    contentColor = platformStyle.content,
                )
                Spacer(modifier = Modifier.width(6.dp))
                DealBadgePill(
                    text = deal.category.displayNameZhHans,
                    containerColor = categoryStyle.container,
                    contentColor = categoryStyle.content,
                    leadingIcon = if (deal.category == PromoCategory.TRAVEL_ALERT) {
                        Icons.Rounded.WarningAmber
                    } else null,
                )
                if (!deal.isRead) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(UoAlertOrange),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (deal.isBookmarked) {
                            Icons.Rounded.Favorite
                        } else {
                            Icons.Rounded.FavoriteBorder
                        },
                        contentDescription = if (deal.isBookmarked) "取消收藏" else "收藏",
                        tint = if (deal.isBookmarked) {
                            UoAlertOrange
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("删除此条优惠") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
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

            // Title + price hero pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = deal.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                val minPriceHkd = deal.minPriceHkd
                val rawPriceLabel = deal.minPriceLabel?.takeIf { it.isNotBlank() }
                if (minPriceHkd != null || rawPriceLabel != null) {
                    PriceHighlightPill(
                        minPriceHkd = minPriceHkd,
                        rawPriceLabel = rawPriceLabel,
                        primaryCurrency = primaryCurrency,
                        ratesPerHkd = ratesPerHkd,
                    )
                }
            }

            // Summary
            if (deal.summary.isNotBlank()) {
                Text(
                    text = deal.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (summaryExpanded) 12 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { summaryExpanded = !summaryExpanded },
                )
            }

            // Metadata chips: fare tier, promo code (1-tap copy), destination IATAs
            val hasChips = deal.fareTierHint != null ||
                !deal.promoCode.isNullOrBlank() ||
                deal.destinationIatas.isNotEmpty()
            if (hasChips) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    deal.fareTierHint?.let { tier ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (tier.includesCabinBag) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                UoWarningAmber.copy(alpha = 0.16f)
                            },
                        ) {
                            Text(
                                text = "${tier.displayNameZh} (${tier.displayNameEn})" +
                                    if (!tier.includesCabinBag) " · 不含登机箱" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (tier.includesCabinBag) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    deal.promoCode?.takeIf { it.isNotBlank() }?.let { code ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCopyPromoCode(code) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalOffer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "优惠码 $code",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "复制优惠码",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    if (deal.destinationIatas.isNotEmpty()) {
                        val visibleIatas = deal.destinationIatas.take(5)
                        val extraCount = deal.destinationIatas.size - visibleIatas.size
                        visibleIatas.forEach { iata ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = iata,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                )
                            }
                        }
                        if (extraCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "+$extraCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Travel window & sale time info
            val saleWindowText = formatSaleWindow(deal.saleStartEpochMs, deal.saleEndEpochMs)
            val publishTimeText = formatEpochHkt(deal.publishedAtEpochMs ?: deal.discoveredAtEpochMs)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!deal.travelWindowText.isNullOrBlank()) {
                    InfoMetaLine(
                        icon = Icons.Rounded.Flight,
                        text = "适用旅游日期：${deal.travelWindowText}",
                    )
                }
                if (saleWindowText != null) {
                    InfoMetaLine(
                        icon = Icons.Rounded.Schedule,
                        text = "抢购时间：$saleWindowText (HKT)",
                    )
                }
                InfoMetaLine(
                    icon = Icons.Rounded.AccessTime,
                    text = "收录/发布：$publishTimeText",
                )
            }

            // Scheduled alarm banner
            if (deal.isAlarmScheduled && deal.alarmTargetEpochMs != null) {
                val alarmTimeText = formatEpochHkt(deal.alarmTargetEpochMs)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = UoAlertOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, UoAlertOrange.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClickAlarm),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = UoAlertOrange,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "已设抢票闹钟 · 开售 $alarmTimeText HKT（点击修改或取消）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onClickAlarm,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = if (deal.isAlarmScheduled) {
                        BorderStroke(1.dp, UoAlertOrange)
                    } else {
                        ButtonDefaults.outlinedButtonBorder(enabled = true)
                    },
                ) {
                    Icon(
                        imageVector = if (deal.isAlarmScheduled) {
                            Icons.Rounded.AlarmOn
                        } else {
                            Icons.Rounded.Alarm
                        },
                        contentDescription = null,
                        tint = if (deal.isAlarmScheduled) {
                            UoAlertOrange
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (deal.isAlarmScheduled) "管理闹钟" else "设抢票闹钟",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val targetUrl = deal.url.ifBlank { HkExpressWebParser.OFFICIAL_OFFERS_CN_URL }
                FilledTonalButton(
                    onClick = { onOpenUrl(targetUrl) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = if (deal.url.isNotBlank()) "查看详情" else "去官网",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceHighlightPill(
    minPriceHkd: Int?,
    rawPriceLabel: String?,
    primaryCurrency: CurrencyCode,
    ratesPerHkd: Map<CurrencyCode, Double>,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = UoDealTeal.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (minPriceHkd != null) {
                val converted = ExchangeRateConverter.convertWhole(
                    amountWhole = minPriceHkd,
                    from = CurrencyCode.HKD,
                    to = primaryCurrency,
                    rates = ratesPerHkd,
                )
                Text(
                    text = "${primaryCurrency.symbol}${converted}起",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = UoDealTeal,
                )
                if (primaryCurrency != CurrencyCode.HKD) {
                    Text(
                        text = "HK\$$minPriceHkd",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (!rawPriceLabel.isNullOrBlank()) {
                Text(
                    text = rawPriceLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = UoDealTeal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DealBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun InfoMetaLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FlashSaleAlarmDialog(
    deal: PromoDealEntity,
    leadFirstMin: Int,
    leadSecondMin: Int,
    onDismiss: () -> Unit,
    onConfirmSchedule: (Long) -> Unit,
    onCancelAlarm: () -> Unit,
) {
    val hktZone = DealsViewModel.HKT_ZONE
    val nowHkt = remember { ZonedDateTime.now(hktZone) }
    val initialDateTime = remember(deal.id, deal.alarmTargetEpochMs, deal.saleStartEpochMs) {
        val candidateMs = deal.alarmTargetEpochMs
            ?: deal.saleStartEpochMs?.takeIf { it > System.currentTimeMillis() + 120_000L }
        if (candidateMs != null) {
            Instant.ofEpochMilli(candidateMs).atZone(hktZone).toLocalDateTime()
        } else {
            LocalDateTime.of(nowHkt.toLocalDate().plusDays(1), LocalTime.of(10, 0))
        }
    }

    var selectedDate by remember(deal.id) { mutableStateOf(initialDateTime.toLocalDate()) }
    var selectedTime by remember(deal.id) { mutableStateOf(initialDateTime.toLocalTime()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val selectedEpochMs = remember(selectedDate, selectedTime) {
        LocalDateTime.of(selectedDate, selectedTime).atZone(hktZone).toInstant().toEpochMilli()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Alarm,
                contentDescription = null,
                tint = UoPurple,
            )
        },
        title = {
            Text(
                text = "设置抢票倒计时闹钟",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = deal.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "系统将在开售前 $leadFirstMin 分钟与 $leadSecondMin 分钟发送高优先级抢票提醒（按香港时间 HKT）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = "快捷预设",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val saleStart = deal.saleStartEpochMs
                    if (saleStart != null && saleStart > System.currentTimeMillis() + 120_000L) {
                        val dt = Instant.ofEpochMilli(saleStart).atZone(hktZone).toLocalDateTime()
                        AssistChip(
                            onClick = {
                                selectedDate = dt.toLocalDate()
                                selectedTime = dt.toLocalTime()
                            },
                            label = { Text("活动开售 ${dt.format(HKT_DATE_TIME_FMT)}") },
                        )
                    }
                    AssistChip(
                        onClick = {
                            selectedDate = nowHkt.toLocalDate().plusDays(1)
                            selectedTime = LocalTime.of(10, 0)
                        },
                        label = { Text("明天 10:00 HKT") },
                    )
                    AssistChip(
                        onClick = {
                            selectedDate = nowHkt.toLocalDate().plusDays(1)
                            selectedTime = LocalTime.of(12, 0)
                        },
                        label = { Text("明天 12:00 HKT") },
                    )
                    AssistChip(
                        onClick = {
                            val oneHourLater = ZonedDateTime.now(hktZone).plusHours(1).withSecond(0).withNano(0)
                            selectedDate = oneHourLater.toLocalDate()
                            selectedTime = oneHourLater.toLocalTime()
                        },
                        label = { Text("1 小时后") },
                    )
                }

                Text(
                    text = "自定义开售时间 (HKT)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(selectedDate.format(FULL_DATE_FMT), style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(0.75f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(selectedTime.format(TIME_FMT), style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (deal.isAlarmScheduled) {
                    TextButton(
                        onClick = onCancelAlarm,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlarmOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("取消当前抢票闹钟")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmSchedule(selectedEpochMs) }) {
                Text("确认设置")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )

    if (showDatePicker) {
        val initialUtcMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择开售时间 (HKT)") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddManualDealSheet(
    initialSharedText: String?,
    onParseRawText: (String) -> ManualPromoPrefill,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        summary: String,
        url: String,
        platform: PromoPlatform,
        category: PromoCategory,
        minPriceHkdText: String,
        minPriceLabel: String,
        promoCode: String,
        fareTierHint: UoFareTier?,
        travelWindowText: String,
    ) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var rawPasteText by remember { mutableStateOf(initialSharedText.orEmpty()) }
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf(PromoPlatform.XIAOHONGSHU) }
    var category by remember { mutableStateOf(PromoCategory.FLASH_SALE) }
    var minPriceHkdText by remember { mutableStateOf("") }
    var minPriceLabel by remember { mutableStateOf("") }
    var promoCode by remember { mutableStateOf("") }
    var fareTierHint by remember { mutableStateOf<UoFareTier?>(null) }
    var travelWindowText by remember { mutableStateOf("") }
    var parseFeedback by remember { mutableStateOf<String?>(null) }

    fun applyParsedText(text: String) {
        if (text.isBlank()) return
        val prefill = onParseRawText(text)
        title = prefill.title
        summary = prefill.summary
        url = prefill.url
        platform = prefill.platform
        category = prefill.category
        minPriceHkdText = prefill.minPriceHkdText
        minPriceLabel = prefill.minPriceLabel
        promoCode = prefill.promoCode
        fareTierHint = prefill.fareTierHint
        travelWindowText = prefill.travelWindowText
        parseFeedback = buildString {
            append("已自动识别：${prefill.platform.shortLabelZh()} · ${prefill.category.displayNameZhHans}")
            if (prefill.minPriceHkdText.isNotBlank()) append(" · HK\$${prefill.minPriceHkdText}")
            if (prefill.promoCode.isNotBlank()) append(" · 优惠码 ${prefill.promoCode}")
        }
    }

    LaunchedEffect(initialSharedText) {
        if (!initialSharedText.isNullOrBlank()) {
            rawPasteText = initialSharedText
            applyParsedText(initialSharedText)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "手动录入 / 分享导入优惠",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // Quick smart paste box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "粘贴小红书 / 微信 / 官网优惠文案，一键提取关键信息",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = rawPasteText,
                        onValueChange = { rawPasteText = it },
                        placeholder = { Text("例：HK Express 日本线闪促单程 HK\$138 起，优惠码 UOJP26，轻便飞...") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                readTextFromClipboard(context)?.let { clip ->
                                    rawPasteText = clip
                                    applyParsedText(clip)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("粘贴并识别")
                        }
                        FilledTonalButton(
                            onClick = { applyParsedText(rawPasteText) },
                            enabled = rawPasteText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("智能解析")
                        }
                    }
                    if (!parseFeedback.isNullOrBlank()) {
                        Text(
                            text = parseFeedback.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = UoDealTeal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("优惠标题 *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it },
                label = { Text("详情摘要 / 抢票要点") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            // Platform selector
            Text("来源平台", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    PromoPlatform.XIAOHONGSHU,
                    PromoPlatform.WECHAT_SERVICE,
                    PromoPlatform.WECHAT_MINI,
                    PromoPlatform.WEBSITE,
                    PromoPlatform.MEDIA_CENTRE,
                    PromoPlatform.COMMUNITY_RSS,
                ).forEach { p ->
                    FilterChip(
                        selected = platform == p,
                        onClick = { platform = p },
                        label = { Text(p.shortLabelZh()) },
                    )
                }
            }

            // Category selector
            Text("活动分类", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PromoCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.displayNameZhHans) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = minPriceHkdText,
                    onValueChange = { input -> minPriceHkdText = input.filter { it.isDigit() } },
                    label = { Text("最低价 (HKD)") },
                    placeholder = { Text("如 138") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = promoCode,
                    onValueChange = { promoCode = it.uppercase() },
                    label = { Text("优惠码（可选）") },
                    placeholder = { Text("如 UO2026") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("适用票价档位（可选）", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = fareTierHint == null,
                    onClick = { fareTierHint = null },
                    label = { Text("不限") },
                )
                UoFareTier.entries.forEach { tier ->
                    FilterChip(
                        selected = fareTierHint == tier,
                        onClick = { fareTierHint = tier },
                        label = { Text(tier.displayNameZh) },
                    )
                }
            }

            OutlinedTextField(
                value = travelWindowText,
                onValueChange = { travelWindowText = it },
                label = { Text("适用旅游日期（可选）") },
                placeholder = { Text("如 2026年5月-7月") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("活动链接 URL（可选）") },
                placeholder = { Text("https://www.hkexpress.com/...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(
                        title,
                        summary,
                        url,
                        platform,
                        category,
                        minPriceHkdText,
                        minPriceLabel,
                        promoCode,
                        fareTierHint,
                        travelWindowText,
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("保存到优惠雷达", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class BadgeColorPair(
    val container: Color,
    val content: Color,
)

private fun PromoCategory.badgeStyle(): BadgeColorPair = when (this) {
    PromoCategory.FLASH_SALE -> BadgeColorPair(
        container = UoPurple.copy(alpha = 0.14f),
        content = UoPurple,
    )
    PromoCategory.NEW_ROUTE -> BadgeColorPair(
        container = UoDealTeal.copy(alpha = 0.14f),
        content = UoDealTeal,
    )
    PromoCategory.TRAVEL_ALERT -> BadgeColorPair(
        container = UoWarningAmber.copy(alpha = 0.20f),
        content = Color(0xFFB45309),
    )
    PromoCategory.PARTNER_OTHER -> BadgeColorPair(
        container = UoInfoBlue.copy(alpha = 0.14f),
        content = UoInfoBlue,
    )
}

private fun PromoPlatform.badgeStyle(): BadgeColorPair = when (this) {
    PromoPlatform.WEBSITE -> BadgeColorPair(
        container = UoPurple.copy(alpha = 0.12f),
        content = UoPurple,
    )
    PromoPlatform.MEDIA_CENTRE -> BadgeColorPair(
        container = UoInfoBlue.copy(alpha = 0.12f),
        content = UoInfoBlue,
    )
    PromoPlatform.WECHAT_SERVICE, PromoPlatform.WECHAT_MINI -> BadgeColorPair(
        container = Color(0xFF07C160).copy(alpha = 0.14f),
        content = Color(0xFF068F47),
    )
    PromoPlatform.XIAOHONGSHU -> BadgeColorPair(
        container = Color(0xFFFF2442).copy(alpha = 0.13f),
        content = Color(0xFFD91E36),
    )
    PromoPlatform.EMAIL_NEWSLETTER, PromoPlatform.COMMUNITY_RSS -> BadgeColorPair(
        container = Color(0xFF64748B).copy(alpha = 0.14f),
        content = Color(0xFF475569),
    )
}

private fun PromoPlatform.shortLabelZh(): String = when (this) {
    PromoPlatform.WEBSITE -> "官网"
    PromoPlatform.MEDIA_CENTRE -> "媒体中心"
    PromoPlatform.WECHAT_SERVICE -> "微信"
    PromoPlatform.WECHAT_MINI -> "小程序"
    PromoPlatform.XIAOHONGSHU -> "小红书"
    PromoPlatform.EMAIL_NEWSLETTER -> "邮件"
    PromoPlatform.COMMUNITY_RSS -> "社区"
}

private fun formatEpochHkt(epochMs: Long): String {
    return Instant.ofEpochMilli(epochMs)
        .atZone(DealsViewModel.HKT_ZONE)
        .format(HKT_DATE_TIME_FMT)
}

private fun formatSaleWindow(startMs: Long?, endMs: Long?): String? {
    return when {
        startMs != null && endMs != null -> "${formatEpochHkt(startMs)} – ${formatEpochHkt(endMs)}"
        startMs != null -> "${formatEpochHkt(startMs)} 起"
        endMs != null -> "截至 ${formatEpochHkt(endMs)}"
        else -> null
    }
}
