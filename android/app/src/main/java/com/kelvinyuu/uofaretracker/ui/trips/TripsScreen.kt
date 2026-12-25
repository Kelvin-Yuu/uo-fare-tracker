package com.kelvinyuu.uofaretracker.ui.trips

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AirplaneTicket
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderWithDetails
import com.kelvinyuu.uofaretracker.ui.common.UiText
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple

@Composable
fun TripsRoute(
    onOpenUrl: (String) -> Unit,
    onSetFullScreenOverlay: ((@Composable () -> Unit)?) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: TripsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showAddTripSheet by remember { mutableStateOf(false) }
    var importedWebText by remember { mutableStateOf<String?>(null) }
    var autoRunAiOnImport by remember { mutableStateOf(false) }
    var showWebImportDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<BookingOrderWithDetails?>(null) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<BookingOrderWithDetails?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message.asString(context))
        }
    }

    TripsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onOpenAddTrip = {
            editingTrip = null
            importedWebText = null
            autoRunAiOnImport = false
            viewModel.refreshAiConfigured()
            showAddTripSheet = true
        },
        onOpenWebImport = {
            viewModel.refreshAiConfigured()
            showWebImportDialog = true
        },
        onOpenAnalytics = { showAnalyticsDialog = true },
        onCopyPnr = { pnr ->
            copyTripTextToClipboard(context, "HK Express PNR", pnr)
            viewModel.emitMessage(UiText.StringResource(R.string.trips_msg_copied_pnr, pnr))
        },
        onToggleReminder = viewModel::toggleOrderCheckInReminder,
        onOpenManageBooking = { details ->
            if (details.order.pnr.isNotBlank()) {
                copyTripTextToClipboard(context, "HK Express PNR", details.order.pnr)
                viewModel.emitMessage(
                    UiText.StringResource(R.string.trips_msg_copied_pnr_manage, details.order.pnr),
                )
            }
            onOpenUrl(TripsViewModel.MANAGE_BOOKING_URL)
        },
        onOpenFlightStatus = {
            onOpenUrl(TripsViewModel.FLIGHT_STATUS_URL)
        },
        onSyncCalendar = { details ->
            val launched = launchFlightCalendarIntent(
                context = context,
                details = details,
                airportMap = uiState.airportMap,
            )
            if (launched) {
                viewModel.markCalendarSynced(details.order.id)
                viewModel.emitMessage(UiText.StringResource(R.string.trips_msg_calendar_opened))
            } else {
                viewModel.emitMessage(UiText.StringResource(R.string.trips_msg_no_calendar))
            }
        },
        onEditTrip = { details ->
            editingTrip = details
            showAddTripSheet = true
        },
        onRequestDeleteTrip = { details ->
            deleteCandidate = details
        },
        modifier = modifier,
    )

    val currentAiConfigured by rememberUpdatedState(uiState.aiConfigured)
    DisposableEffect(showWebImportDialog) {
        if (showWebImportDialog) {
            onSetFullScreenOverlay {
                HkExpressWebImportDialog(
                    aiConfigured = currentAiConfigured,
                    onDismiss = { showWebImportDialog = false },
                    onExtractedText = { extractedText, runAi ->
                        showWebImportDialog = false
                        editingTrip = null
                        importedWebText = extractedText
                        autoRunAiOnImport = runAi
                        viewModel.refreshAiConfigured()
                        showAddTripSheet = true
                    },
                )
            }
        } else {
            onSetFullScreenOverlay(null)
        }
        onDispose {
            onSetFullScreenOverlay(null)
        }
    }

    if (showAddTripSheet) {
        AddTripSheet(
            editingTrip = editingTrip,
            initialImportedText = importedWebText,
            autoRunAiOnImport = autoRunAiOnImport,
            aiConfigured = uiState.aiConfigured,
            airports = uiState.airports,
            airportMap = uiState.airportMap,
            defaultCurrency = uiState.primaryCurrency,
            onParseConfirmationText = viewModel::parseConfirmationText,
            onRunOfflineOcr = viewModel::runOfflineOcr,
            onRunAiBookingExtract = viewModel::runAiBookingExtract,
            onDismiss = {
                showAddTripSheet = false
                editingTrip = null
                importedWebText = null
                autoRunAiOnImport = false
            },
            onSaveTrip = { order, segments, passengers ->
                viewModel.saveTrip(order, segments, passengers)
                showAddTripSheet = false
                editingTrip = null
                importedWebText = null
                autoRunAiOnImport = false
            },
        )
    }

    if (showAnalyticsDialog) {
        TripAnalyticsDialog(
            summary = uiState.analyticsSummary,
            selectedYear = uiState.selectedAnalyticsYear,
            availableYears = uiState.availableAnalyticsYears,
            primaryCurrency = uiState.primaryCurrency,
            airportMap = uiState.airportMap,
            onSelectYear = viewModel::selectAnalyticsYear,
            onSelectCurrency = viewModel::setPrimaryCurrency,
            onDismiss = { showAnalyticsDialog = false },
        )
    }

    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.trips_delete_dialog_title)) },
            text = {
                Text(stringResource(R.string.trips_delete_dialog_msg, candidate.order.pnr))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTrip(candidate.order.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.trips_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsScreen(
    uiState: TripsUiState,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (TripsTab) -> Unit,
    onOpenAddTrip: () -> Unit,
    onOpenWebImport: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onCopyPnr: (String) -> Unit,
    onToggleReminder: (BookingOrderWithDetails, Boolean) -> Unit,
    onOpenManageBooking: (BookingOrderWithDetails) -> Unit,
    onOpenFlightStatus: () -> Unit,
    onSyncCalendar: (BookingOrderWithDetails) -> Unit,
    onEditTrip: (BookingOrderWithDetails) -> Unit,
    onRequestDeleteTrip: (BookingOrderWithDetails) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedTrips = when (uiState.selectedTab) {
        TripsTab.UPCOMING -> uiState.upcomingTrips
        TripsTab.ALL_HISTORY -> uiState.allTrips
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.trips_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.trips_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onOpenWebImport,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = stringResource(R.string.trips_web_import_btn),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.trips_web_import_btn),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    IconButton(onClick = onOpenAnalytics) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = stringResource(R.string.trips_analytics_btn),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenAddTrip,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.action_add_trip),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryTabRow(
                selectedTabIndex = uiState.selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Tab(
                    selected = uiState.selectedTab == TripsTab.UPCOMING,
                    onClick = { onSelectTab(TripsTab.UPCOMING) },
                    text = {
                        Text(
                            text = "${stringResource(TripsTab.UPCOMING.labelRes)} (${uiState.upcomingTrips.size})",
                            fontWeight = if (uiState.selectedTab == TripsTab.UPCOMING) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                        )
                    },
                )
                Tab(
                    selected = uiState.selectedTab == TripsTab.ALL_HISTORY,
                    onClick = { onSelectTab(TripsTab.ALL_HISTORY) },
                    text = {
                        Text(
                            text = "${stringResource(TripsTab.ALL_HISTORY.labelRes)} (${uiState.allTrips.size})",
                            fontWeight = if (uiState.selectedTab == TripsTab.ALL_HISTORY) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                        )
                    },
                )
            }

            if (displayedTrips.isEmpty()) {
                TripsEmptyState(
                    isUpcomingTab = uiState.selectedTab == TripsTab.UPCOMING,
                    hasHistoryTrips = uiState.allTrips.isNotEmpty(),
                    onAddTrip = onOpenAddTrip,
                    onOpenWebImport = onOpenWebImport,
                    onSwitchToAll = { onSelectTab(TripsTab.ALL_HISTORY) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 88.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(
                        items = displayedTrips,
                        key = { it.order.id },
                    ) { details ->
                        BoardingPassTripCard(
                            details = details,
                            airportMap = uiState.airportMap,
                            primaryCurrency = uiState.primaryCurrency,
                            ratesPerHkd = uiState.ratesPerHkd,
                            onCopyPnr = onCopyPnr,
                            onToggleReminder = { enabled -> onToggleReminder(details, enabled) },
                            onOpenManageBooking = { onOpenManageBooking(details) },
                            onOpenFlightStatus = onOpenFlightStatus,
                            onSyncCalendar = { onSyncCalendar(details) },
                            onEdit = { onEditTrip(details) },
                            onDelete = { onRequestDeleteTrip(details) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TripsEmptyState(
    isUpcomingTab: Boolean,
    hasHistoryTrips: Boolean,
    onAddTrip: () -> Unit,
    onOpenWebImport: () -> Unit,
    onSwitchToAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = UoPurple.copy(alpha = 0.12f),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.AirplaneTicket,
                            contentDescription = null,
                            tint = UoPurple,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(
                        if (isUpcomingTab) R.string.trips_empty_upcoming_title else R.string.trips_empty_all_title,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = stringResource(R.string.trips_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onAddTrip,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.trips_empty_add_btn))
                }

                OutlinedButton(
                    onClick = onOpenWebImport,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.trips_web_import_btn))
                }

                if (isUpcomingTab && hasHistoryTrips) {
                    TextButton(onClick = onSwitchToAll) {
                        Text(stringResource(R.string.trips_empty_view_history))
                    }
                }
            }
        }
    }
}
