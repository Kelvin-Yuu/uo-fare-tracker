package com.kelvinyuu.uofaretracker.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.parser.BackupImportResult
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferences
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import com.kelvinyuu.uofaretracker.data.repository.TripRepository
import com.kelvinyuu.uofaretracker.worker.PromoSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ApiKeySlot(
    val storeKey: String,
    val title: String,
    val subtitle: String,
    val milestoneTag: String,
    val placeholder: String,
) {
    SERP_API(
        storeKey = SecureKeyStore.KEY_SERP_API,
        title = "SerpApi (Google Flights)",
        subtitle = "实时航班查价与 UO 筛选 · 免费 250 次/月",
        milestoneTag = "M2",
        placeholder = "输入 SerpApi API Key",
    ),
    SEARCH_API(
        storeKey = SecureKeyStore.KEY_SEARCH_API,
        title = "SearchApi.io (Google Flights)",
        subtitle = "实时查价 + 价格日历 · 免费 100 次/月",
        milestoneTag = "M2",
        placeholder = "输入 SearchApi.io API Key",
    ),
    TRAVELPAYOUTS(
        storeKey = SecureKeyStore.KEY_TRAVELPAYOUTS,
        title = "Travelpayouts Data API",
        subtitle = "免费月历低价缓存接口（灵活日期窗口）",
        milestoneTag = "M2",
        placeholder = "输入 Travelpayouts API Token",
    ),
    AI_PARSER(
        storeKey = SecureKeyStore.KEY_AI_API_KEY,
        title = "AI 海报智能解析 Key（可选）",
        subtitle = "Gemini / OpenAI 兼容接口，解析小红书/微信复杂活动海报",
        milestoneTag = "M3",
        placeholder = "输入 Gemini 或 OpenAI 兼容 API Key",
    ),
}

data class ApiKeyStatus(
    val slot: ApiKeySlot,
    val isConfigured: Boolean,
    val maskedHint: String? = null,
)

data class SystemPermissionStatus(
    val notificationsGranted: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val ignoringBatteryOptimizations: Boolean = false,
    val isXiaomiDevice: Boolean = false,
)

private data class SettingsLocalState(
    val isTestingSources: Boolean = false,
    val isRefreshingRates: Boolean = false,
    val isBackupBusy: Boolean = false,
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(),
    val apiKeyStatuses: List<ApiKeyStatus> = emptyList(),
    val pendingImportJson: String? = null,
)

