package com.kelvinyuu.uofaretracker.ui.tracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.PriceCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.FarePriceAnalyzer
import com.kelvinyuu.uofaretracker.core.domain.calculator.OtaDeepLinkBuilder
import com.kelvinyuu.uofaretracker.core.domain.calculator.PriceDropReason
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.core.domain.model.WatchedRouteLeg
import com.kelvinyuu.uofaretracker.data.repository.WatchedRouteWithSnapshots
import com.kelvinyuu.uofaretracker.ui.common.localizedLabel
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.common.resolveAirportOrGroupLabel
import com.kelvinyuu.uofaretracker.ui.theme.UoAlertOrange
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private val DATE_ISO_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
private val MONTH_ISO_REGEX = Regex("""^\d{4}-\d{2}$""")

@Composable
fun RouteWatchTabContent(
    uiState: TrackerUiState,
    onRefreshAll: () -> Unit,
    onSeedDemo: () -> Unit,
    onClearDemo: () -> Unit,
    onAddRoute: () -> Unit,
    onEditRoute: (WatchedRouteEntity) -> Unit,
    onDeleteRoute: (Long) -> Unit,
    onToggleEnabled: (Long, Boolean) -> Unit,
    onCheckNow: (Long) -> Unit,
    onRecordManual: (WatchedRouteEntity) -> Unit,
    onCompareOta: (WatchedRouteEntity) -> Unit,
    onCalcTotal: (WatchedRouteWithSnapshots) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDeleteRouteId by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "watch_summary_bar") {
            WatchSummaryHeaderBar(
                totalCount = uiState.watchedRoutes.size,
                activeCount = uiState.watchedRoutes.count { it.route.enabled },
                isCheckingAll = uiState.isCheckingPrices && uiState.checkingRouteId == null,
                hasDemoRoutes = uiState.hasDemoRoutes,
                onRefreshAll = onRefreshAll,
                onSeedDemo = onSeedDemo,
                onClearDemo = onClearDemo,
            )
        }

        if (uiState.watchedRoutes.isEmpty()) {
            item(key = "watch_empty_state") {
                WatchEmptyStateCard(
                    onAddRoute = onAddRoute,
                    onSeedDemo = onSeedDemo,
                )
            }
        } else {
            items(
                items = uiState.watchedRoutes,
                key = { it.route.id },
            ) { item ->
                RouteWatchCard(
                    item = item,
                    airports = uiState.airports,
                    primaryCurrency = uiState.primaryCurrency,
                    rates = uiState.ratesSnapshot.ratesPerHkd,
                    isCheckingThis = uiState.isCheckingPrices && uiState.checkingRouteId == item.route.id,
                    onToggleEnabled = { enabled -> onToggleEnabled(item.route.id, enabled) },
                    onCheckNow = { onCheckNow(item.route.id) },
                    onRecordManual = { onRecordManual(item.route) },
                    onCompareOta = { onCompareOta(item.route) },
                    onCalcTotal = { onCalcTotal(item) },
                    onEdit = { onEditRoute(item.route) },
                    onDelete = { pendingDeleteRouteId = item.route.id },
                )
            }
        }

        item(key = "watch_bottom_spacer") {
            Spacer(modifier = Modifier.height(72.dp))
        }
    }

    val deleteId = pendingDeleteRouteId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteRouteId = null },
            title = { Text(stringResource(R.string.watch_card_delete_title)) },
            text = { Text(stringResource(R.string.watch_card_delete_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRoute(deleteId)
                        pendingDeleteRouteId = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRouteId = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun WatchSummaryHeaderBar(
    totalCount: Int,
    activeCount: Int,
    isCheckingAll: Boolean,
    hasDemoRoutes: Boolean,
    onRefreshAll: () -> Unit,
    onSeedDemo: () -> Unit,
    onClearDemo: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.watch_summary_active_count, activeCount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.watch_summary_total_count, totalCount, activeCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = if (hasDemoRoutes) onClearDemo else onSeedDemo,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Science,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (hasDemoRoutes) R.string.watch_demo_clear else R.string.watch_demo_seed,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                FilledTonalButton(
                    onClick = onRefreshAll,
                    enabled = !isCheckingAll && activeCount > 0,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    if (isCheckingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (isCheckingAll) R.string.watch_refreshing else R.string.watch_refresh_all,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchEmptyStateCard(
    onAddRoute: () -> Unit,
    onSeedDemo: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoGraph,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = stringResource(R.string.watch_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.watch_empty_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onAddRoute,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.watch_empty_add_btn))
                }
                OutlinedButton(
                    onClick = onSeedDemo,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Science,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.watch_empty_demo_btn))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteWatchCard(
    item: WatchedRouteWithSnapshots,
    airports: List<AirportEntity>,
    primaryCurrency: CurrencyCode,
    rates: Map<CurrencyCode, Double>,
    isCheckingThis: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onRecordManual: () -> Unit,
    onCompareOta: () -> Unit,
    onCalcTotal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val route = item.route
    val summary = item.summary
    val legs = remember(route.legsJson) { FarePriceAnalyzer.parseLegs(route.legsJson) }

    val providerOption = remember(route.providerPreference) {
        FareProviderOption.entries.firstOrNull {
            it.code.equals(route.providerPreference, ignoreCase = true)
        } ?: FareProviderOption.AUTO
    }

    val routeBadgeText = remember(route, legs) {
        if (route.tripType == WatchTripType.MULTI_CITY && legs.isNotEmpty()) {
            legs.joinToString(" · ") { leg ->
                "${AirportGroupCatalog.displayCode(leg.originIata)} → ${AirportGroupCatalog.displayCode(leg.destinationIata)}"
            }
        } else {
            val arrow = if (route.tripType == WatchTripType.ROUND_TRIP) "⇄" else "→"
            "${AirportGroupCatalog.displayCode(route.originIata)} $arrow ${AirportGroupCatalog.displayCode(route.destinationIata)}"
        }
    }

    val flightChips = remember(route, legs) {
        if (route.tripType == WatchTripType.MULTI_CITY && legs.isNotEmpty()) {
            legs.mapNotNull { it.preferredFlightNumber?.takeIf { fn -> fn.isNotBlank() } }.distinct()
        } else {
            val outFn = route.outboundFlightNumber?.takeIf { it.isNotBlank() }
            val retFn = route.returnFlightNumber?.takeIf { it.isNotBlank() }
            when {
                outFn != null && retFn != null -> listOf("$outFn / $retFn")
                outFn != null -> listOf(outFn)
                retFn != null -> listOf(retFn)
                else -> emptyList()
            }
        }
    }

    val targetHkd = remember(route.targetPriceMajor, route.currencyCode, rates) {
        ExchangeRateConverter.convert(
            amount = route.targetPriceMajor,
            from = route.currencyCode,
            to = CurrencyCode.HKD,
            rates = rates,
        )
    }

    val targetPrimary = remember(targetHkd, primaryCurrency, rates) {
        ExchangeRateConverter.convert(
            amount = targetHkd,
            from = CurrencyCode.HKD,
            to = primaryCurrency,
            rates = rates,
        )
    }

    val latestHkd = summary.latestPriceHkd
    val latestPrimary = latestHkd?.let {
        ExchangeRateConverter.convert(
            amount = it,
            from = CurrencyCode.HKD,
            to = primaryCurrency,
            rates = rates,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (route.enabled) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
        border = BorderStroke(
            width = if (summary.isHitTarget) 1.5.dp else 1.dp,
            color = if (summary.isHitTarget) UoDealTeal else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row: Route badge + Trip Type + Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = routeBadgeText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (route.enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (route.tripType != WatchTripType.MULTI_CITY) {
                        val originLabel = resolveAirportOrGroupLabel(route.originIata, airports)
                        val destLabel = resolveAirportOrGroupLabel(route.destinationIata, airports)
                        val arrow = if (route.tripType == WatchTripType.ROUND_TRIP) "⇄" else "→"
                        Text(
                            text = "$originLabel $arrow $destLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Switch(
                    checked = route.enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }

            // Metadata chips: Trip Type, Flight Numbers, Date/Month, Tier, Provider
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BadgePill(
                    text = route.tripType.localizedLabel(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                flightChips.forEach { fn ->
                    BadgePill(
                        text = fn,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                val dateLabel = when {
                    route.tripType == WatchTripType.MULTI_CITY && legs.isNotEmpty() -> {
                        legs.mapNotNull { it.departDateIso.takeIf(String::isNotBlank) }
                            .joinToString(" · ")
                            .ifBlank { stringResource(R.string.watch_card_date_tbd) }
                    }
                    route.isFlexibleDate && !route.flexibleMonthIso.isNullOrBlank() -> {
                        stringResource(R.string.watch_card_flexible_month, route.flexibleMonthIso!!)
                    }
                    route.tripType == WatchTripType.ROUND_TRIP &&
                        !route.departDateIso.isNullOrBlank() &&
                        !route.returnDateIso.isNullOrBlank() -> {
                        stringResource(
                            R.string.watch_card_round_dates,
                            route.departDateIso!!,
                            route.returnDateIso!!,
                        )
                    }
                    !route.departDateIso.isNullOrBlank() -> route.departDateIso!!
                    else -> stringResource(R.string.watch_card_date_tbd)
                }
                BadgePill(
                    text = dateLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BadgePill(
                    text = route.preferredTier.localizedName(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BadgePill(
                    text = providerOption.localizedLabel(),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            // Price summary row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = latestPrimary?.let { primaryCurrency.format(it, decimals = 0) }
                            ?: stringResource(R.string.watch_card_no_price),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.isHitTarget) UoDealTeal else MaterialTheme.colorScheme.primary,
                    )
                    if (latestHkd != null && primaryCurrency != CurrencyCode.HKD) {
                        Text(
                            text = stringResource(
                                R.string.watch_card_hkd_approx,
                                CurrencyCode.HKD.format(latestHkd, decimals = 0),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.watch_card_target_price,
                            primaryCurrency.format(targetPrimary, decimals = 0),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    summary.dropPercentVsAverage?.let { pct ->
                        Text(
                            text = stringResource(R.string.watch_card_avg_diff, -pct),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pct >= 15.0) UoDealTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    summary.historicalLowestHkd?.let { lowHkd ->
                        val lowPrimary = ExchangeRateConverter.convert(
                            amount = lowHkd,
                            from = CurrencyCode.HKD,
                            to = primaryCurrency,
                            rates = rates,
                        )
                        Text(
                            text = stringResource(
                                R.string.watch_card_lowest_ever,
                                primaryCurrency.format(lowPrimary, decimals = 0),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Triggered drop badges
            if (summary.triggeredReasons.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    summary.triggeredReasons.forEach { reason ->
                        val badgeColor = when (reason) {
                            PriceDropReason.HIT_TARGET -> UoDealTeal
                            PriceDropReason.NEW_HISTORICAL_LOW -> UoPurple
                            PriceDropReason.DROP_15_PERCENT_VS_AVG -> UoAlertOrange
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = badgeColor,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TrendingDown,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = reason.localizedLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Price Trend Chart
            if (summary.trendPointsHkd.size >= 2) {
                PriceTrendChart(
                    pointsHkd = summary.trendPointsHkd,
                    targetPriceHkd = targetHkd,
                    primaryCurrency = primaryCurrency,
                    rates = rates,
                )
            }

            // Last checked timestamp
            val lastCheckedText = route.lastCheckedAtEpochMs?.let { ts ->
                val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                stringResource(R.string.watch_card_last_checked, fmt.format(Date(ts)))
            } ?: stringResource(R.string.watch_card_never_checked)
            Text(
                text = lastCheckedText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            // Action buttons
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(
                    onClick = onCheckNow,
                    enabled = !isCheckingThis,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (isCheckingThis) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.watch_card_action_check),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onRecordManual,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PriceCheck,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.watch_card_action_record),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onCompareOta,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.watch_card_action_compare),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onCalcTotal,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Calculate,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.watch_card_action_calc),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PriceTrendChart(
    pointsHkd: List<Pair<Long, Double>>,
    targetPriceHkd: Double,
    primaryCurrency: CurrencyCode,
    rates: Map<CurrencyCode, Double>,
    modifier: Modifier = Modifier,
) {
    if (pointsHkd.size < 2) return

    val valuesPrimary = remember(pointsHkd, primaryCurrency, rates) {
        pointsHkd.map { (_, priceHkd) ->
            ExchangeRateConverter.convert(
                amount = priceHkd,
                from = CurrencyCode.HKD,
                to = primaryCurrency,
                rates = rates,
            )
        }
    }
    val targetPrimary = remember(targetPriceHkd, primaryCurrency, rates) {
        ExchangeRateConverter.convert(
            amount = targetPriceHkd,
            from = CurrencyCode.HKD,
            to = primaryCurrency,
            rates = rates,
        )
    }

    val minVal = valuesPrimary.minOrNull() ?: 0.0
    val maxVal = valuesPrimary.maxOrNull() ?: 0.0
    val lowestIndex = valuesPrimary.indices.minByOrNull { valuesPrimary[it] } ?: 0

    val chartMin = minOf(minVal, targetPrimary) * 0.95
    val chartMax = maxOf(maxVal, targetPrimary) * 1.05
    val range = (chartMax - chartMin).coerceAtLeast(1.0)

    val lineColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.watch_card_chart_title, pointsHkd.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.watch_card_chart_target_legend,
                        primaryCurrency.format(targetPrimary, decimals = 0),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = UoDealTeal,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .height(86.dp)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = primaryCurrency.format(maxVal, decimals = 0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = primaryCurrency.format(minVal, decimals = 0),
                        style = MaterialTheme.typography.labelSmall,
                        color = UoDealTeal,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(86.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val padY = 6.dp.toPx()
                    val usableH = (h - padY * 2).coerceAtLeast(1f)

                    fun yFor(value: Double): Float {
                        val ratio = ((value - chartMin) / range).toFloat().coerceIn(0f, 1f)
                        return padY + usableH * (1f - ratio)
                    }

                    // Dashed target price line
                    val targetY = yFor(targetPrimary)
                    drawLine(
                        color = UoDealTeal.copy(alpha = 0.75f),
                        start = Offset(0f, targetY),
                        end = Offset(w, targetY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    )

                    val stepX = if (valuesPrimary.size > 1) w / (valuesPrimary.size - 1) else w
                    val pts = valuesPrimary.mapIndexed { idx, v ->
                        Offset(x = idx * stepX, y = yFor(v))
                    }

                    // Smooth cubic Bezier path
                    val strokePath = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (i in 0 until pts.size - 1) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(pts.last().x, h)
                        lineTo(pts.first().x, h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.24f),
                                lineColor.copy(alpha = 0.02f),
                            ),
                        ),
                    )

                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )

                    // Highlight lowest point
                    val lowPt = pts[lowestIndex]
                    drawCircle(
                        color = surfaceColor,
                        radius = 5.5.dp.toPx(),
                        center = lowPt,
                    )
                    drawCircle(
                        color = UoDealTeal,
                        radius = 4.dp.toPx(),
                        center = lowPt,
                    )
                }
            }
        }
    }
}

private data class MultiCityLegDraft(
    val originIata: String,
    val destinationIata: String,
    val departDateIso: String,
    val preferredFlightNumber: String,
)

private sealed interface SheetAirportTarget {
    data object SingleOrigin : SheetAirportTarget
    data object SingleDestination : SheetAirportTarget
    data class MultiCityOrigin(val index: Int) : SheetAirportTarget
    data class MultiCityDestination(val index: Int) : SheetAirportTarget
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditWatchedRouteSheet(
    initialRoute: WatchedRouteEntity?,
    airports: List<AirportEntity>,
    defaultCurrency: CurrencyCode,
    onSave: (WatchedRouteEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = initialRoute != null

    var tripType by rememberSaveable {
        mutableStateOf(initialRoute?.tripType ?: WatchTripType.ROUND_TRIP)
    }
    var originIata by rememberSaveable {
        mutableStateOf(initialRoute?.originIata ?: "HKG")
    }
    var destinationIata by rememberSaveable {
        mutableStateOf(initialRoute?.destinationIata ?: AirportGroupCatalog.CODE_TOKYO_ALL)
    }
    var isFlexibleDate by rememberSaveable {
        mutableStateOf(initialRoute?.isFlexibleDate ?: false)
    }
    var departDateIso by rememberSaveable {
        mutableStateOf(initialRoute?.departDateIso ?: "")
    }
    var returnDateIso by rememberSaveable {
        mutableStateOf(initialRoute?.returnDateIso ?: "")
    }
    var flexibleMonthIso by rememberSaveable {
        mutableStateOf(initialRoute?.flexibleMonthIso ?: "")
    }
    var outboundFlightNumber by rememberSaveable {
        mutableStateOf(initialRoute?.outboundFlightNumber ?: "")
    }
    var returnFlightNumber by rememberSaveable {
        mutableStateOf(initialRoute?.returnFlightNumber ?: "")
    }

    val initialLegs = remember(initialRoute) {
        val parsed = FarePriceAnalyzer.parseLegs(initialRoute?.legsJson)
        if (parsed.size >= 2) {
            parsed.map {
                MultiCityLegDraft(
                    originIata = it.originIata,
                    destinationIata = it.destinationIata,
                    departDateIso = it.departDateIso,
                    preferredFlightNumber = it.preferredFlightNumber ?: "",
                )
            }
        } else {
            listOf(
                MultiCityLegDraft("HKG", "NRT", "", ""),
                MultiCityLegDraft("KIX", "HKG", "", ""),
            )
        }
    }
    val legs = remember { mutableStateListOf<MultiCityLegDraft>().apply { addAll(initialLegs) } }

    var targetPriceInput by rememberSaveable {
        mutableStateOf(
            initialRoute?.let {
                if (it.targetPriceMinor % 100L == 0L) {
                    (it.targetPriceMinor / 100L).toString()
                } else {
                    it.targetPriceMajor.toString()
                }
            } ?: "1200",
        )
    }
    var currencyCode by rememberSaveable {
        mutableStateOf(initialRoute?.currencyCode ?: defaultCurrency)
    }
    var preferredTier by rememberSaveable {
        mutableStateOf(initialRoute?.preferredTier ?: UoFareTier.ULTRA_LITE)
    }
    var providerOption by rememberSaveable {
        mutableStateOf(
            FareProviderOption.entries.firstOrNull {
                it.code.equals(initialRoute?.providerPreference, ignoreCase = true)
            } ?: FareProviderOption.AUTO,
        )
    }
    var errorResId by remember { mutableStateOf<Int?>(null) }
    var airportTarget by remember { mutableStateOf<SheetAirportTarget?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(
                    if (isEditing) R.string.watch_sheet_edit_title else R.string.watch_sheet_add_title,
                ),
                style = MaterialTheme.typography.titleLarge,
            )

            // Trip type
            Text(
                text = stringResource(R.string.watch_sheet_trip_type),
                style = MaterialTheme.typography.labelLarge,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val entries = WatchTripType.entries
                entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = tripType == type,
                        onClick = {
                            tripType = type
                            errorResId = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = entries.size),
                    ) {
                        Text(type.localizedLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (tripType != WatchTripType.MULTI_CITY) {
                // Single / Round-trip airport selectors
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AirportSelectTile(
                        label = stringResource(R.string.tracker_origin),
                        code = originIata,
                        airports = airports,
                        onClick = { airportTarget = SheetAirportTarget.SingleOrigin },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val tmp = originIata
                            originIata = destinationIata
                            destinationIata = tmp
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = stringResource(R.string.tracker_swap_route_cd),
                        )
                    }
                    AirportSelectTile(
                        label = stringResource(R.string.tracker_destination),
                        code = destinationIata,
                        airports = airports,
                        onClick = { airportTarget = SheetAirportTarget.SingleDestination },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Fixed date vs Flexible month
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isFlexibleDate,
                        onClick = { isFlexibleDate = false },
                        label = { Text(stringResource(R.string.watch_sheet_date_mode_fixed)) },
                    )
                    FilterChip(
                        selected = isFlexibleDate,
                        onClick = { isFlexibleDate = true },
                        label = { Text(stringResource(R.string.watch_sheet_date_mode_flex)) },
                    )
                }

                if (isFlexibleDate) {
                    OutlinedTextField(
                        value = flexibleMonthIso,
                        onValueChange = { flexibleMonthIso = it.take(7) },
                        label = { Text(stringResource(R.string.watch_sheet_flex_month)) },
                        placeholder = { Text("2026-07") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = departDateIso,
                            onValueChange = { departDateIso = it.take(10) },
                            label = { Text(stringResource(R.string.watch_sheet_depart_date)) },
                            placeholder = { Text("2026-07-15") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (tripType == WatchTripType.ROUND_TRIP) {
                            OutlinedTextField(
                                value = returnDateIso,
                                onValueChange = { returnDateIso = it.take(10) },
                                label = { Text(stringResource(R.string.watch_sheet_return_date)) },
                                placeholder = { Text("2026-07-20") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.watch_sheet_flight_numbers_optional),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = outboundFlightNumber,
                        onValueChange = { outboundFlightNumber = it.uppercase(Locale.US).take(10) },
                        label = { Text(stringResource(R.string.watch_sheet_outbound_flight)) },
                        placeholder = { Text(stringResource(R.string.watch_sheet_flight_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (tripType == WatchTripType.ROUND_TRIP) {
                        OutlinedTextField(
                            value = returnFlightNumber,
                            onValueChange = { returnFlightNumber = it.uppercase(Locale.US).take(10) },
                            label = { Text(stringResource(R.string.watch_sheet_return_flight)) },
                            placeholder = { Text(stringResource(R.string.watch_sheet_flight_placeholder)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                // Multi-City dynamic 2-4 legs editor
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.watch_sheet_legs_header, legs.size),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (legs.size < 4) {
                        TextButton(
                            onClick = {
                                val prevDest = legs.lastOrNull()?.destinationIata ?: "NRT"
                                legs.add(MultiCityLegDraft(prevDest, "HKG", "", ""))
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.watch_sheet_add_leg))
                        }
                    }
                }

                legs.forEachIndexed { index, leg ->
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.watch_sheet_leg_title, index + 1),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (legs.size > 2) {
                                    IconButton(
                                        onClick = { legs.removeAt(index) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.watch_sheet_remove_leg_cd),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AirportSelectTile(
                                    label = stringResource(R.string.tracker_origin),
                                    code = leg.originIata,
                                    airports = airports,
                                    onClick = { airportTarget = SheetAirportTarget.MultiCityOrigin(index) },
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Filled.FlightTakeoff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                AirportSelectTile(
                                    label = stringResource(R.string.tracker_destination),
                                    code = leg.destinationIata,
                                    airports = airports,
                                    onClick = { airportTarget = SheetAirportTarget.MultiCityDestination(index) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = leg.departDateIso,
                                    onValueChange = { updated ->
                                        legs[index] = leg.copy(departDateIso = updated.take(10))
                                    },
                                    label = { Text(stringResource(R.string.watch_sheet_leg_date)) },
                                    placeholder = { Text("2026-07-15") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = leg.preferredFlightNumber,
                                    onValueChange = { updated ->
                                        legs[index] = leg.copy(
                                            preferredFlightNumber = updated.uppercase(Locale.US).take(10),
                                        )
                                    },
                                    label = { Text(stringResource(R.string.watch_sheet_leg_flight)) },
                                    placeholder = { Text(stringResource(R.string.watch_sheet_flight_placeholder)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Target price & currency
            OutlinedTextField(
                value = targetPriceInput,
                onValueChange = { targetPriceInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9) },
                label = { Text(stringResource(R.string.watch_sheet_target_price, currencyCode.name)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = stringResource(R.string.watch_sheet_target_currency),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CurrencyCode.entries.forEach { code ->
                    FilterChip(
                        selected = currencyCode == code,
                        onClick = { currencyCode = code },
                        label = { Text("${code.symbol} ${code.name}") },
                    )
                }
            }

            Text(
                text = stringResource(R.string.watch_sheet_preferred_tier),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                UoFareTier.entries.forEach { tier ->
                    FilterChip(
                        selected = preferredTier == tier,
                        onClick = { preferredTier = tier },
                        label = { Text(tier.localizedName()) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.watch_sheet_provider),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FareProviderOption.entries.forEach { opt ->
                    FilterChip(
                        selected = providerOption == opt,
                        onClick = { providerOption = opt },
                        label = { Text(opt.localizedLabel()) },
                    )
                }
            }

            errorResId?.let { resId ->
                Text(
                    text = stringResource(resId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val targetMajor = targetPriceInput.toDoubleOrNull()
                    if (targetMajor == null || !targetMajor.isFinite() || targetMajor <= 0.0) {
                        errorResId = R.string.watch_sheet_err_target_price
                        return@Button
                    }
                    val targetMinor = (targetMajor * 100.0).roundToLong()

                    if (tripType == WatchTripType.MULTI_CITY) {
                        if (legs.size < 2) {
                            errorResId = R.string.watch_sheet_err_legs_count
                            return@Button
                        }
                        if (legs.any { it.originIata.equals(it.destinationIata, ignoreCase = true) }) {
                            errorResId = R.string.watch_sheet_err_same_airport
                            return@Button
                        }
                        if (legs.any { it.departDateIso.isNotBlank() && !DATE_ISO_REGEX.matches(it.departDateIso.trim()) }) {
                            errorResId = R.string.watch_sheet_err_date_format
                            return@Button
                        }
                        val encodedLegs = FarePriceAnalyzer.encodeLegs(
                            legs.map {
                                WatchedRouteLeg(
                                    originIata = it.originIata.trim().uppercase(Locale.US),
                                    destinationIata = it.destinationIata.trim().uppercase(Locale.US),
                                    departDateIso = it.departDateIso.trim(),
                                    preferredFlightNumber = FarePriceAnalyzer.normalizeFlightNumber(it.preferredFlightNumber),
                                )
                            },
                        )
                        val firstLeg = legs.first()
                        val lastLeg = legs.last()
                        val saved = (initialRoute ?: WatchedRouteEntity(
                            originIata = firstLeg.originIata,
                            destinationIata = lastLeg.destinationIata,
                            targetPriceMinor = targetMinor,
                        )).copy(
                            originIata = firstLeg.originIata,
                            destinationIata = firstLeg.destinationIata,
                            isRoundTrip = false,
                            tripType = WatchTripType.MULTI_CITY,
                            isFlexibleDate = false,
                            departDateIso = firstLeg.departDateIso.trim().takeIf { it.isNotEmpty() },
                            returnDateIso = lastLeg.departDateIso.trim().takeIf { it.isNotEmpty() },
                            flexibleMonthIso = null,
                            outboundFlightNumber = FarePriceAnalyzer.normalizeFlightNumber(firstLeg.preferredFlightNumber),
                            returnFlightNumber = null,
                            legsJson = encodedLegs,
                            targetPriceMinor = targetMinor,
                            currencyCode = currencyCode,
                            preferredTier = preferredTier,
                            providerPreference = providerOption.code,
                        )
                        onSave(saved)
                    } else {
                        if (originIata.equals(destinationIata, ignoreCase = true)) {
                            errorResId = R.string.watch_sheet_err_same_airport
                            return@Button
                        }
                        val cleanDepart = departDateIso.trim()
                        val cleanReturn = returnDateIso.trim()
                        val cleanMonth = flexibleMonthIso.trim()

                        if (isFlexibleDate) {
                            if (cleanMonth.isNotEmpty() && !MONTH_ISO_REGEX.matches(cleanMonth)) {
                                errorResId = R.string.watch_sheet_err_month_format
                                return@Button
                            }
                        } else {
                            if (cleanDepart.isNotEmpty() && !DATE_ISO_REGEX.matches(cleanDepart)) {
                                errorResId = R.string.watch_sheet_err_date_format
                                return@Button
                            }
                            if (tripType == WatchTripType.ROUND_TRIP &&
                                cleanReturn.isNotEmpty() &&
                                !DATE_ISO_REGEX.matches(cleanReturn)
                            ) {
                                errorResId = R.string.watch_sheet_err_date_format
                                return@Button
                            }
                        }

                        val saved = (initialRoute ?: WatchedRouteEntity(
                            originIata = originIata,
                            destinationIata = destinationIata,
                            targetPriceMinor = targetMinor,
                        )).copy(
                            originIata = originIata,
                            destinationIata = destinationIata,
                            isRoundTrip = tripType == WatchTripType.ROUND_TRIP,
                            tripType = tripType,
                            isFlexibleDate = isFlexibleDate,
                            departDateIso = if (isFlexibleDate) null else cleanDepart.takeIf { it.isNotEmpty() },
                            returnDateIso = if (!isFlexibleDate && tripType == WatchTripType.ROUND_TRIP) {
                                cleanReturn.takeIf { it.isNotEmpty() }
                            } else {
                                null
                            },
                            flexibleMonthIso = if (isFlexibleDate) cleanMonth.takeIf { it.isNotEmpty() } else null,
                            outboundFlightNumber = FarePriceAnalyzer.normalizeFlightNumber(outboundFlightNumber),
                            returnFlightNumber = if (tripType == WatchTripType.ROUND_TRIP) {
                                FarePriceAnalyzer.normalizeFlightNumber(returnFlightNumber)
                            } else {
                                null
                            },
                            legsJson = null,
                            targetPriceMinor = targetMinor,
                            currencyCode = currencyCode,
                            preferredTier = preferredTier,
                            providerPreference = providerOption.code,
                        )
                        onSave(saved)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }

    val activeTarget = airportTarget
    if (activeTarget != null) {
        val isOrigin = activeTarget is SheetAirportTarget.SingleOrigin ||
            activeTarget is SheetAirportTarget.MultiCityOrigin
        val currentCode = when (activeTarget) {
            SheetAirportTarget.SingleOrigin -> originIata
            SheetAirportTarget.SingleDestination -> destinationIata
            is SheetAirportTarget.MultiCityOrigin -> legs.getOrNull(activeTarget.index)?.originIata ?: "HKG"
            is SheetAirportTarget.MultiCityDestination -> legs.getOrNull(activeTarget.index)?.destinationIata ?: "NRT"
        }
        AirportPickerBottomSheet(
            title = stringResource(if (isOrigin) R.string.tracker_pick_origin else R.string.tracker_pick_dest),
            airports = airports,
            selectedIata = currentCode,
            includeAirportGroups = true,
            onSelect = { selectedCode ->
                when (activeTarget) {
                    SheetAirportTarget.SingleOrigin -> originIata = selectedCode
                    SheetAirportTarget.SingleDestination -> destinationIata = selectedCode
                    is SheetAirportTarget.MultiCityOrigin -> {
                        legs.getOrNull(activeTarget.index)?.let {
                            legs[activeTarget.index] = it.copy(originIata = selectedCode)
                        }
                    }
                    is SheetAirportTarget.MultiCityDestination -> {
                        legs.getOrNull(activeTarget.index)?.let {
                            legs[activeTarget.index] = it.copy(destinationIata = selectedCode)
                        }
                    }
                }
                airportTarget = null
            },
            onDismiss = { airportTarget = null },
        )
    }
}

@Composable
private fun AirportSelectTile(
    label: String,
    code: String,
    airports: List<AirportEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = AirportGroupCatalog.displayCode(code),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = resolveAirportOrGroupLabel(code, airports),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordManualPriceDialog(
    route: WatchedRouteEntity,
    defaultCurrency: CurrencyCode,
    onSave: (
        priceMajor: Double,
        currency: CurrencyCode,
        platform: OtaPlatform,
        fareTier: UoFareTier,
        flightNumber: String?,
        note: String?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var priceInput by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf(defaultCurrency) }
    var platform by rememberSaveable { mutableStateOf(OtaPlatform.CTRIP) }
    var fareTier by rememberSaveable { mutableStateOf(route.preferredTier) }
    var flightNumber by rememberSaveable { mutableStateOf(route.outboundFlightNumber ?: "") }
    var note by rememberSaveable { mutableStateOf("") }
    var showInvalidError by remember { mutableStateOf(false) }

    val platformChoices = remember {
        listOf(
            OtaPlatform.HK_EXPRESS,
            OtaPlatform.CTRIP,
            OtaPlatform.FLIGGY,
            OtaPlatform.QUNAR,
            OtaPlatform.GOOGLE_FLIGHTS,
            OtaPlatform.OTHER,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.watch_record_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = {
                        priceInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9)
                        showInvalidError = false
                    },
                    label = { Text(stringResource(R.string.watch_record_price_label, currency.name)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = showInvalidError,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showInvalidError) {
                    Text(
                        text = stringResource(R.string.watch_msg_invalid_price),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Text(
                    text = stringResource(R.string.watch_record_currency),
                    style = MaterialTheme.typography.labelMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyCode.entries.forEach { code ->
                        FilterChip(
                            selected = currency == code,
                            onClick = { currency = code },
                            label = { Text(code.name) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.watch_record_platform),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    platformChoices.forEach { opt ->
                        FilterChip(
                            selected = platform == opt,
                            onClick = { platform = opt },
                            label = { Text(opt.localizedLabel()) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.watch_record_tier),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    UoFareTier.entries.forEach { tier ->
                        FilterChip(
                            selected = fareTier == tier,
                            onClick = { fareTier = tier },
                            label = { Text(tier.localizedName()) },
                        )
                    }
                }

                OutlinedTextField(
                    value = flightNumber,
                    onValueChange = { flightNumber = it.uppercase(Locale.US).take(10) },
                    label = { Text(stringResource(R.string.watch_record_flight_no)) },
                    placeholder = { Text(stringResource(R.string.watch_sheet_flight_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(80) },
                    label = { Text(stringResource(R.string.watch_record_note)) },
                    placeholder = { Text(stringResource(R.string.watch_record_note_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val price = priceInput.toDoubleOrNull()
                    if (price == null || !price.isFinite() || price <= 0.0) {
                        showInvalidError = true
                    } else {
                        onSave(
                            price,
                            currency,
                            platform,
                            fareTier,
                            flightNumber.takeIf { it.isNotBlank() },
                            note.takeIf { it.isNotBlank() },
                        )
                    }
                },
            ) {
                Text(stringResource(R.string.watch_record_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtaCompareBottomSheet(
    route: WatchedRouteEntity,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val links = remember(route) { OtaDeepLinkBuilder.buildLinksForRoute(route) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.watch_ota_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.watch_ota_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            links.forEach { item ->
                Surface(
                    onClick = { onOpenUrl(item.url) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.platform.localizedLabel(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = item.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { onOpenUrl(item.url) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.watch_ota_open_btn))
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
