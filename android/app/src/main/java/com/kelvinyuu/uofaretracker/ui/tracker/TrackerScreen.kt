package com.kelvinyuu.uofaretracker.ui.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccCostBreakdown
import com.kelvinyuu.uofaretracker.core.domain.calculator.TierCostComparison
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.ui.theme.UoAlertOrange
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import com.kelvinyuu.uofaretracker.ui.theme.UoPurpleDark
import com.kelvinyuu.uofaretracker.ui.theme.UoWarningAmber
import java.util.Locale
import kotlin.math.abs

private const val HK_EXPRESS_OFFICIAL_CN_URL = "https://www.hkexpress.com/zh-cn"

private enum class AirportPickerTarget {
    ORIGIN,
    DESTINATION,
}

@Composable
fun TrackerRoute(
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrackerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    TrackerScreen(
        uiState = uiState,
        onOpenUrl = onOpenUrl,
        onSelectOrigin = viewModel::selectOrigin,
        onSelectDestination = viewModel::selectDestination,
        onSwapRoute = viewModel::swapRoute,
        onSetRoundTrip = viewModel::setRoundTrip,
        onBaseFareChange = viewModel::updateBaseFareInput,
        onSelectInputCurrency = viewModel::selectInputCurrency,
        onSelectPrimaryCurrency = viewModel::setPrimaryCurrency,
        onSelectTier = viewModel::selectTier,
        onApplyComparisonTier = viewModel::applyComparisonTier,
        onSelectExtraBagKg = viewModel::selectExtraCheckedBagKg,
        onSetIncludeSeat = viewModel::setIncludeSeatSelection,
        onToggleFeeEditor = viewModel::toggleFeeEditorExpanded,
        onHkDepTaxChange = viewModel::updateHkDepartureTaxInput,
        onHkSecFeeChange = viewModel::updateHkSecurityFeeInput,
        onDestTaxChange = viewModel::updateDestinationTaxInput,
        onExtraBag20Change = viewModel::updateExtraBag20KgInput,
        onExtraBag32Change = viewModel::updateExtraBag32KgInput,
        onSeatFeeChange = viewModel::updateSeatFeeInput,
        onLiteUpgradeChange = viewModel::updateLiteUpgradeInput,
        onEssentialUpgradeChange = viewModel::updateEssentialUpgradeInput,
        onMaxUpgradeChange = viewModel::updateMaxUpgradeInput,
        onResetFeePresets = viewModel::resetFeePresetsToDefaults,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackerScreen(
    uiState: TrackerUiState,
    onOpenUrl: (String) -> Unit,
    onSelectOrigin: (String) -> Unit,
    onSelectDestination: (String) -> Unit,
    onSwapRoute: () -> Unit,
    onSetRoundTrip: (Boolean) -> Unit,
    onBaseFareChange: (String) -> Unit,
    onSelectInputCurrency: (CurrencyCode) -> Unit,
    onSelectPrimaryCurrency: (CurrencyCode) -> Unit,
    onSelectTier: (UoFareTier) -> Unit,
    onApplyComparisonTier: (TierCostComparison) -> Unit,
    onSelectExtraBagKg: (Int) -> Unit,
    onSetIncludeSeat: (Boolean) -> Unit,
    onToggleFeeEditor: () -> Unit,
    onHkDepTaxChange: (String) -> Unit,
    onHkSecFeeChange: (String) -> Unit,
    onDestTaxChange: (String) -> Unit,
    onExtraBag20Change: (String) -> Unit,
    onExtraBag32Change: (String) -> Unit,
    onSeatFeeChange: (String) -> Unit,
    onLiteUpgradeChange: (String) -> Unit,
    onEssentialUpgradeChange: (String) -> Unit,
    onMaxUpgradeChange: (String) -> Unit,
    onResetFeePresets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerTarget by remember { mutableStateOf<AirportPickerTarget?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "航线追踪 · 真实总价计算",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "香港快运 (UO) 含税与行李四档横评",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    PrimaryCurrencyQuickPill(
                        selected = uiState.primaryCurrency,
                        onCycle = {
                            val entries = CurrencyCode.entries
                            val next = entries[(entries.indexOf(uiState.primaryCurrency) + 1) % entries.size]
                            onSelectPrimaryCurrency(next)
                        },
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "hero_result") {
                LiveResultHeroCard(
                    uiState = uiState,
                    onOpenOfficial = { onOpenUrl(HK_EXPRESS_OFFICIAL_CN_URL) },
                )
            }

            item(key = "route_selector") {
                RouteAndTripCard(
                    uiState = uiState,
                    onPickOrigin = { pickerTarget = AirportPickerTarget.ORIGIN },
                    onPickDestination = { pickerTarget = AirportPickerTarget.DESTINATION },
                    onSwapRoute = onSwapRoute,
                    onSelectQuickDestination = onSelectDestination,
                    onSetRoundTrip = onSetRoundTrip,
                )
            }

            item(key = "fare_and_tier") {
                FareAndTierCard(
                    uiState = uiState,
                    onBaseFareChange = onBaseFareChange,
                    onSelectInputCurrency = onSelectInputCurrency,
                    onSelectTier = onSelectTier,
                    onSelectExtraBagKg = onSelectExtraBagKg,
                    onSetIncludeSeat = onSetIncludeSeat,
                )
            }

            item(key = "fee_tuner") {
                ExpandableFeeTunerCard(
                    uiState = uiState,
                    onToggleExpanded = onToggleFeeEditor,
                    onHkDepTaxChange = onHkDepTaxChange,
                    onHkSecFeeChange = onHkSecFeeChange,
                    onDestTaxChange = onDestTaxChange,
                    onExtraBag20Change = onExtraBag20Change,
                    onExtraBag32Change = onExtraBag32Change,
                    onSeatFeeChange = onSeatFeeChange,
                    onLiteUpgradeChange = onLiteUpgradeChange,
                    onEssentialUpgradeChange = onEssentialUpgradeChange,
                    onMaxUpgradeChange = onMaxUpgradeChange,
                    onResetDefaults = onResetFeePresets,
                )
            }

            item(key = "tier_comparison") {
                FourTierComparisonCard(
                    breakdown = uiState.breakdown,
                    primaryCurrency = uiState.primaryCurrency,
                    effectiveCheckedBagKg = uiState.effectiveCheckedBagKg,
                    includeSeatSelection = uiState.includeSeatSelection,
                    rates = uiState.ratesSnapshot.ratesPerHkd,
                    onApplyComparisonTier = onApplyComparisonTier,
                )
            }

            item(key = "m2_preview") {
                Milestone2RoadmapCard()
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val activePicker = pickerTarget
    if (activePicker != null) {
        AirportPickerBottomSheet(
            title = if (activePicker == AirportPickerTarget.ORIGIN) "选择出发机场" else "选择目的地机场",
            airports = uiState.airports,
            selectedIata = if (activePicker == AirportPickerTarget.ORIGIN) {
                uiState.originIata
            } else {
                uiState.destinationIata
            },
            onSelect = { iata ->
                if (activePicker == AirportPickerTarget.ORIGIN) {
                    onSelectOrigin(iata)
                } else {
                    onSelectDestination(iata)
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
        )
    }
}

@Composable
private fun PrimaryCurrencyQuickPill(
    selected: CurrencyCode,
    onCycle: () -> Unit,
) {
    Surface(
        onClick = onCycle,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${selected.symbol} ${selected.name}",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = "切换",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun LiveResultHeroCard(
    uiState: TrackerUiState,
    onOpenOfficial: () -> Unit,
) {
    val breakdown = uiState.breakdown
    val primary = uiState.primaryCurrency
    val secondaryCurrencies = CurrencyCode.entries.filter { it != primary }
    val routeArrow = if (uiState.isRoundTrip) "⇄" else "→"
    val originLabel = uiState.originAirport?.nameZhHans ?: uiState.originIata
    val destLabel = uiState.destinationAirport?.nameZhHans ?: uiState.destinationIata
    val tripLabel = if (uiState.isRoundTrip) "往返 2 段" else "单程 1 段"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(UoPurple, UoPurpleDark),
                    ),
                )
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "${uiState.originIata} $routeArrow ${uiState.destinationIata} · $tripLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = UoDealTeal.copy(alpha = 0.25f),
                ) {
                    Text(
                        text = "${uiState.selectedTier.displayNameZh} ${uiState.selectedTier.displayNameEn}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "$originLabel $routeArrow $destLabel · 预估含税总价",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = breakdown.grandTotal.format(primary, decimals = 0),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                )
                Text(
                    text = "折合 ${breakdown.perSegmentAverage.format(primary, decimals = 0)} / 段",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Side-by-side secondary currency equivalents
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                secondaryCurrencies.forEach { currency ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "折合 ${currency.displayNameZhHans} (${currency.name})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                            )
                            Text(
                                text = breakdown.grandTotal.format(currency, decimals = 0),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Itemized breakdown surface
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.12f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "费用明细",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    breakdown.lineItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = item.labelZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.weight(1f),
                            )
                            val primaryText = item.amount.format(primary, decimals = 0)
                            val hkdHint = if (primary != CurrencyCode.HKD) {
                                " (${item.amount.format(CurrencyCode.HKD, decimals = 0)})"
                            } else {
                                ""
                            }
                            Text(
                                text = "$primaryText$hkdHint",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.padding(vertical = 2.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "税费小计",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                        Text(
                            text = breakdown.totalTaxesAndFees.format(primary, decimals = 0),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val cnyRate = uiState.ratesSnapshot.ratesPerHkd[CurrencyCode.CNY]
                ?: ExchangeRateConverter.DEFAULT_CNY_PER_HKD
            val mopRate = uiState.ratesSnapshot.ratesPerHkd[CurrencyCode.MOP]
                ?: ExchangeRateConverter.DEFAULT_MOP_PER_HKD
            val rateMode = if (uiState.ratesSnapshot.isManualOverride) "手动汇率" else uiState.ratesSnapshot.sourceLabel

            Text(
                text = String.format(
                    Locale.US,
                    "参考汇率 (%s)：1 HKD = %.4f CNY · %.4f MOP",
                    rateMode,
                    cnyRate,
                    mopRate,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onOpenOfficial,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = UoPurple,
                ),
            ) {
                Text(
                    text = "去官网查实价",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteAndTripCard(
    uiState: TrackerUiState,
    onPickOrigin: () -> Unit,
    onPickDestination: () -> Unit,
    onSwapRoute: () -> Unit,
    onSelectQuickDestination: (String) -> Unit,
    onSetRoundTrip: (Boolean) -> Unit,
) {
    val quickDestinations = remember {
        listOf(
            "NRT" to "东京成田",
            "KIX" to "大阪关西",
            "ICN" to "首尔仁川",
            "TPE" to "台北桃园",
            "BKK" to "曼谷",
            "DAD" to "岘港",
            "FUK" to "福冈",
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "航线与行程类型",
                    style = MaterialTheme.typography.titleMedium,
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = uiState.isRoundTrip,
                        onClick = { onSetRoundTrip(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text("往返")
                    }
                    SegmentedButton(
                        selected = !uiState.isRoundTrip,
                        onClick = { onSetRoundTrip(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text("单程")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AirportSlotBox(
                    label = "出发地",
                    iata = uiState.originIata,
                    cityName = uiState.originAirport?.nameZhHans ?: "香港",
                    icon = Icons.Filled.FlightTakeoff,
                    onClick = onPickOrigin,
                    modifier = Modifier.weight(1f),
                )

                Surface(
                    onClick = onSwapRoute,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = "互换出发地与目的地",
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp),
                    )
                }

                AirportSlotBox(
                    label = "目的地",
                    iata = uiState.destinationIata,
                    cityName = uiState.destinationAirport?.nameZhHans ?: "选择机场",
                    icon = Icons.Filled.FlightLand,
                    onClick = onPickDestination,
                    modifier = Modifier.weight(1f),
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(quickDestinations, key = { it.first }) { (iata, name) ->
                    val selected = uiState.destinationIata.equals(iata, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectQuickDestination(iata) },
                        label = { Text("$iata $name", style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AirportSlotBox(
    label: String,
    iata: String,
    cityName: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = iata,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = cityName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FareAndTierCard(
    uiState: TrackerUiState,
    onBaseFareChange: (String) -> Unit,
    onSelectInputCurrency: (CurrencyCode) -> Unit,
    onSelectTier: (UoFareTier) -> Unit,
    onSelectExtraBagKg: (Int) -> Unit,
    onSetIncludeSeat: (Boolean) -> Unit,
) {
    val quickBaseFares = remember { listOf("88", "188", "288", "488") }
    val bagOptions = remember { listOf(0, 20, 32) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "裸票价与档位配置",
                style = MaterialTheme.typography.titleMedium,
            )

            // Input currency selector + base fare field
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.baseFareInput,
                    onValueChange = onBaseFareChange,
                    label = { Text("单程裸票价 (${uiState.inputCurrency.name})") },
                    prefix = { Text(uiState.inputCurrency.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    trailingIcon = {
                        if (uiState.baseFareInput.isNotEmpty()) {
                            IconButton(onClick = { onBaseFareChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "清除票价",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyCode.entries.forEach { currency ->
                        FilterChip(
                            selected = uiState.inputCurrency == currency,
                            onClick = { onSelectInputCurrency(currency) },
                            label = { Text(currency.name) },
                        )
                    }
                }
            }

            // Quick flash-sale bare fare presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                quickBaseFares.forEach { amount ->
                    AssistChip(
                        onClick = { onBaseFareChange(amount) },
                        label = {
                            Text(
                                text = "${uiState.inputCurrency.symbol}$amount/段",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "选择香港快运票价档位",
                style = MaterialTheme.typography.titleSmall,
            )

            // 2x2 grid for UO 4 fare tiers
            val tierRows = remember { UoFareTier.entries.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tierRows.forEach { rowTiers ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowTiers.forEach { tier ->
                            FareTierOptionCard(
                                tier = tier,
                                selected = uiState.selectedTier == tier,
                                isCheapest = uiState.breakdown.cheapestTier == tier,
                                onClick = { onSelectTier(tier) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Baggage rule & gate fee warning banner for selected tier
            val isStrictCarryOnTier = !uiState.selectedTier.includesCabinBag
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (isStrictCarryOnTier) {
                    UoWarningAmber.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                },
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = if (isStrictCarryOnTier) {
                            Icons.Filled.WarningAmber
                        } else {
                            Icons.Filled.Luggage
                        },
                        contentDescription = null,
                        tint = if (isStrictCarryOnTier) UoAlertOrange else UoDealTeal,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = uiState.selectedTier.baggageWarningZh,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Extra checked baggage chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "额外加购托运行李（每段）",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "合计托运 ${uiState.effectiveCheckedBagKg} kg",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    bagOptions.forEach { kg ->
                        val selected = uiState.extraCheckedBagKg == kg
                        val label = when (kg) {
                            0 -> "不加购 (0kg)"
                            20 -> "+20kg (HK\$${uiState.extraBag20KgInput.ifBlank { "0" }})"
                            else -> "+32kg (HK\$${uiState.extraBag32KgInput.ifBlank { "0" }})"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectExtraBagKg(kg) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            // Optional seat selection toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.EventSeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "附加标准选座",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (uiState.selectedTier.includesStandardSeat) {
                                "无忧飞 Max 已包含免费标准选座，不会重复计费"
                            } else {
                                "按参考价 HK\$${uiState.seatFeeInput.ifBlank { "0" }}/段 计入总价"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = uiState.includeSeatSelection,
                    onCheckedChange = onSetIncludeSeat,
                )
            }
        }
    }
}

@Composable
private fun FareTierOptionCard(
    tier: UoFareTier,
    selected: Boolean,
    isCheapest: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isCheapest -> UoDealTeal
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tier.displayNameZh,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (isCheapest) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = UoDealTeal,
                    ) {
                        Text(
                            text = "最省",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = tier.displayNameEn,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val perksText = buildString {
                append(if (tier.includesCabinBag) "含登机箱7kg" else "仅随身小包")
                if (tier.checkedBagKg > 0) append(" · ${tier.checkedBagKg}kg托运")
                if (tier.includesStandardSeat) append(" · 含选座")
            }
            Text(
                text = perksText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExpandableFeeTunerCard(
    uiState: TrackerUiState,
    onToggleExpanded: () -> Unit,
    onHkDepTaxChange: (String) -> Unit,
    onHkSecFeeChange: (String) -> Unit,
    onDestTaxChange: (String) -> Unit,
    onExtraBag20Change: (String) -> Unit,
    onExtraBag32Change: (String) -> Unit,
    onSeatFeeChange: (String) -> Unit,
    onLiteUpgradeChange: (String) -> Unit,
    onEssentialUpgradeChange: (String) -> Unit,
    onMaxUpgradeChange: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "税费与加购参考价微调",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "当前税费小计 ${uiState.breakdown.totalTaxesAndFees.format(CurrencyCode.HKD)}（可按实测航线自定义）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    imageVector = if (uiState.isFeeEditorExpanded) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = if (uiState.isFeeEditorExpanded) "收起" else "展开",
                )
            }

            AnimatedVisibility(visible = uiState.isFeeEditorExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "机场税费（全程合计，HKD）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = "香港离境税",
                            value = uiState.hkDepartureTaxInput,
                            onValueChange = onHkDepTaxChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "保安及建设费",
                            value = uiState.hkSecurityAndConstructionFeeInput,
                            onValueChange = onHkSecFeeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "目的地税费",
                            value = uiState.destinationTaxInput,
                            onValueChange = onDestTaxChange,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = "加购附加费（每段，HKD）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = "托运20kg",
                            value = uiState.extraBag20KgInput,
                            onValueChange = onExtraBag20Change,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "托运32kg",
                            value = uiState.extraBag32KgInput,
                            onValueChange = onExtraBag32Change,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "标准选座",
                            value = uiState.seatFeeInput,
                            onValueChange = onSeatFeeChange,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = "票价档位升级差价（相对轻便飞每段，HKD）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = "经济飞",
                            value = uiState.liteUpgradeInput,
                            onValueChange = onLiteUpgradeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "随心飞",
                            value = uiState.essentialUpgradeInput,
                            onValueChange = onEssentialUpgradeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = "无忧飞",
                            value = uiState.maxUpgradeInput,
                            onValueChange = onMaxUpgradeChange,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onResetDefaults) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("恢复默认参考价")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactFeeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun FourTierComparisonCard(
    breakdown: LccCostBreakdown,
    primaryCurrency: CurrencyCode,
    effectiveCheckedBagKg: Int,
    includeSeatSelection: Boolean,
    rates: Map<CurrencyCode, Double>,
    onApplyComparisonTier: (TierCostComparison) -> Unit,
) {
    val cheapestRow = breakdown.tierComparisons.firstOrNull { it.tier == breakdown.cheapestTier }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column {
                Text(
                    text = "4 档票价总价横向对比",
                    style = MaterialTheme.typography.titleMedium,
                )
                val requirementSummary = buildString {
                    append("按同等需求自动比价：")
                    append(if (effectiveCheckedBagKg > 0) "${effectiveCheckedBagKg}kg 托运" else "无托运")
                    if (includeSeatSelection) append(" + 标准选座")
                    append("（点击任意行快速切换）")
                }
                Text(
                    text = requirementSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (cheapestRow != null && cheapestRow.tier != breakdown.selectedTier && cheapestRow.deltaVsSelectedHkd < -0.5) {
                val savingsInPrimary = ExchangeRateConverter.convert(
                    amount = abs(cheapestRow.deltaVsSelectedHkd),
                    from = CurrencyCode.HKD,
                    to = primaryCurrency,
                    rates = rates,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = UoDealTeal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, UoDealTeal.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "改选「${cheapestRow.tier.displayNameZh}」比当前更省 ${primaryCurrency.format(savingsInPrimary)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = UoDealTeal,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onApplyComparisonTier(cheapestRow) }) {
                            Text("一键切换")
                        }
                    }
                }
            }

            // Table header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "票价档位 / 含配额",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "含税总价 / 差价",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                breakdown.tierComparisons.forEach { comparison ->
                    val isSelected = comparison.tier == breakdown.selectedTier
                    val isCheapest = comparison.tier == breakdown.cheapestTier
                    val deltaPrimary = ExchangeRateConverter.convert(
                        amount = comparison.deltaVsSelectedHkd,
                        from = CurrencyCode.HKD,
                        to = primaryCurrency,
                        rates = rates,
                    )

                    Surface(
                        onClick = { onApplyComparisonTier(comparison) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isSelected || isCheapest) 1.5.dp else 1.dp,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isCheapest -> UoDealTeal
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "${comparison.tier.displayNameZh} ${comparison.tier.displayNameEn}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (isCheapest) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = UoDealTeal,
                                        ) {
                                            Text(
                                                text = "最省推荐",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }

                                val details = buildString {
                                    append(if (comparison.includesCabinBag) "含登机箱" else "仅随身包")
                                    append(" · 含${comparison.checkedBagKg}kg托运")
                                    if (comparison.extraCheckedBagNeededKg > 0) {
                                        append(" (+需购${comparison.extraCheckedBagNeededKg}kg)")
                                    }
                                    if (comparison.includesStandardSeat) {
                                        append(" · 免费选座")
                                    }
                                }
                                Text(
                                    text = details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = comparison.total.format(primaryCurrency, decimals = 0),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val deltaText = when {
                                    isSelected -> "当前方案"
                                    deltaPrimary < -0.5 -> "省 ${primaryCurrency.format(abs(deltaPrimary))}"
                                    deltaPrimary > 0.5 -> "+${primaryCurrency.format(deltaPrimary)}"
                                    else -> "同价"
                                }
                                val deltaColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    deltaPrimary < -0.5 -> UoDealTeal
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = deltaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = deltaColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Milestone2RoadmapCard() {
    val upcomingSources = remember {
        listOf(
            "SerpApi Google Flights (250次/月免费)",
            "SearchApi.io (100次/月 + 价格日历)",
            "Travelpayouts (免费月历低价)",
            "自定义 HTTP JSON 源",
            "降价 ≥15% / 历史新低推送",
        )
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoGraph,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "多源航线价格自动追踪",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = "Milestone 2 即将上线",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Text(
                text = "即将支持为指定香港快运航线（固定日期或灵活出行窗口）定时拉取实价、绘制历史价格走势曲线，并在跌破目标价、低于均价 ≥15% 或创历史新低时第一时间高优推送。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                upcomingSources.forEach { badge ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Text(
                text = "提示：你现在即可前往「采集与设置」提前使用本机 AES-GCM 加密保存各比价接口 API Key。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AirportPickerBottomSheet(
    title: String,
    airports: List<AirportEntity>,
    selectedIata: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedRegion by rememberSaveable { mutableStateOf("ALL") }

    val regionLabels = remember {
        listOf(
            "ALL" to "全部",
            "HK" to "香港",
            "JP" to "日本",
            "KR" to "韩国",
            "TW" to "台湾",
            "SEA" to "东南亚",
            "CN" to "内地",
        )
    }

    val filteredAirports = remember(airports, searchQuery, selectedRegion) {
        val query = searchQuery.trim()
        airports.filter { airport ->
            val matchesRegion = selectedRegion == "ALL" ||
                airport.region.equals(selectedRegion, ignoreCase = true)
            val matchesQuery = query.isEmpty() ||
                airport.iata.contains(query, ignoreCase = true) ||
                airport.nameZhHans.contains(query, ignoreCase = true) ||
                airport.nameZhHant.contains(query, ignoreCase = true) ||
                airport.nameEn.contains(query, ignoreCase = true)
            matchesRegion && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索机场三字码或城市名（如 NRT / 东京）") },
                leadingIcon = {
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "清除搜索")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(regionLabels, key = { it.first }) { (code, label) ->
                    FilterChip(
                        selected = selectedRegion == code,
                        onClick = { selectedRegion = code },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filteredAirports, key = { it.iata }) { airport ->
                    val isSelected = airport.iata.equals(selectedIata, ignoreCase = true)
                    Surface(
                        onClick = { onSelect(airport.iata) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = airport.iata,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = airport.nameZhHans,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(airport.nameEn)
                                        if (!airport.supportsOnlineCheckIn) {
                                            append(" · 不支持网上值机")
                                        }
                                        if (airport.departureTerminalHint.isNotBlank()) {
                                            append(" · ${airport.departureTerminalHint}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "已选择",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