data class SettingsUiState(
    val feedSources: List<FeedSourceEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val ratesSnapshot: ExchangeRatesSnapshot = ExchangeRatesSnapshot(
        ratesPerHkd = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
        updatedAtEpochMs = 0L,
        sourceLabel = ExchangeRateRepository.SOURCE_FALLBACK,
        isManualOverride = false,
    ),
    val isTestingSources: Boolean = false,
    val isRefreshingRates: Boolean = false,
    val isBackupBusy: Boolean = false,
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(),
    val apiKeyStatuses: List<ApiKeyStatus> = emptyList(),
    val hasPendingImportConfirmation: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val promoRepository: PromoRepository,
    private val tripRepository: TripRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
    private val secureKeyStore: SecureKeyStore,
    private val exactAlarmScheduler: ExactAlarmScheduler,
) : ViewModel() {

    private val localStateFlow = MutableStateFlow(
        SettingsLocalState(
            permissionStatus = readSystemPermissionStatus(),
            apiKeyStatuses = ApiKeySlot.entries.map { ApiKeyStatus(slot = it, isConfigured = false) },
        ),
    )

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        promoRepository.observeFeedSources(),
        exchangeRateRepository.observeRatesSnapshot(),
        userPreferencesStore.preferencesFlow,
        localStateFlow,
    ) { sources, ratesSnapshot, prefs, local ->
        SettingsUiState(
            feedSources = sources,
            preferences = prefs,
            ratesSnapshot = ratesSnapshot,
            isTestingSources = local.isTestingSources,
            isRefreshingRates = local.isRefreshingRates,
            isBackupBusy = local.isBackupBusy,
            permissionStatus = local.permissionStatus,
            apiKeyStatuses = local.apiKeyStatuses,
            hasPendingImportConfirmation = local.pendingImportJson != null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            permissionStatus = localStateFlow.value.permissionStatus,
            apiKeyStatuses = localStateFlow.value.apiKeyStatuses,
        ),
    )

    init {
        viewModelScope.launch {
            val statuses = withContext(Dispatchers.IO) { readApiKeyStatuses() }
            localStateFlow.update { it.copy(apiKeyStatuses = statuses) }
        }
    }

    fun refreshSystemPermissionStatus() {
        localStateFlow.update { it.copy(permissionStatus = readSystemPermissionStatus()) }
    }

    fun setFeedSourceEnabled(sourceId: Long, enabled: Boolean) {
        viewModelScope.launch {
            promoRepository.setFeedSourceEnabled(sourceId, enabled)
        }
    }

    fun setIncludePartnerOffers(include: Boolean) {
        viewModelScope.launch {
            userPreferencesStore.setIncludePartnerOffers(include)
            val status = if (include) "已开启合作周边优惠显示" else "已隐藏合作周边优惠，专注机票闪促"
            messageChannel.trySend(status)
        }
    }

    fun testAllFeedSources() {
        if (localStateFlow.value.isTestingSources) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isTestingSources = true) }
            try {
                val summary = promoRepository.syncAllEnabledSources(notifyNewDeals = false)
                val msg = when {
                    summary.sourcesChecked == 0 -> "当前没有已启用的数据源"
                    summary.sourcesFailed == 0 -> {
                        "源健康测试完成：${summary.sourcesSucceeded}/${summary.sourcesChecked} 正常，新增 ${summary.newDealsInserted} 条资讯"
                    }
                    else -> {
                        "测试完成：${summary.sourcesSucceeded} 正常，${summary.sourcesFailed} 异常，新增 ${summary.newDealsInserted} 条"
                    }
                }
                messageChannel.trySend(msg)
            } catch (e: Exception) {
                messageChannel.trySend("测试数据源失败：${e.message ?: "请检查网络连接"}")
            } finally {
                localStateFlow.update { it.copy(isTestingSources = false) }
            }
        }
    }

    fun setPrimaryCurrency(currency: CurrencyCode) {
        viewModelScope.launch {
            userPreferencesStore.setPrimaryCurrency(currency)
        }
    }

    fun refreshExchangeRatesNow() {
        if (localStateFlow.value.isRefreshingRates) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isRefreshingRates = true) }
            try {
                val snapshot = exchangeRateRepository.refreshIfStale(force = true)
                val cny = snapshot.ratesPerHkd[CurrencyCode.CNY] ?: ExchangeRateConverter.DEFAULT_CNY_PER_HKD
                val mop = snapshot.ratesPerHkd[CurrencyCode.MOP] ?: ExchangeRateConverter.DEFAULT_MOP_PER_HKD
                val note = if (snapshot.isManualOverride) {
                    "已更新网络缓存汇率（当前仍优先使用手动汇率）"
                } else if (snapshot.sourceLabel == ExchangeRateRepository.SOURCE_OPEN_ER_API) {
                    String.format(Locale.US, "汇率更新成功：1 HKD = %.4f CNY / %.4f MOP", cny, mop)
                } else {
                    "网络获取受限，继续使用离线参考汇率"
                }
                messageChannel.trySend(note)
            } catch (e: Exception) {
                messageChannel.trySend("更新汇率失败：${e.message ?: "网络异常"}")
            } finally {
                localStateFlow.update { it.copy(isRefreshingRates = false) }
            }
        }
    }

    fun saveManualExchangeRates(cnyRaw: String, mopRaw: String) {
        val cny = cnyRaw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        val mop = mopRaw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()

        if (cnyRaw.isNotBlank() && (cny == null || !cny.isFinite() || cny <= 0.0)) {
            messageChannel.trySend("请输入大于 0 的 CNY 汇率（例如 0.92）")
            return
        }
        if (mopRaw.isNotBlank() && (mop == null || !mop.isFinite() || mop <= 0.0)) {
            messageChannel.trySend("请输入大于 0 的 MOP 汇率（例如 1.03）")
            return
        }
        if (cny == null && mop == null) {
            messageChannel.trySend("请至少填写一项手动汇率，或点击「恢复自动汇率」")
            return
        }

        viewModelScope.launch {
            exchangeRateRepository.setManualOverride(cnyPerHkd = cny, mopPerHkd = mop)
            messageChannel.trySend("已启用手动固定汇率")
        }
    }

    fun clearManualExchangeRates() {
        viewModelScope.launch {
            exchangeRateRepository.clearManualOverride()
            messageChannel.trySend("已恢复自动汇率")
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            userPreferencesStore.setLanguage(language)
            messageChannel.trySend("语言已切换为「${language.displayName}」")
        }
    }

    fun setPollIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            userPreferencesStore.setPollIntervalMinutes(minutes)
            runCatching {
                PromoSyncWorker.schedulePeriodicSync(
                    workManager = WorkManager.getInstance(appContext),
                    intervalMinutes = minutes.toLong(),
                    replaceExisting = true,
                )
            }
            val label = when {
                minutes < 60 -> "$minutes 分钟"
                minutes % 60 == 0 -> "${minutes / 60} 小时"
                else -> "$minutes 分钟"
            }
            messageChannel.trySend("后台同步周期已更新为每 $label")
        }
    }

    fun setFlashSaleLeadMinutes(firstMinutes: Int, secondMinutes: Int) {
        viewModelScope.launch {
            userPreferencesStore.setFlashSaleLeadMinutes(firstMinutes, secondMinutes)
            messageChannel.trySend("抢票闹钟提前提醒已设为开抢前 $firstMinutes 分钟 + $secondMinutes 分钟")
        }
    }

    fun exportBackupToUri(uri: Uri) {
        if (localStateFlow.value.isBackupBusy) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isBackupBusy = true) }
            try {
                val jsonPayload = tripRepository.exportBackupJson()
                withContext(Dispatchers.IO) {
                    val outStream = appContext.contentResolver.openOutputStream(uri)
                        ?: throw IOException("无法打开目标文件进行写入")
                    outStream.use { stream ->
                        stream.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                }
                messageChannel.trySend("备份导出成功（不含加密 API Key）")
            } catch (e: Exception) {
                messageChannel.trySend("导出备份失败：${e.message ?: "文件写入错误"}")
            } finally {
                localStateFlow.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun loadBackupForImport(uri: Uri) {
        if (localStateFlow.value.isBackupBusy) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isBackupBusy = true) }
            try {
                val rawJson = withContext(Dispatchers.IO) {
                    val inStream = appContext.contentResolver.openInputStream(uri)
                        ?: throw IOException("无法读取所选文件")
                    inStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                if (rawJson.isBlank()) {
                    messageChannel.trySend("所选备份文件内容为空")
                } else {
                    localStateFlow.update { it.copy(pendingImportJson = rawJson) }
                }
            } catch (e: Exception) {
                messageChannel.trySend("读取备份文件失败：${e.message ?: "文件读取错误"}")
            } finally {
                localStateFlow.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun dismissPendingImport() {
        localStateFlow.update { it.copy(pendingImportJson = null) }
    }

    fun confirmImportBackup(replaceExisting: Boolean) {
        val rawJson = localStateFlow.value.pendingImportJson ?: return
        viewModelScope.launch {
            localStateFlow.update {
                it.copy(pendingImportJson = null, isBackupBusy = true)
            }
            try {
                when (val result = tripRepository.importBackupJson(rawJson, replaceExisting = replaceExisting)) {
                    is BackupImportResult.Success -> {
                        val p = result.payload
                        val modeLabel = if (replaceExisting) "覆盖恢复" else "合并导入"
                        messageChannel.trySend(
                            "${modeLabel}成功：${p.orders.size} 笔行程、${p.segments.size} 段航班、${p.feedSources.size} 个数据源",
                        )
                    }
                    is BackupImportResult.Invalid -> {
                        messageChannel.trySend("恢复失败：${result.reason}")
                    }
                }
            } catch (e: Exception) {
                messageChannel.trySend("恢复失败：${e.message ?: "写入数据库异常"}")
            } finally {
                localStateFlow.update { it.copy(isBackupBusy = false) }
            }
        }
    }

    fun saveApiKey(slot: ApiKeySlot, rawValue: String) {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            clearApiKey(slot)
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                secureKeyStore.putSecret(slot.storeKey, trimmed)
            }
            localStateFlow.update { it.copy(apiKeyStatuses = readApiKeyStatuses()) }
            messageChannel.trySend("${slot.title} 已使用 AES-GCM 加密保存")
        }
    }

    fun clearApiKey(slot: ApiKeySlot) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                secureKeyStore.removeSecret(slot.storeKey)
            }
            localStateFlow.update { it.copy(apiKeyStatuses = readApiKeyStatuses()) }
            messageChannel.trySend("已清除 ${slot.title}")
        }
    }

    fun notifyMessage(message: String) {
        messageChannel.trySend(message)
    }

    private fun readSystemPermissionStatus(): SystemPermissionStatus {
        val notifRuntimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notifEnabled = notifRuntimeGranted &&
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()

        val exactAllowed = exactAlarmScheduler.canScheduleExactAlarms()

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = runCatching {
            powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        }.getOrDefault(false)

        val manufacturer = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.US)
        val isXiaomi = manufacturer.contains("xiaomi") ||
            manufacturer.contains("redmi") ||
            manufacturer.contains("poco")

        return SystemPermissionStatus(
            notificationsGranted = notifEnabled,
            exactAlarmsAllowed = exactAllowed,
            ignoringBatteryOptimizations = ignoringBattery,
            isXiaomiDevice = isXiaomi,
        )
    }

    private fun readApiKeyStatuses(): List<ApiKeyStatus> {
        return ApiKeySlot.entries.map { slot ->
            val secret = runCatching { secureKeyStore.getSecret(slot.storeKey) }.getOrNull()
            val configured = !secret.isNullOrBlank()
            val masked = if (configured) {
                val safe = secret.orEmpty()
                if (safe.length >= 6) "••••${safe.takeLast(4)}" else "••••"
            } else {
                null
            }
            ApiKeyStatus(
                slot = slot,
                isConfigured = configured,
                maskedHint = masked,
            )
        }
    }
}
