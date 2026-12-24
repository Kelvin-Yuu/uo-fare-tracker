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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccCostBreakdown
import com.kelvinyuu.uofaretracker.core.domain.calculator.TierCostComparison
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.data.repository.WatchedRouteWithSnapshots
import com.kelvinyuu.uofaretracker.ui.common.currentAppLocale
import com.kelvinyuu.uofaretracker.ui.common.localizedBaggageWarning
import com.kelvinyuu.uofaretracker.ui.common.localizedLabel
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.common.localizedShortName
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
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message.asString(context))
        }
    }

    TrackerScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onOpenUrl = onOpenUrl,
        onSelectTab = viewModel::selectTab,
        onSaveWatchedRoute = viewModel::saveWatchedRoute,
        onDeleteWatchedRoute = viewModel::deleteWatchedRoute,
        onSetRouteEnabled = viewModel::setRouteEnabled,
        onCheckRouteNow = viewModel::checkRouteNow,
        onCheckAllEnabledRoutes = viewModel::checkAllEnabledRoutes,
        onRecordManualSnapshot = viewModel::recordManualSnapshot,
        onSeedDemoRoutes = viewModel::seedDemoRoutes,
        onClearDemoRoutes = viewModel::clearDemoRoutes,
        onLoadRouteIntoCalculator = viewModel::loadRouteIntoCalculator,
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
    snackbarHostState: SnackbarHostState,
    onOpenUrl: (String) -> Unit,
    onSelectTab: (TrackerTabMode) -> Unit,
    onSaveWatchedRoute: (WatchedRouteEntity) -> Unit,
    onDeleteWatchedRoute: (Long) -> Unit,
    onSetRouteEnabled: (Long, Boolean) -> Unit,
    onCheckRouteNow: (Long) -> Unit,
    onCheckAllEnabledRoutes: () -> Unit,
    onRecordManualSnapshot: (Long, Double, CurrencyCode, OtaPlatform, UoFareTier, String?, String?) -> Unit,
    onSeedDemoRoutes: () -> Unit,
    onClearDemoRoutes: () -> Unit,
    onLoadRouteIntoCalculator: (WatchedRouteWithSnapshots) -> Unit,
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
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingRoute by remember { mutableStateOf<WatchedRouteEntity?>(null) }
    var manualRecordRoute by remember { mutableStateOf<WatchedRouteEntity?>(null) }
    var otaCompareRoute by remember { mutableStateOf<WatchedRouteEntity?>(null) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (uiState.activeTab == TrackerTabMode.WATCHLIST) {
                FloatingActionButton(
                    onClick = {
                        editingRoute = null
                        showAddEditSheet = true
                    },
                    containerColor = UoPurple,
                    contentColor = Color.White,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.tracker_fab_add_route),
                    )
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.tracker_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.tracker_subtitle),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val tabs = TrackerTabMode.entries
                tabs.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = uiState.activeTab == mode,
                        onClick = { onSelectTab(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    ) {
                        Text(
                            text = stringResource(
                                if (mode == TrackerTabMode.WATCHLIST) {
                                    R.string.tracker_tab_watchlist
                                } else {
                                    R.string.tracker_tab_calculator
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (uiState.activeTab == TrackerTabMode.WATCHLIST) {
                RouteWatchTabContent(
                    uiState = uiState,
                    onRefreshAll = onCheckAllEnabledRoutes,
                    onSeedDemo = onSeedDemoRoutes,
                    onClearDemo = onClearDemoRoutes,
                    onAddRoute = {
                        editingRoute = null
                        showAddEditSheet = true
                    },
                    onEditRoute = { route ->
                        editingRoute = route
                        showAddEditSheet = true
                    },
                    onDeleteRoute = onDeleteWatchedRoute,
                    onToggleEnabled = onSetRouteEnabled,
                    onCheckNow = onCheckRouteNow,
                    onRecordManual = { route -> manualRecordRoute = route },
                    onCompareOta = { route -> otaCompareRoute = route },
                    onCalcTotal = onLoadRouteIntoCalculator,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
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
        }
    }

    val activePicker = pickerTarget
    if (activePicker != null) {
        AirportPickerBottomSheet(
            title = stringResource(
                if (activePicker == AirportPickerTarget.ORIGIN) {
                    R.string.tracker_pick_origin
                } else {
                    R.string.tracker_pick_dest
                },
            ),
            airports = uiState.airports,
            selectedIata = if (activePicker == AirportPickerTarget.ORIGIN) {
                uiState.originIata
            } else {
                uiState.destinationIata
            },
            includeAirportGroups = false,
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

    if (showAddEditSheet) {
        AddEditWatchedRouteSheet(
            initialRoute = editingRoute,
            airports = uiState.airports,
            defaultCurrency = uiState.primaryCurrency,
            onSave = { route ->
                onSaveWatchedRoute(route)
                showAddEditSheet = false
                editingRoute = null
            },
            onDismiss = {
                showAddEditSheet = false
                editingRoute = null
            },
        )
    }

    val recordRoute = manualRecordRoute
    if (recordRoute != null) {
        RecordManualPriceDialog(
            route = recordRoute,
            defaultCurrency = uiState.primaryCurrency,
            onSave = { priceMajor, currency, platform, fareTier, flightNumber, note ->
                onRecordManualSnapshot(
                    recordRoute.id,
                    priceMajor,
                    currency,
                    platform,
                    fareTier,
                    flightNumber,
                    note,
                )
                manualRecordRoute = null
            },
            onDismiss = { manualRecordRoute = null },
        )
    }

    val compareRoute = otaCompareRoute
    if (compareRoute != null) {
        OtaCompareBottomSheet(
            route = compareRoute,
            onOpenUrl = onOpenUrl,
            onDismiss = { otaCompareRoute = null },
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
                text = stringResource(R.string.action_switch),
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
    val originLabel = uiState.originAirport?.localizedName() ?: uiState.originIata
    val destLabel = uiState.destinationAirport?.localizedName() ?: uiState.destinationIata
    val tripLabel = stringResource(
        if (uiState.isRoundTrip) R.string.tracker_trip_round else R.string.tracker_trip_oneway,
    )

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
                        text = uiState.selectedTier.localizedName(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.tracker_est_total_label, originLabel, routeArrow, destLabel),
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
                    text = stringResource(
                        R.string.tracker_per_segment,
                        breakdown.perSegmentAverage.format(primary, decimals = 0),
                    ),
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
                                text = stringResource(
                                    R.string.tracker_equivalent_to,
                                    currency.localizedShortName(),
                                    currency.name,
                                ),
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
                        text = stringResource(R.string.tracker_fee_breakdown),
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
                                text = item.localizedLabel(),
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
                            text = stringResource(R.string.tracker_taxes_subtotal),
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
            val rateMode = if (uiState.ratesSnapshot.isManualOverride) {
                stringResource(R.string.tracker_manual_rate_label)
            } else {
                uiState.ratesSnapshot.sourceLabel
            }

            Text(
                text = stringResource(
                    R.string.tracker_fx_ref,
                    rateMode,
                    String.format(Locale.US, "%.4f", cnyRate),
                    String.format(Locale.US, "%.4f", mopRate),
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
                    text = stringResource(R.string.tracker_check_official),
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
    val quickDestinationIatas = remember {
        listOf("NRT", "KIX", "ICN", "TPE", "BKK", "DAD", "FUK")
    }
    val airportByIata = remember(uiState.airports) {
        uiState.airports.associateBy { it.iata.uppercase(Locale.US) }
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
                    text = stringResource(R.string.tracker_route_trip_type),
                    style = MaterialTheme.typography.titleMedium,
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = uiState.isRoundTrip,
                        onClick = { onSetRoundTrip(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text(stringResource(R.string.tracker_round_trip))
                    }
                    SegmentedButton(
                        selected = !uiState.isRoundTrip,
                        onClick = { onSetRoundTrip(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text(stringResource(R.string.tracker_one_way))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AirportSlotBox(
                    label = stringResource(R.string.tracker_origin),
                    iata = uiState.originIata,
                    cityName = uiState.originAirport?.localizedName() ?: uiState.originIata,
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
                        contentDescription = stringResource(R.string.tracker_swap_route_cd),
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp),
                    )
                }

                AirportSlotBox(
                    label = stringResource(R.string.tracker_destination),
                    iata = uiState.destinationIata,
                    cityName = uiState.destinationAirport?.localizedName()
                        ?: stringResource(R.string.tracker_choose_airport),
                    icon = Icons.Filled.FlightLand,
                    onClick = onPickDestination,
                    modifier = Modifier.weight(1f),
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(quickDestinationIatas, key = { it }) { iata ->
                    val selected = uiState.destinationIata.equals(iata, ignoreCase = true)
                    val cityName = airportByIata[iata]?.localizedName() ?: iata
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectQuickDestination(iata) },
                        label = { Text("$iata $cityName", style = MaterialTheme.typography.labelMedium) },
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
                text = stringResource(R.string.tracker_fare_tier_config),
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
                    label = { Text(stringResource(R.string.tracker_base_fare_label, uiState.inputCurrency.name)) },
                    prefix = { Text(uiState.inputCurrency.symbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    trailingIcon = {
                        if (uiState.baseFareInput.isNotEmpty()) {
                            IconButton(onClick = { onBaseFareChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.tracker_clear_fare_cd),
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
                                text = stringResource(
                                    R.string.tracker_per_leg_chip,
                                    uiState.inputCurrency.symbol,
                                    amount,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = stringResource(R.string.tracker_select_tier),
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
                        text = uiState.selectedTier.localizedBaggageWarning(),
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
                        text = stringResource(R.string.tracker_extra_baggage),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.tracker_total_checked_kg, uiState.effectiveCheckedBagKg),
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
                            0 -> stringResource(R.string.tracker_bag_none)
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
                            text = stringResource(R.string.tracker_seat_selection),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (uiState.selectedTier.includesStandardSeat) {
                                stringResource(R.string.tracker_seat_included)
                            } else {
                                stringResource(
                                    R.string.tracker_seat_fee_hint,
                                    uiState.seatFeeInput.ifBlank { "0" },
                                )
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
                    text = tier.localizedName(),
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
                            text = stringResource(R.string.tracker_cheapest_badge),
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
            val cabinPerk = stringResource(
                if (tier.includesCabinBag) R.string.tracker_perks_cabin else R.string.tracker_perks_personal,
            )
            val checkedPerk = if (tier.checkedBagKg > 0) {
                stringResource(R.string.tracker_perks_checked, tier.checkedBagKg)
            } else ""
            val seatPerk = if (tier.includesStandardSeat) {
                stringResource(R.string.tracker_perks_seat)
            } else ""
            val perksText = "$cabinPerk$checkedPerk$seatPerk"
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
                            text = stringResource(R.string.tracker_fee_tuner_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(
                                R.string.tracker_fee_tuner_subtitle,
                                uiState.breakdown.totalTaxesAndFees.format(CurrencyCode.HKD),
                            ),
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
                    contentDescription = stringResource(
                        if (uiState.isFeeEditorExpanded) R.string.tracker_collapse else R.string.tracker_expand,
                    ),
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
                        text = stringResource(R.string.tracker_airport_taxes_header),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = stringResource(R.string.tracker_hk_dep_tax),
                            value = uiState.hkDepartureTaxInput,
                            onValueChange = onHkDepTaxChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tracker_hk_sec_fee),
                            value = uiState.hkSecurityAndConstructionFeeInput,
                            onValueChange = onHkSecFeeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tracker_dest_tax),
                            value = uiState.destinationTaxInput,
                            onValueChange = onDestTaxChange,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = stringResource(R.string.tracker_addon_fees_header),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = stringResource(R.string.tracker_bag_20kg),
                            value = uiState.extraBag20KgInput,
                            onValueChange = onExtraBag20Change,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tracker_bag_32kg),
                            value = uiState.extraBag32KgInput,
                            onValueChange = onExtraBag32Change,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tracker_std_seat),
                            value = uiState.seatFeeInput,
                            onValueChange = onSeatFeeChange,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text(
                        text = stringResource(R.string.tracker_tier_upgrade_header),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactFeeField(
                            label = stringResource(R.string.tier_lite),
                            value = uiState.liteUpgradeInput,
                            onValueChange = onLiteUpgradeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tier_essential),
                            value = uiState.essentialUpgradeInput,
                            onValueChange = onEssentialUpgradeChange,
                            modifier = Modifier.weight(1f),
                        )
                        CompactFeeField(
                            label = stringResource(R.string.tier_max),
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
                            Text(stringResource(R.string.tracker_reset_defaults))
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
                    text = stringResource(R.string.tracker_comparison_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                val bagReq = if (effectiveCheckedBagKg > 0) {
                    stringResource(R.string.tracker_comparison_req_checked, effectiveCheckedBagKg)
                } else {
                    stringResource(R.string.tracker_comparison_req_no_checked)
                }
                val seatReq = if (includeSeatSelection) {
                    stringResource(R.string.tracker_comparison_req_seat)
                } else ""
                val requirementSummary = stringResource(R.string.tracker_comparison_req_prefix) +
                    bagReq + seatReq + stringResource(R.string.tracker_comparison_req_suffix)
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
                            text = stringResource(
                                R.string.tracker_savings_banner,
                                cheapestRow.tier.localizedName(),
                                primaryCurrency.format(savingsInPrimary),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = UoDealTeal,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onApplyComparisonTier(cheapestRow) }) {
                            Text(stringResource(R.string.tracker_switch_one_tap))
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
                    text = stringResource(R.string.tracker_table_col_tier),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.tracker_table_col_total),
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
                                        text = comparison.tier.localizedName(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (isCheapest) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = UoDealTeal,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.tracker_best_value_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }

                                val details = buildString {
                                    append(
                                        stringResource(
                                            if (comparison.includesCabinBag) {
                                                R.string.tracker_cmp_cabin
                                            } else {
                                                R.string.tracker_cmp_personal
                                            },
                                        ),
                                    )
                                    append(stringResource(R.string.tracker_cmp_checked, comparison.checkedBagKg))
                                    if (comparison.extraCheckedBagNeededKg > 0) {
                                        append(
                                            stringResource(
                                                R.string.tracker_cmp_extra_bag,
                                                comparison.extraCheckedBagNeededKg,
                                            ),
                                        )
                                    }
                                    if (comparison.includesStandardSeat) {
                                        append(stringResource(R.string.tracker_cmp_free_seat))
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
                                    isSelected -> stringResource(R.string.tracker_cmp_current)
                                    deltaPrimary < -0.5 -> stringResource(
                                        R.string.tracker_cmp_save,
                                        primaryCurrency.format(abs(deltaPrimary)),
                                    )
                                    deltaPrimary > 0.5 -> "+${primaryCurrency.format(deltaPrimary)}"
                                    else -> stringResource(R.string.tracker_cmp_same)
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
    val upcomingSources = listOf(
        stringResource(R.string.tracker_m2_chip_serp),
        stringResource(R.string.tracker_m2_chip_search),
        stringResource(R.string.tracker_m2_chip_tp),
        stringResource(R.string.tracker_m2_chip_custom),
        stringResource(R.string.tracker_m2_chip_alert),
    )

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
                        text = stringResource(R.string.tracker_m2_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.tracker_m2_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Text(
                text = stringResource(R.string.tracker_m2_desc),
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
                text = stringResource(R.string.tracker_m2_tip),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportPickerBottomSheet(
    title: String,
    airports: List<AirportEntity>,
    selectedIata: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    includeAirportGroups: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedRegion by rememberSaveable { mutableStateOf("ALL") }

    val regionLabels = remember {
        listOf(
            "ALL" to R.string.tracker_region_all,
            "HK" to R.string.tracker_region_hk,
            "JP" to R.string.tracker_region_jp,
            "KR" to R.string.tracker_region_kr,
            "TW" to R.string.tracker_region_tw,
            "SEA" to R.string.tracker_region_sea,
            "CN" to R.string.tracker_region_cn,
        )
    }

    val filteredGroups = remember(includeAirportGroups, searchQuery, selectedRegion) {
        if (!includeAirportGroups) {
            emptyList()
        } else {
            val query = searchQuery.trim()
            AirportGroupCatalog.allGroups.filter { group ->
                val matchesRegion = selectedRegion == "ALL" ||
                    group.region.equals(selectedRegion, ignoreCase = true)
                val matchesQuery = query.isEmpty() ||
                    group.code.contains(query, ignoreCase = true) ||
                    group.displayBadge.contains(query, ignoreCase = true) ||
                    group.nameZhHans.contains(query, ignoreCase = true) ||
                    group.nameZhHant.contains(query, ignoreCase = true) ||
                    group.nameEn.contains(query, ignoreCase = true) ||
                    group.memberIatas.any { it.contains(query, ignoreCase = true) }
                matchesRegion && matchesQuery
            }
        }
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
                placeholder = { Text(stringResource(R.string.tracker_airport_search_hint)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(regionLabels, key = { it.first }) { (code, labelRes) ->
                    FilterChip(
                        selected = selectedRegion == code,
                        onClick = { selectedRegion = code },
                        label = { Text(stringResource(labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                }
            }

            val isEnglish = currentAppLocale().language.equals("en", ignoreCase = true)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (filteredGroups.isNotEmpty()) {
                    item(key = "airport_groups_header") {
                        Text(
                            text = stringResource(R.string.tracker_airport_groups_header),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    items(filteredGroups, key = { "group_${it.code}" }) { group ->
                        val isSelected = group.code.equals(selectedIata, ignoreCase = true)
                        Surface(
                            onClick = { onSelect(group.code) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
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
                                            text = group.displayBadge,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = group.localizedName(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.tracker_airport_group_badge_members,
                                            group.nameEn,
                                            group.memberIatas.joinToString("/"),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = stringResource(R.string.tracker_selected_cd),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    item(key = "airport_groups_divider") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }

                items(filteredAirports, key = { it.iata }) { airport ->
                    val isSelected = airport.iata.equals(selectedIata, ignoreCase = true)
                    val noCheckinSuffix = if (!airport.supportsOnlineCheckIn) {
                        stringResource(R.string.tracker_no_online_checkin_suffix)
                    } else ""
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
                                        text = airport.localizedName(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(if (isEnglish) airport.region else airport.nameEn)
                                        append(noCheckinSuffix)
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
                                    contentDescription = stringResource(R.string.tracker_selected_cd),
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
