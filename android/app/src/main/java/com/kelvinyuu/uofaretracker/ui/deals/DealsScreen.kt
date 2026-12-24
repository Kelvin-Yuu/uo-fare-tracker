package com.kelvinyuu.uofaretracker.ui.deals

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.ui.theme.UoPurple
import kotlinx.coroutines.launch

@Composable
fun DealsRoute(
    onOpenUrl: (String) -> Unit,
    sharedIncomingText: String? = null,
    onConsumeSharedText: () -> Unit = {},
    sharedIncomingImageUri: Uri? = null,
    onConsumeSharedImageUri: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DealsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showManualSheet by remember { mutableStateOf(false) }
    var manualInitialText by remember { mutableStateOf<String?>(null) }
    var manualInitialImageUri by remember { mutableStateOf<Uri?>(null) }
    var alarmTargetDeal by remember { mutableStateOf<PromoDealEntity?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message.asString(context))
        }
    }

    LaunchedEffect(sharedIncomingText, sharedIncomingImageUri) {
        val hasText = !sharedIncomingText.isNullOrBlank()
        val hasImage = sharedIncomingImageUri != null
        if (hasText || hasImage) {
            manualInitialText = sharedIncomingText
            manualInitialImageUri = sharedIncomingImageUri
            viewModel.refreshAiConfigured()
            showManualSheet = true
            if (hasText) onConsumeSharedText()
            if (hasImage) onConsumeSharedImageUri()
        }
    }

    DealsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSyncNow = viewModel::syncNow,
        onSelectCurrency = viewModel::setPrimaryCurrency,
        onSelectFilter = viewModel::selectFilter,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onResetFilters = viewModel::resetFilters,
        onOpenManualSheet = {
            manualInitialText = null
            manualInitialImageUri = null
            viewModel.refreshAiConfigured()
            showManualSheet = true
        },
        onToggleBookmark = viewModel::toggleBookmark,
        onCopyPromoCode = { code ->
            copyTextToClipboard(context, context.getString(R.string.deals_clipboard_promo_label), code)
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.deals_copied_promo_code, code))
            }
        },
        onOpenDealUrl = { deal, url ->
            viewModel.markAsRead(deal.id)
            onOpenUrl(url)
        },
        onClickAlarm = { deal ->
            alarmTargetDeal = deal
        },
        onDeleteDeal = viewModel::deleteDeal,
        modifier = modifier,
    )

    alarmTargetDeal?.let { deal ->
        FlashSaleAlarmDialog(
            deal = deal,
            leadFirstMin = uiState.flashSaleLeadFirstMin,
            leadSecondMin = uiState.flashSaleLeadSecondMin,
            onDismiss = { alarmTargetDeal = null },
            onConfirmSchedule = { targetEpochMs ->
                viewModel.scheduleDealAlarm(deal.id, targetEpochMs)
                alarmTargetDeal = null
            },
            onCancelAlarm = {
                viewModel.cancelDealAlarm(deal.id)
                alarmTargetDeal = null
            },
        )
    }

    if (showManualSheet) {
        AddManualDealSheet(
            initialSharedText = manualInitialText,
            initialSharedImageUri = manualInitialImageUri,
            aiConfigured = uiState.aiConfigured,
            onParseRawText = viewModel::parseSharedTextToPrefill,
            onRunOfflineOcr = viewModel::runOfflineOcr,
            onRunAiPromoExtract = viewModel::runAiPromoExtract,
            onDraftToPrefill = viewModel::draftToPrefill,
            onDismiss = {
                showManualSheet = false
                manualInitialText = null
                manualInitialImageUri = null
            },
            onSave = { title, summary, url, platform, category, minPriceHkdText, minPriceLabel, promoCode, fareTierHint, travelWindowText ->
                viewModel.addManualDeal(
                    title = title,
                    summary = summary,
                    url = url,
                    platform = platform,
                    category = category,
                    minPriceHkdText = minPriceHkdText,
                    minPriceLabel = minPriceLabel,
                    promoCode = promoCode,
                    fareTierHint = fareTierHint,
                    travelWindowText = travelWindowText,
                )
                showManualSheet = false
                manualInitialText = null
                manualInitialImageUri = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DealsScreen(
    uiState: DealsUiState,
    snackbarHostState: SnackbarHostState,
    onSyncNow: () -> Unit,
    onSelectCurrency: (CurrencyCode) -> Unit,
    onSelectFilter: (DealsFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onResetFilters: () -> Unit,
    onOpenManualSheet: () -> Unit,
    onToggleBookmark: (Long) -> Unit,
    onCopyPromoCode: (String) -> Unit,
    onOpenDealUrl: (PromoDealEntity, String) -> Unit,
    onClickAlarm: (PromoDealEntity) -> Unit,
    onDeleteDeal: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.deals_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.deals_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onSyncNow,
                        enabled = !uiState.isSyncing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.deals_syncing), style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.deals_sync_now),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(stringResource(R.string.deals_sync_now), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenManualSheet,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.deals_add_manual_cd),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Currency quick-toggle bar & summary count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (uiState.deals.isEmpty()) {
                        stringResource(R.string.deals_waiting_sync)
                    } else {
                        stringResource(R.string.deals_count_summary, uiState.deals.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CurrencyPillToggle(
                    selected = uiState.primaryCurrency,
                    onSelect = onSelectCurrency,
                )
            }

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.deals_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.action_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )

            // Filter chips row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                items(DealsFilter.entries, key = { it.name }) { filter ->
                    val isSelected = uiState.selectedFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = stringResource(filter.labelRes),
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            // Main content list or empty state wrapped in PullToRefreshBox
            PullToRefreshBox(
                isRefreshing = uiState.isSyncing,
                onRefresh = onSyncNow,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (uiState.deals.isEmpty()) {
                    DealsEmptyState(
                        hasAnyDeals = uiState.totalAvailableCount > 0,
                        isSyncing = uiState.isSyncing,
                        onSyncNow = onSyncNow,
                        onResetFilters = onResetFilters,
                        onOpenManualSheet = onOpenManualSheet,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 88.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = uiState.deals,
                            key = { it.id },
                        ) { deal ->
                            PromoDealCard(
                                deal = deal,
                                primaryCurrency = uiState.primaryCurrency,
                                ratesPerHkd = uiState.ratesPerHkd,
                                onToggleBookmark = { onToggleBookmark(deal.id) },
                                onCopyPromoCode = onCopyPromoCode,
                                onOpenUrl = { url -> onOpenDealUrl(deal, url) },
                                onClickAlarm = { onClickAlarm(deal) },
                                onDelete = { onDeleteDeal(deal.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DealsEmptyState(
    hasAnyDeals: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onResetFilters: () -> Unit,
    onOpenManualSheet: () -> Unit,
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
                            imageVector = if (hasAnyDeals) {
                                Icons.Rounded.SearchOff
                            } else {
                                Icons.Rounded.FlightTakeoff
                            },
                            contentDescription = null,
                            tint = UoPurple,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Text(
                    text = if (hasAnyDeals) {
                        stringResource(R.string.deals_empty_filtered_title)
                    } else {
                        stringResource(R.string.deals_empty_initial_title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (hasAnyDeals) {
                        stringResource(R.string.deals_empty_filtered_desc)
                    } else {
                        stringResource(R.string.deals_empty_initial_desc)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                if (hasAnyDeals) {
                    Button(
                        onClick = onResetFilters,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.deals_reset_filters))
                    }
                } else {
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.deals_syncing_official))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.deals_sync_official_btn))
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenManualSheet,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.deals_manual_paste_btn))
                    }
                }
            }
        }
    }
}
