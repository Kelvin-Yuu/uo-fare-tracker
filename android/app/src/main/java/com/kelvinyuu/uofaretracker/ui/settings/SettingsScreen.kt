package com.kelvinyuu.uofaretracker.ui.settings

import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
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
            snackbarHostState.showSnackbar(message)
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
        onTestAllSources = viewModel::testAllFeedSources,
        onToggleIncludePartnerOffers = viewModel::setIncludePartnerOffers,
        onSelectPrimaryCurrency = viewModel::setPrimaryCurrency,
        onRefreshRates = viewModel::refreshExchangeRatesNow,
        onSaveManualRates = viewModel::saveManualExchangeRates,
        onClearManualRates = viewModel::clearManualExchangeRates,
        onSelectLanguage = { language ->
            viewModel.setAppLanguage(language)
            applyPerAppLocale(context, language)
        },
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
                viewModel.notifyMessage("未找到可用的系统文件保存器")
            }
        },
        onImportBackup = {
            try {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            } catch (_: Exception) {
                viewModel.notifyMessage("未找到可用的系统文件选择器")
            }
        },
        onConfirmImport = viewModel::confirmImportBackup,
        onDismissImportDialog = viewModel::dismissPendingImport,
        onSaveApiKey = viewModel::saveApiKey,
        onClearApiKey = viewModel::clearApiKey,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    uiState: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onToggleFeedSource: (Long, Boolean) -> Unit,
    onTestAllSources: () -> Unit,
    onToggleIncludePartnerOffers: (Boolean) -> Unit,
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
    onClearApiKey: (ApiKeySlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingApiKeySlot by remember { mutableStateOf<ApiKeySlot?>(null) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "采集与设置",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "数据源健康 · 汇率 · HyperOS 保活 · 备份与密钥",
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
                    onTestAllSources = onTestAllSources,
                    onToggleIncludePartner = onToggleIncludePartnerOffers,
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
            title = { Text("选择数据恢复方式") },
            text = {
                Text(
                    "已读取 JSON 备份文件。请选择「合并导入」（保留当前行程与订阅源并追加备份）或「覆盖恢复」（清空现有行程/源后再导入）。",
                )
            },
            confirmButton = {
                Button(onClick = { onConfirmImport(false) }) {
                    Text("合并导入（推荐）")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDismissImportDialog) {
                        Text("取消")
                    }
                    TextButton(onClick = { onConfirmImport(true) }) {
                        Text(
                            text = "覆盖恢复",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )
    }

    val activeSlot = editingApiKeySlot
    if (activeSlot != null) {
        val currentStatus = uiState.apiKeyStatuses.firstOrNull { it.slot == activeSlot }
        ApiKeyEditDialog(
            slot = activeSlot,
            isCurrentlyConfigured = currentStatus?.isConfigured == true,
            maskedHint = currentStatus?.maskedHint,
            onSave = { value ->
                onSaveApiKey(activeSlot, value)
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
                title = "数据源健康看板",
                subtitle = "香港快运官方繁/简活动页、媒体中心与出行通告",
            )

            if (sources.isEmpty()) {
                Text(
                    text = "正在初始化默认官方采集源…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { source ->
                        FeedSourceRow(
                            source = source,
                            onToggle = { enabled -> onToggleSource(source.id, enabled) },
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onTestAllSources,
                enabled = !isTestingSources,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isTestingSources) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在测试全部已启用源…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("立即测试全部源")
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
                        text = "显示合作周边优惠（Klook/保险/信用卡）",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "默认关闭，仅聚焦机票闪促、新航线与重要出行通告",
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
    onToggle: (Boolean) -> Unit,
) {
    val (statusLabel, statusBg, statusFg) = when {
        !source.enabled -> Triple(
            "已停用",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        source.consecutiveFailures > 0 || !source.lastError.isNullOrBlank() -> Triple(
            "异常 (${source.consecutiveFailures.coerceAtLeast(1)}次)",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        source.lastSuccessAtEpochMs != null -> Triple(
            "正常",
            UoDealTeal.copy(alpha = 0.16f),
            UoDealTeal,
        )
        else -> Triple(
            "待首次同步",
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
                        text = source.name,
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
                    "上次检查：${formatEpochMillis(it)}"
                } ?: "尚未执行同步"
                Text(
                    text = syncTimeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!source.lastError.isNullOrBlank() && source.enabled) {
                    Text(
                        text = "错误：${source.lastError}",
                        style = MaterialTheme.typography.labelSmall,
                        color = UoDangerRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = source.enabled,
                onCheckedChange = onToggle,
            )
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
        ratesSnapshot.isManualOverride -> "手动固定汇率"
        ratesSnapshot.sourceLabel == ExchangeRateRepository.SOURCE_OPEN_ER_API -> "open.er-api.com 每日缓存"
        else -> "离线默认参考汇率"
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
                title = "币种与汇率管理",
                subtitle = "默认以人民币显示，随时切换港币 / 澳门元",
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
                            text = "${currency.displayNameZhHans} ${currency.name}",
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
                            text = "当前生效汇率",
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
                        "缓存更新时间：${formatEpochMillis(ratesSnapshot.updatedAtEpochMs)}"
                    } else {
                        "尚未联网拉取汇率，当前使用内置安全默认值"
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
                    Text("正在从 open.er-api.com 更新…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("立即更新汇率")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "手动固定汇率覆盖（可选）",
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
                    Text("应用手动汇率")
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
                    Text("恢复自动汇率")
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
            30 to "30 分钟",
            60 to "1 小时",
            180 to "3 小时",
            360 to "6 小时",
        )
    }
    val leadPresets = remember {
        listOf(
            (15 to 2) to "开抢前 15 分钟 + 2 分钟（推荐）",
            (30 to 5) to "开抢前 30 分钟 + 5 分钟",
            (10 to 1) to "开抢前 10 分钟 + 1 分钟",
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
                title = "语言与提醒偏好",
                subtitle = "应用显示语言、后台同步频率与闪促双闹钟提前量",
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "应用语言",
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
                            label = { Text(option.displayName) },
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
                        text = "后台自动采集周期",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    pollOptions.forEach { (minutes, label) ->
                        FilterChip(
                            selected = pollIntervalMinutes == minutes,
                            onClick = { onSelectPollInterval(minutes) },
                            label = { Text(label) },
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
                        text = "抢票精准闹钟提前提醒",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                ) {
                    Text(
                        text = "当前策略：开抢前 $leadFirstMinutes 分钟 + $leadSecondMinutes 分钟 双重精准响铃提醒",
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
                    leadPresets.forEach { (pair, label) ->
                        val selected = leadFirstMinutes == pair.first && leadSecondMinutes == pair.second
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFlashSaleLeads(pair.first, pair.second) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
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
            "1. 省电策略设为「无限制」" to "防止 HyperOS/MIUI 后台冻结导致定时采集与提醒延迟",
            "2. 开启应用「自启动」" to "设备重启或系统清理后自动恢复抢票与 T-48h 值机闹钟",
            "3. 允许「精准闹钟」与「悬浮通知」" to "确保开抢前 15 分钟 / 2 分钟准时响铃与横幅弹出",
            "4. 多任务界面「锁定卡片」" to "在最近任务中长按或下拉锁定本应用，防止一键清理误杀",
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
                title = "小米 HyperOS / MIUI 后台保活与精准提醒",
                subtitle = "实时检测系统权限状态，保障抢票与值机闹钟准时到达",
                trailing = if (status.isXiaomiDevice) {
                    {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = UoAlertOrange.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "小米设备",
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
                    label = "系统通知权限 (POST_NOTIFICATIONS)",
                    granted = status.notificationsGranted,
                    grantedText = "已允许",
                    deniedText = "未开启（无法弹出提醒）",
                )
                PermissionStatusRow(
                    label = "精准闹钟权限 (SCHEDULE_EXACT_ALARM)",
                    granted = status.exactAlarmsAllowed,
                    grantedText = "已授权",
                    deniedText = "未授权（闹钟可能延迟）",
                )
                PermissionStatusRow(
                    label = "电池优化白名单 (忽略电池优化)",
                    granted = status.ignoringBatteryOptimizations,
                    grantedText = "无限制",
                    deniedText = "受省电限制（建议放行）",
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4-step HyperOS/MIUI checklist
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "HyperOS / MIUI 推荐保活清单",
                    style = MaterialTheme.typography.titleSmall,
                )
                checklistSteps.forEach { (stepTitle, stepDesc) ->
                    Column(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(
                            text = stepTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stepDesc,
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
                        Text("电池无限制", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        Text("精准闹钟", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        Text("通知与悬浮", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        Text("自启动/详情", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                title = "本地数据备份与恢复",
                subtitle = "纯本地离线管理，支持导出/导入行程、订阅源与追踪航线 JSON",
            )

            Text(
                text = "无需登录账号，所有数据均保存在本机 Room 数据库中。更换手机或重装前可一键导出 JSON 备份文件，随时无损恢复。",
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
                    Text("导出 JSON")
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
                    Text("导入恢复")
                }
            }
        }
    }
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
                title = "API Key 安全配置预留区",
                subtitle = "M2/M3 Ready · Android Keystore AES-256-GCM 本机加密",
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
                                        text = status.slot.title,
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
                                    text = status.slot.subtitle,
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
                                                "已配置 ${status.maskedHint.orEmpty()}".trim()
                                            } else {
                                                "未配置"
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
                                            contentDescription = "清除密钥",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                TextButton(onClick = { onConfigureSlot(status.slot) }) {
                                    Text(if (status.isConfigured) "修改" else "配置")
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
                    text = "所有密钥仅在本机加密保存，绝不上传第三方服务器，也不会被写入 JSON 备份文件。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ApiKeyEditDialog(
    slot: ApiKeySlot,
    isCurrentlyConfigured: Boolean,
    maskedHint: String?,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by rememberSaveable(slot) { mutableStateOf("") }
    var showPlainText by rememberSaveable(slot) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配置 ${slot.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = slot.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isCurrentlyConfigured && !maskedHint.isNullOrBlank()) {
                    Text(
                        text = "当前已加密保存：$maskedHint（输入新密钥将直接覆盖）",
                        style = MaterialTheme.typography.labelMedium,
                        color = UoDealTeal,
                    )
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("API Key / Token") },
                    placeholder = { Text(slot.placeholder) },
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
                                contentDescription = if (showPlainText) "隐藏密钥" else "显示密钥",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(inputText) },
                enabled = inputText.isNotBlank(),
            ) {
                Text("加密保存")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isCurrentlyConfigured) {
                    TextButton(onClick = onClear) {
                        Text("清除密钥", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        },
    )
}

private fun formatEpochMillis(epochMs: Long): String {
    if (epochMs <= 0L) return "未知"
    return runCatching {
        DATE_TIME_FORMATTER.format(
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()),
        )
    }.getOrDefault("未知")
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

private fun applyPerAppLocale(context: Context, language: AppLanguage) {
    val tag = when (language) {
        AppLanguage.ZH_HANS -> "zh-CN"
        AppLanguage.ZH_HANT -> "zh-HK"
        AppLanguage.EN -> "en"
        AppLanguage.SYSTEM -> ""
    }
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            localeManager?.applicationLocales = if (tag.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
        } else {
            val locales = if (tag.isEmpty()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}

private fun buildAppDetailsIntent(context: Context): Intent = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.parse("package:${context.packageName}"),
).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun openBatteryOptimizationSettings(
    context: Context,
    onError: (String) -> Unit,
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
    launchFirstWorkingIntent(context, candidates, "无法自动打开电池优化页面，请手动在系统设置中放行", onError)
}

private fun openExactAlarmSettings(
    context: Context,
    onError: (String) -> Unit,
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
    launchFirstWorkingIntent(context, candidates, "当前系统无需或不支持单独配置精准闹钟页面", onError)
}

private fun openAppNotificationSettings(
    context: Context,
    onError: (String) -> Unit,
) {
    val candidates = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        buildAppDetailsIntent(context),
    )
    launchFirstWorkingIntent(context, candidates, "无法打开通知设置页，请在系统设置中检查应用通知", onError)
}

private fun openAppDetailsSettings(
    context: Context,
    onError: (String) -> Unit,
) {
    launchFirstWorkingIntent(
        context = context,
        candidates = listOf(buildAppDetailsIntent(context)),
        fallbackError = "无法打开应用详情设置页",
        onError = onError,
    )
}

private fun launchFirstWorkingIntent(
    context: Context,
    candidates: List<Intent>,
    fallbackError: String,
    onError: (String) -> Unit,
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
