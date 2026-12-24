package com.kelvinyuu.uofaretracker.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.parser.AiPromoAndBookingParser
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
import com.kelvinyuu.uofaretracker.ui.common.UiText
import com.kelvinyuu.uofaretracker.ui.common.localizedLabel
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.common.localizedPlaceholder
import com.kelvinyuu.uofaretracker.ui.common.localizedShortName
import com.kelvinyuu.uofaretracker.ui.common.localizedSubtitle
import com.kelvinyuu.uofaretracker.ui.common.localizedTitle
import com.kelvinyuu.uofaretracker.ui.theme.UoAlertOrange
import com.kelvinyuu.uofaretracker.ui.theme.UoDangerRed
import com.kelvinyuu.uofaretracker.ui.theme.UoDealTeal
import com.kelvinyuu.uofaretracker.ui.theme.UoWarningAmber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)

private val BACKUP_FILENAME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.US)

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message.asString(context))
        }
    }

    // Re-check HyperOS/MIUI notification, exact alarm, and battery optimization status on resume.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemPermissionStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.loadBackupForImport(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshSystemPermissionStatus()
    }

    SettingsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onToggleFeedSource = viewModel::setFeedSourceEnabled,
        onAddCustomFeedSource = viewModel::addCustomFeedSource,
        onDeleteCustomFeedSource = viewModel::deleteCustomFeedSource,
        onTestAllSources = viewModel::testAllFeedSources,
        onToggleIncludePartnerOffers = viewModel::setIncludePartnerOffers,
        onToggleNotificationListener = viewModel::setNotificationListenerEnabled,
        onToggleNotificationListenerAlert = viewModel::setNotificationListenerAlertEnabled,
        onOpenNotificationAccessSettings = {
            openNotificationListenerSettings(context, viewModel::notifyMessage)
        },
        onSelectPrimaryCurrency = viewModel::setPrimaryCurrency,
        onRefreshRates = viewModel::refreshExchangeRatesNow,
        onSaveManualRates = viewModel::saveManualExchangeRates,
        onClearManualRates = viewModel::clearManualExchangeRates,
        onSelectLanguage = viewModel::setAppLanguage,
        onSelectPollInterval = viewModel::setPollIntervalMinutes,
        onSelectFlashSaleLeads = viewModel::setFlashSaleLeadMinutes,
        onOpenBatterySettings = {
            openBatteryOptimizationSettings(context, viewModel::notifyMessage)
        },
        onOpenExactAlarmSettings = {
            openExactAlarmSettings(context, viewModel::notifyMessage)
        },
        onOpenNotificationSettings = {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context, viewModel::notifyMessage)
            }
        },
        onOpenAppDetailsSettings = {
            openAppDetailsSettings(context, viewModel::notifyMessage)
        },
        onExportBackup = {
            val stamp = BACKUP_FILENAME_FORMATTER.format(
                Instant.now().atZone(ZoneId.systemDefault()),
            )
            try {
                exportBackupLauncher.launch("uo-fare-tracker-backup-$stamp.json")
            } catch (_: Exception) {
                viewModel.notifyMessage(UiText.StringResource(R.string.settings_err_no_file_saver))
            }
        },
        onImportBackup = {
            try {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            } catch (_: Exception) {
                viewModel.notifyMessage(UiText.StringResource(R.string.settings_err_no_file_picker))
            }
        },
        onConfirmImport = viewModel::confirmImportBackup,
        onDismissImportDialog = viewModel::dismissPendingImport,
        onSaveApiKey = viewModel::saveApiKey,
        onSaveAiParserConfig = viewModel::saveAiParserConfig,
        onClearApiKey = viewModel::clearApiKey,
        onSaveCloudConfig = viewModel::saveCloudConfig,
        onClearCloudConfig = viewModel::clearCloudConfig,
        onTestCloudConnection = viewModel::testCloudConnection,
        onTriggerCloudSync = viewModel::triggerCloudSync,
        onToggleCloudSync = viewModel::setCloudSyncEnabled,
        onToggleCloudFareProxy = viewModel::setCloudFareProxyEnabled,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    uiState: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onToggleFeedSource: (Long, Boolean) -> Unit,
    onAddCustomFeedSource: (String, FeedSourceType, String) -> Unit,
    onDeleteCustomFeedSource: (Long) -> Unit,
    onTestAllSources: () -> Unit,
    onToggleIncludePartnerOffers: (Boolean) -> Unit,
    onToggleNotificationListener: (Boolean) -> Unit,
    onToggleNotificationListenerAlert: (Boolean) -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onSelectPrimaryCurrency: (CurrencyCode) -> Unit,
    onRefreshRates: () -> Unit,
    onSaveManualRates: (String, String) -> Unit,
    onClearManualRates: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectPollInterval: (Int) -> Unit,
    onSelectFlashSaleLeads: (Int, Int) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onConfirmImport: (Boolean) -> Unit,
    onDismissImportDialog: () -> Unit,
    onSaveApiKey: (ApiKeySlot, String) -> Unit,
    onSaveAiParserConfig: (String, AiProviderProtocol, String, String) -> Unit,
    onClearApiKey: (ApiKeySlot) -> Unit,
    onSaveCloudConfig: (String, String) -> Unit,
    onClearCloudConfig: () -> Unit,
    onTestCloudConnection: () -> Unit,
    onTriggerCloudSync: () -> Unit,
    onToggleCloudSync: (Boolean) -> Unit,
    onToggleCloudFareProxy: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingApiKeySlot by remember { mutableStateOf<ApiKeySlot?>(null) }
    var showAddCustomSourceDialog by remember { mutableStateOf(false) }
    var showCloudConfigDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(R.string.settings_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
            item(key = "feed_sources") {
                FeedSourcesHealthCard(
                    sources = uiState.feedSources,
                    includePartnerOffers = uiState.preferences.includePartnerOffers,
                    isTestingSources = uiState.isTestingSources,
                    onToggleSource = onToggleFeedSource,
                    onOpenAddCustomSource = { showAddCustomSourceDialog = true },
                    onDeleteCustomSource = onDeleteCustomFeedSource,
                    onTestAllSources = onTestAllSources,
                    onToggleIncludePartner = onToggleIncludePartnerOffers,
                )
            }

            item(key = "cloud_companion") {
                CloudCompanionCard(
                    state = uiState.cloudCompanion,
                    onConfigure = { showCloudConfigDialog = true },
                    onToggleCloudSync = onToggleCloudSync,
                    onToggleCloudFareProxy = onToggleCloudFareProxy,
                    onTestConnection = onTestCloudConnection,
                    onTriggerCloudSync = onTriggerCloudSync,
                )
            }

            item(key = "notification_listener") {
                NotificationListenerCard(
                    accessGranted = uiState.permissionStatus.notificationAccessGranted,
                    captureEnabled = uiState.preferences.notificationListenerEnabled,
                    alertEnabled = uiState.preferences.notificationListenerAlertEnabled,
                    onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                    onToggleCapture = onToggleNotificationListener,
                    onToggleAlert = onToggleNotificationListenerAlert,
                )
            }

            item(key = "currency_fx") {
                CurrencyAndExchangeRateCard(
                    primaryCurrency = uiState.preferences.primaryCurrency,
                    manualCnyRate = uiState.preferences.manualCnyPerHkd,
                    manualMopRate = uiState.preferences.manualMopPerHkd,
                    ratesSnapshot = uiState.ratesSnapshot,
                    isRefreshingRates = uiState.isRefreshingRates,
                    onSelectPrimaryCurrency = onSelectPrimaryCurrency,
                    onRefreshRates = onRefreshRates,
                    onSaveManualRates = onSaveManualRates,
                    onClearManualRates = onClearManualRates,
                )
            }

            item(key = "language_alerts") {
                LanguageAndAlertPreferencesCard(
                    language = uiState.preferences.language,
                    pollIntervalMinutes = uiState.preferences.pollIntervalMinutes,
                    leadFirstMinutes = uiState.preferences.flashSaleLeadMinutesFirst,
                    leadSecondMinutes = uiState.preferences.flashSaleLeadMinutesSecond,
                    onSelectLanguage = onSelectLanguage,
                    onSelectPollInterval = onSelectPollInterval,
                    onSelectFlashSaleLeads = onSelectFlashSaleLeads,
                )
            }

            item(key = "hyperos_guide") {
                HyperOsKeepAliveGuideCard(
                    status = uiState.permissionStatus,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenAppDetailsSettings = onOpenAppDetailsSettings,
                )
            }

            item(key = "backup_restore") {
                LocalBackupAndRestoreCard(
                    isBusy = uiState.isBackupBusy,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                )
            }

            item(key = "api_keys") {
                SecureApiKeyVaultCard(
                    statuses = uiState.apiKeyStatuses,
                    onConfigureSlot = { editingApiKeySlot = it },
                    onClearSlot = onClearApiKey,
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (uiState.hasPendingImportConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissImportDialog,
            title = { Text(stringResource(R.string.settings_import_dialog_title)) },
            text = {
                Text(stringResource(R.string.settings_import_dialog_msg))
            },
            confirmButton = {
                Button(onClick = { onConfirmImport(false) }) {
                    Text(stringResource(R.string.settings_import_merge))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDismissImportDialog) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(onClick = { onConfirmImport(true) }) {
                        Text(
                            text = stringResource(R.string.settings_import_replace),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )
    }

    if (showAddCustomSourceDialog) {
        AddCustomSourceDialog(
            onDismiss = { showAddCustomSourceDialog = false },
            onAdd = { name, type, url ->
                onAddCustomFeedSource(name, type, url)
                showAddCustomSourceDialog = false
            },
        )
    }

    if (showCloudConfigDialog) {
        CloudCompanionConfigDialog(
            currentBaseUrl = uiState.cloudCompanion.baseUrl,
            isTokenConfigured = uiState.cloudCompanion.isTokenConfigured,
            maskedTokenHint = uiState.cloudCompanion.maskedTokenHint,
            onSave = { url, token ->
                onSaveCloudConfig(url, token)
                showCloudConfigDialog = false
            },
            onClear = {
                onClearCloudConfig()
                showCloudConfigDialog = false
            },
            onDismiss = { showCloudConfigDialog = false },
        )
    }

    val activeSlot = editingApiKeySlot
    if (activeSlot != null) {
        val currentStatus = uiState.apiKeyStatuses.firstOrNull { it.slot == activeSlot }
        ApiKeyEditDialog(
            slot = activeSlot,
            isCurrentlyConfigured = currentStatus?.isConfigured == true,
            maskedHint = currentStatus?.maskedHint,
            currentAiProtocol = uiState.preferences.aiProviderProtocol,
            currentAiBaseUrl = uiState.aiBaseUrl,
            currentAiModel = uiState.aiModel,
            onSave = { value ->
                onSaveApiKey(activeSlot, value)
                editingApiKeySlot = null
            },
            onSaveAiConfig = { apiKey, protocol, baseUrl, model ->
                onSaveAiParserConfig(apiKey, protocol, baseUrl, model)
                editingApiKeySlot = null
            },
            onClear = {
                onClearApiKey(activeSlot)
                editingApiKeySlot = null
            },
            onDismiss = { editingApiKeySlot = null },
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun FeedSourcesHealthCard(
    sources: List<FeedSourceEntity>,
    includePartnerOffers: Boolean,
    isTestingSources: Boolean,
    onToggleSource: (Long, Boolean) -> Unit,
    onOpenAddCustomSource: () -> Unit,
    onDeleteCustomSource: (Long) -> Unit,
    onTestAllSources: () -> Unit,
    onToggleIncludePartner: (Boolean) -> Unit,
) {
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
            SettingsSectionHeader(
                icon = Icons.Filled.CloudSync,
                title = stringResource(R.string.settings_sources_title),
                subtitle = stringResource(R.string.settings_sources_subtitle),
            )

            if (sources.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_sources_init),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { source ->
                        val isCustom = source.type == FeedSourceType.RSS ||
                            source.type == FeedSourceType.WEBHOOK
                        FeedSourceRow(
                            source = source,
                            isCustomSource = isCustom,
                            onToggle = { enabled -> onToggleSource(source.id, enabled) },
                            onDelete = { onDeleteCustomSource(source.id) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenAddCustomSource,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings_sources_add_custom),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalButton(
                    onClick = onTestAllSources,
                    enabled = !isTestingSources,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (isTestingSources) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_sources_testing))
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_sources_test_all),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_partner_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_partner_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = includePartnerOffers,
                    onCheckedChange = onToggleIncludePartner,
                )
            }
        }
    }
}

@Composable
private fun FeedSourceRow(
    source: FeedSourceEntity,
    isCustomSource: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val (statusLabel, statusBg, statusFg) = when {
        !source.enabled -> Triple(
            stringResource(R.string.settings_source_disabled),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        source.consecutiveFailures > 0 || !source.lastError.isNullOrBlank() -> Triple(
            stringResource(R.string.settings_source_error_badge, source.consecutiveFailures.coerceAtLeast(1)),
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        source.lastSuccessAtEpochMs != null -> Triple(
            stringResource(R.string.settings_source_ok),
            UoDealTeal.copy(alpha = 0.16f),
            UoDealTeal,
        )
        else -> Triple(
            stringResource(R.string.settings_source_pending),
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = source.localizedName(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusBg,
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = source.url.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val syncTimeText = source.lastSyncedAtEpochMs?.let {
                    stringResource(R.string.settings_source_last_sync, formatEpochMillis(it))
                } ?: stringResource(R.string.settings_source_never_synced)
                Text(
                    text = syncTimeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!source.lastError.isNullOrBlank() && source.enabled) {
                    Text(
                        text = stringResource(R.string.settings_source_error_line, source.lastError),
                        style = MaterialTheme.typography.labelSmall,
                        color = UoDangerRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCustomSource) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.settings_source_delete_cd),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Switch(
                    checked = source.enabled,
                    onCheckedChange = onToggle,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomSourceDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, type: FeedSourceType, url: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf(FeedSourceType.RSS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_add_source_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.settings_add_source_name_label)) },
                    placeholder = { Text(stringResource(R.string.settings_add_source_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.settings_add_source_type_label),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(FeedSourceType.RSS, FeedSourceType.WEBHOOK).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = {
                                Text(
                                    stringResource(
                                        if (type == FeedSourceType.RSS) {
                                            R.string.feed_source_rss
                                        } else {
                                            R.string.feed_source_webhook
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.settings_add_source_url_label)) },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, selectedType, url) },
                enabled = name.isNotBlank() && url.isNotBlank(),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun NotificationListenerCard(
    accessGranted: Boolean,
    captureEnabled: Boolean,
    alertEnabled: Boolean,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleCapture: (Boolean) -> Unit,
    onToggleAlert: (Boolean) -> Unit,
) {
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
            SettingsSectionHeader(
                icon = Icons.Filled.NotificationsPaused,
                title = stringResource(R.string.settings_notif_listener_title),
                subtitle = stringResource(R.string.settings_notif_listener_subtitle),
            )

            PermissionStatusRow(
                label = stringResource(R.string.settings_notif_listener_status_label),
                granted = accessGranted,
                grantedText = stringResource(R.string.settings_notif_listener_granted),
                deniedText = stringResource(R.string.settings_notif_listener_denied),
            )

            FilledTonalButton(
                onClick = onOpenNotificationAccessSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.settings_notif_listener_open_settings))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_notif_listener_capture_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_notif_listener_capture_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = captureEnabled,
                    onCheckedChange = onToggleCapture,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_notif_listener_alert_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_notif_listener_alert_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = alertEnabled,
                    onCheckedChange = onToggleAlert,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyAndExchangeRateCard(
    primaryCurrency: CurrencyCode,
    manualCnyRate: Double?,
    manualMopRate: Double?,
    ratesSnapshot: ExchangeRatesSnapshot,
    isRefreshingRates: Boolean,
    onSelectPrimaryCurrency: (CurrencyCode) -> Unit,
    onRefreshRates: () -> Unit,
    onSaveManualRates: (String, String) -> Unit,
    onClearManualRates: () -> Unit,
) {
    var cnyInput by rememberSaveable(manualCnyRate) {
        mutableStateOf(manualCnyRate?.let { String.format(Locale.US, "%.4f", it) }.orEmpty())
    }
    var mopInput by rememberSaveable(manualMopRate) {
        mutableStateOf(manualMopRate?.let { String.format(Locale.US, "%.4f", it) }.orEmpty())
    }

    val effectiveCny = ratesSnapshot.ratesPerHkd[CurrencyCode.CNY]
        ?: ExchangeRateConverter.DEFAULT_CNY_PER_HKD
    val effectiveMop = ratesSnapshot.ratesPerHkd[CurrencyCode.MOP]
        ?: ExchangeRateConverter.DEFAULT_MOP_PER_HKD

    val sourceText = when {
        ratesSnapshot.isManualOverride -> stringResource(R.string.settings_fx_manual_tag)
        ratesSnapshot.sourceLabel == ExchangeRateRepository.SOURCE_OPEN_ER_API ->
            stringResource(R.string.settings_fx_api_tag)
        else -> stringResource(R.string.settings_fx_offline_tag)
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
            SettingsSectionHeader(
                icon = Icons.Filled.CurrencyExchange,
                title = stringResource(R.string.settings_fx_title),
                subtitle = stringResource(R.string.settings_fx_subtitle),
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CurrencyCode.entries.forEachIndexed { index, currency ->
                    SegmentedButton(
                        selected = primaryCurrency == currency,
                        onClick = { onSelectPrimaryCurrency(currency) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = CurrencyCode.entries.size,
                        ),
                    ) {
                        Text(
                            text = "${currency.localizedShortName()} ${currency.name}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_fx_effective),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (ratesSnapshot.isManualOverride) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                        ) {
                            Text(
                                text = sourceText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ratesSnapshot.isManualOverride) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Text(
                        text = String.format(
                            Locale.US,
                            "1 HKD = %.4f CNY   |   1 HKD = %.4f MOP",
                            effectiveCny,
                            effectiveMop,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    val updatedLabel = if (ratesSnapshot.updatedAtEpochMs > 0L) {
                        stringResource(
                            R.string.settings_fx_updated_at,
                            formatEpochMillis(ratesSnapshot.updatedAtEpochMs),
                        )
                    } else {
                        stringResource(R.string.settings_fx_never_fetched)
                    }
                    Text(
                        text = updatedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FilledTonalButton(
                onClick = onRefreshRates,
                enabled = !isRefreshingRates,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isRefreshingRates) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_fx_refreshing))
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_fx_refresh_now))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = stringResource(R.string.settings_fx_manual_header),
                style = MaterialTheme.typography.titleSmall,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = cnyInput,
                    onValueChange = { cnyInput = sanitizeRateInput(it) },
                    label = { Text("1 HKD = ? CNY") },
                    placeholder = { Text(String.format(Locale.US, "%.2f", effectiveCny)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = mopInput,
                    onValueChange = { mopInput = sanitizeRateInput(it) },
                    label = { Text("1 HKD = ? MOP") },
                    placeholder = { Text(String.format(Locale.US, "%.2f", effectiveMop)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onSaveManualRates(cnyInput, mopInput) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.settings_fx_apply_manual))
                }
                OutlinedButton(
                    onClick = {
                        cnyInput = ""
                        mopInput = ""
                        onClearManualRates()
                    },
                    enabled = ratesSnapshot.isManualOverride || cnyInput.isNotEmpty() || mopInput.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.settings_fx_clear_manual))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageAndAlertPreferencesCard(
    language: AppLanguage,
    pollIntervalMinutes: Int,
    leadFirstMinutes: Int,
    leadSecondMinutes: Int,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectPollInterval: (Int) -> Unit,
    onSelectFlashSaleLeads: (Int, Int) -> Unit,
) {
    val pollOptions = remember {
        listOf(
            30 to R.string.settings_poll_30m,
            60 to R.string.settings_poll_1h,
            180 to R.string.settings_poll_3h,
            360 to R.string.settings_poll_6h,
        )
    }
    val leadPresets = remember {
        listOf(
            (15 to 2) to R.string.settings_lead_15_2,
            (30 to 5) to R.string.settings_lead_30_5,
            (10 to 1) to R.string.settings_lead_10_1,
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
            SettingsSectionHeader(
                icon = Icons.Filled.Language,
                title = stringResource(R.string.settings_lang_alert_title),
                subtitle = stringResource(R.string.settings_lang_alert_subtitle),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppLanguage.entries.forEach { option ->
                        FilterChip(
                            selected = language == option,
                            onClick = { onSelectLanguage(option) },
                            label = { Text(option.localizedName()) },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_poll_interval),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    pollOptions.forEach { (minutes, labelRes) ->
                        FilterChip(
                            selected = pollIntervalMinutes == minutes,
                            onClick = { onSelectPollInterval(minutes) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_alarm_leads),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                ) {
                    Text(
                        text = stringResource(
                            R.string.settings_alarm_leads_banner,
                            leadFirstMinutes,
                            leadSecondMinutes,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    leadPresets.forEach { (pair, labelRes) ->
                        val selected = leadFirstMinutes == pair.first && leadSecondMinutes == pair.second
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFlashSaleLeads(pair.first, pair.second) },
                            label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HyperOsKeepAliveGuideCard(
    status: SystemPermissionStatus,
    onOpenBatterySettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
) {
    val checklistSteps = remember {
        listOf(
            R.string.settings_hyperos_step1_title to R.string.settings_hyperos_step1_desc,
            R.string.settings_hyperos_step2_title to R.string.settings_hyperos_step2_desc,
            R.string.settings_hyperos_step3_title to R.string.settings_hyperos_step3_desc,
            R.string.settings_hyperos_step4_title to R.string.settings_hyperos_step4_desc,
        )
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (status.notificationsGranted && status.exactAlarmsAllowed && status.ignoringBatteryOptimizations) {
                UoDealTeal.copy(alpha = 0.55f)
            } else {
                UoAlertOrange.copy(alpha = 0.55f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSectionHeader(
                icon = Icons.Filled.PhoneAndroid,
                title = stringResource(R.string.settings_hyperos_title),
                subtitle = stringResource(R.string.settings_hyperos_subtitle),
                trailing = if (status.isXiaomiDevice) {
                    {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = UoAlertOrange.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_xiaomi_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = UoAlertOrange,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                } else {
                    null
                },
            )

            // Live system permission status badges
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PermissionStatusRow(
                    label = stringResource(R.string.settings_perm_notif),
                    granted = status.notificationsGranted,
                    grantedText = stringResource(R.string.settings_perm_notif_ok),
                    deniedText = stringResource(R.string.settings_perm_notif_no),
                )
                PermissionStatusRow(
                    label = stringResource(R.string.settings_perm_alarm),
                    granted = status.exactAlarmsAllowed,
                    grantedText = stringResource(R.string.settings_perm_alarm_ok),
                    deniedText = stringResource(R.string.settings_perm_alarm_no),
                )
                PermissionStatusRow(
                    label = stringResource(R.string.settings_perm_battery),
                    granted = status.ignoringBatteryOptimizations,
                    grantedText = stringResource(R.string.settings_perm_battery_ok),
                    deniedText = stringResource(R.string.settings_perm_battery_no),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4-step HyperOS/MIUI checklist
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.settings_hyperos_checklist),
                    style = MaterialTheme.typography.titleSmall,
                )
                checklistSteps.forEach { (stepTitleRes, stepDescRes) ->
                    Column(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(
                            text = stringResource(stepTitleRes),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(stepDescRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Direct system intent shortcuts (2x2 button grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_btn_battery), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onOpenExactAlarmSettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_btn_exact_alarm), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_btn_notif), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenAppDetailsSettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsApplications,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.settings_btn_app_details), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    grantedText: String,
    deniedText: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = if (granted) UoDealTeal else UoWarningAmber,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (granted) grantedText else deniedText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (granted) UoDealTeal else UoAlertOrange,
            )
        }
    }
}

@Composable
private fun LocalBackupAndRestoreCard(
    isBusy: Boolean,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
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
            SettingsSectionHeader(
                icon = Icons.Filled.Backup,
                title = stringResource(R.string.settings_backup_title),
                subtitle = stringResource(R.string.settings_backup_subtitle),
            )

            Text(
                text = stringResource(R.string.settings_backup_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onExportBackup,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Backup,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_export_json))
                }

                OutlinedButton(
                    onClick = onImportBackup,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_import_restore))
                }
            }
        }
    }
}

@Composable
private fun CloudCompanionCard(
    state: CloudCompanionState,
    onConfigure: () -> Unit,
    onToggleCloudSync: (Boolean) -> Unit,
    onToggleCloudFareProxy: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onTriggerCloudSync: () -> Unit,
) {
    val isReady = state.baseUrl.isNotBlank() && state.isTokenConfigured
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
            SettingsSectionHeader(
                icon = Icons.Filled.CloudSync,
                title = stringResource(R.string.settings_cloud_title),
                subtitle = stringResource(R.string.settings_cloud_subtitle),
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isReady) {
                            UoDealTeal.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ) {
                        Text(
                            text = stringResource(
                                if (isReady) {
                                    R.string.settings_cloud_status_ready
                                } else {
                                    R.string.settings_cloud_status_unconfigured
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isReady) {
                                UoDealTeal
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                },
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                        Text(
                            text = state.baseUrl.ifBlank { stringResource(R.string.settings_cloud_status_unconfigured) },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.isTokenConfigured && !state.maskedTokenHint.isNullOrBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.settings_apikey_configured,
                                    state.maskedTokenHint,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = UoDealTeal,
                            )
                        }
                    }
                    TextButton(onClick = onConfigure) {
                        Text(
                            stringResource(
                                if (isReady) {
                                    R.string.settings_apikey_edit
                                } else {
                                    R.string.settings_apikey_configure
                                },
                            ),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_cloud_sync_switch_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.settings_cloud_sync_switch_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.cloudSyncEnabled,
                    onCheckedChange = onToggleCloudSync,
                    enabled = isReady,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_cloud_fare_proxy_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.settings_cloud_fare_proxy_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.cloudFareProxyEnabled,
                    onCheckedChange = onToggleCloudFareProxy,
                    enabled = isReady,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = isReady && !state.isTesting,
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(R.string.settings_cloud_test_btn),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onTriggerCloudSync,
                    enabled = isReady && !state.isTriggeringSync,
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.isTriggeringSync) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(R.string.settings_cloud_trigger_sync_btn),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudCompanionConfigDialog(
    currentBaseUrl: String,
    isTokenConfigured: Boolean,
    maskedTokenHint: String?,
    onSave: (String, String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var urlInput by rememberSaveable { mutableStateOf(currentBaseUrl) }
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_cloud_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.settings_cloud_url_label)) },
                    placeholder = { Text(stringResource(R.string.settings_cloud_url_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.settings_cloud_token_label)) },
                    placeholder = {
                        Text(
                            if (isTokenConfigured && !maskedTokenHint.isNullOrBlank()) {
                                stringResource(R.string.settings_cloud_token_keep_hint, maskedTokenHint)
                            } else {
                                stringResource(R.string.settings_cloud_token_placeholder)
                            },
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showToken) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(urlInput, tokenInput) },
                enabled = urlInput.isNotBlank() && (tokenInput.isNotBlank() || isTokenConfigured),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentBaseUrl.isNotBlank() || isTokenConfigured) {
                    TextButton(onClick = onClear) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

@Composable
private fun SecureApiKeyVaultCard(
    statuses: List<ApiKeyStatus>,
    onConfigureSlot: (ApiKeySlot) -> Unit,
    onClearSlot: (ApiKeySlot) -> Unit,
) {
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
            SettingsSectionHeader(
                icon = Icons.Filled.Security,
                title = stringResource(R.string.settings_apikey_title),
                subtitle = stringResource(R.string.settings_apikey_subtitle),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                statuses.forEach { status ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                        text = status.slot.localizedTitle(),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Text(
                                            text = status.slot.milestoneTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = status.slot.localizedSubtitle(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (status.isConfigured) {
                                            UoDealTeal.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    ) {
                                        Text(
                                            text = if (status.isConfigured) {
                                                stringResource(
                                                    R.string.settings_apikey_configured,
                                                    status.maskedHint.orEmpty(),
                                                ).trim()
                                            } else {
                                                stringResource(R.string.settings_apikey_unconfigured)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (status.isConfigured) {
                                                UoDealTeal
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (status.isConfigured) {
                                    IconButton(onClick = { onClearSlot(status.slot) }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = stringResource(R.string.settings_apikey_clear_cd),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                TextButton(onClick = { onConfigureSlot(status.slot) }) {
                                    Text(
                                        stringResource(
                                            if (status.isConfigured) {
                                                R.string.settings_apikey_edit
                                            } else {
                                                R.string.settings_apikey_configure
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.settings_apikey_security_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApiKeyEditDialog(
    slot: ApiKeySlot,
    isCurrentlyConfigured: Boolean,
    maskedHint: String?,
    currentAiProtocol: AiProviderProtocol,
    currentAiBaseUrl: String,
    currentAiModel: String,
    onSave: (String) -> Unit,
    onSaveAiConfig: (String, AiProviderProtocol, String, String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by rememberSaveable(slot) { mutableStateOf("") }
    var showPlainText by rememberSaveable(slot) { mutableStateOf(false) }
    var selectedProtocol by rememberSaveable(slot) { mutableStateOf(currentAiProtocol) }
    var baseUrlInput by rememberSaveable(slot) { mutableStateOf(currentAiBaseUrl) }
    var modelInput by rememberSaveable(slot) { mutableStateOf(currentAiModel) }

    val isAiSlot = slot == ApiKeySlot.AI_PARSER
    val defaultBaseUrlHint = if (selectedProtocol == AiProviderProtocol.GEMINI) {
        AiPromoAndBookingParser.DEFAULT_GEMINI_BASE_URL
    } else {
        AiPromoAndBookingParser.DEFAULT_OPENAI_BASE_URL
    }
    val defaultModelHint = if (selectedProtocol == AiProviderProtocol.GEMINI) {
        AiPromoAndBookingParser.DEFAULT_GEMINI_MODEL
    } else {
        AiPromoAndBookingParser.DEFAULT_OPENAI_MODEL
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_apikey_dialog_title, slot.localizedTitle())) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = slot.localizedSubtitle(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isCurrentlyConfigured && !maskedHint.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.settings_apikey_dialog_saved_hint, maskedHint),
                        style = MaterialTheme.typography.labelMedium,
                        color = UoDealTeal,
                    )
                }
                if (isAiSlot) {
                    Text(
                        text = stringResource(R.string.settings_ai_protocol_label),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AiProviderProtocol.entries.forEach { protocol ->
                            FilterChip(
                                selected = selectedProtocol == protocol,
                                onClick = { selectedProtocol = protocol },
                                label = { Text(protocol.localizedLabel()) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = {
                        Text(
                            if (isAiSlot && isCurrentlyConfigured) {
                                stringResource(R.string.settings_ai_key_optional_update)
                            } else {
                                "API Key / Token"
                            },
                        )
                    },
                    placeholder = { Text(slot.localizedPlaceholder()) },
                    singleLine = true,
                    visualTransformation = if (showPlainText) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPlainText = !showPlainText }) {
                            Icon(
                                imageVector = if (showPlainText) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = stringResource(
                                    if (showPlainText) {
                                        R.string.settings_apikey_hide_cd
                                    } else {
                                        R.string.settings_apikey_show_cd
                                    },
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isAiSlot) {
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text(stringResource(R.string.settings_ai_base_url_label)) },
                        placeholder = { Text(defaultBaseUrlHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        label = { Text(stringResource(R.string.settings_ai_model_label)) },
                        placeholder = { Text(defaultModelHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isAiSlot) {
                        onSaveAiConfig(inputText, selectedProtocol, baseUrlInput, modelInput)
                    } else {
                        onSave(inputText)
                    }
                },
                enabled = inputText.isNotBlank() || (isAiSlot && isCurrentlyConfigured),
            ) {
                Text(stringResource(R.string.settings_apikey_save_btn))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isCurrentlyConfigured) {
                    TextButton(onClick = onClear) {
                        Text(
                            stringResource(R.string.settings_apikey_clear_btn),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

private fun formatEpochMillis(epochMs: Long): String {
    if (epochMs <= 0L) return "-"
    return runCatching {
        DATE_TIME_FORMATTER.format(
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
        )
    }.getOrDefault("-")
}

private fun sanitizeRateInput(raw: String): String {
    val builder = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            builder.append(ch)
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            builder.append(ch)
        }
    }
    return builder.toString().take(8)
}

private fun buildAppDetailsIntent(context: Context): Intent = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.parse("package:${context.packageName}"),
).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun openBatteryOptimizationSettings(
    context: Context,
    onError: (UiText) -> Unit,
) {
    val hasDirectPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
    ) == PackageManager.PERMISSION_GRANTED

    val candidates = buildList {
        if (hasDirectPermission) {
            add(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        add(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        add(buildAppDetailsIntent(context))
    }
    launchFirstWorkingIntent(context, candidates, UiText.StringResource(R.string.settings_err_open_battery), onError)
}

private fun openExactAlarmSettings(
    context: Context,
    onError: (UiText) -> Unit,
) {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        add(buildAppDetailsIntent(context))
    }
    launchFirstWorkingIntent(context, candidates, UiText.StringResource(R.string.settings_err_open_alarm), onError)
}

private fun openAppNotificationSettings(
    context: Context,
    onError: (UiText) -> Unit,
) {
    val candidates = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        buildAppDetailsIntent(context),
    )
    launchFirstWorkingIntent(context, candidates, UiText.StringResource(R.string.settings_err_open_notif), onError)
}

private fun openNotificationListenerSettings(
    context: Context,
    onError: (UiText) -> Unit,
) {
    val candidates = listOf(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        buildAppDetailsIntent(context),
    )
    launchFirstWorkingIntent(context, candidates, UiText.StringResource(R.string.settings_err_open_notif), onError)
}

private fun openAppDetailsSettings(
    context: Context,
    onError: (UiText) -> Unit,
) {
    launchFirstWorkingIntent(
        context = context,
        candidates = listOf(buildAppDetailsIntent(context)),
        fallbackError = UiText.StringResource(R.string.settings_err_open_details),
        onError = onError,
    )
}

private fun launchFirstWorkingIntent(
    context: Context,
    candidates: List<Intent>,
    fallbackError: UiText,
    onError: (UiText) -> Unit,
) {
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Try the next safer fallback intent.
        }
    }
    onError(fallbackError)
}
