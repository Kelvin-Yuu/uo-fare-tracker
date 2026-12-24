package com.kelvinyuu.uofaretracker.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.parser.BackupImportResult
import com.kelvinyuu.uofaretracker.core.preferences.SecureKeyStore
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferences
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRatesSnapshot
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import com.kelvinyuu.uofaretracker.data.repository.TripRepository
import com.kelvinyuu.uofaretracker.data.source.CloudAggregatorSourceAdapter
import com.kelvinyuu.uofaretracker.ui.common.UiText
import com.kelvinyuu.uofaretracker.ui.common.localizedName
import com.kelvinyuu.uofaretracker.ui.common.localizedTitle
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

data class CloudCompanionState(
    val baseUrl: String = "",
    val isTokenConfigured: Boolean = false,
    val maskedTokenHint: String? = null,
    val cloudSyncEnabled: Boolean = false,
    val cloudFareProxyEnabled: Boolean = false,
    val isTesting: Boolean = false,
    val isTriggeringSync: Boolean = false,
)

data class SystemPermissionStatus(
    val notificationsGranted: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val ignoringBatteryOptimizations: Boolean = false,
    val isXiaomiDevice: Boolean = false,
    val notificationAccessGranted: Boolean = false,
)

private data class SettingsLocalState(
    val isTestingSources: Boolean = false,
    val isRefreshingRates: Boolean = false,
    val isBackupBusy: Boolean = false,
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(),
    val apiKeyStatuses: List<ApiKeyStatus> = emptyList(),
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val pendingImportJson: String? = null,
    val cloudBaseUrl: String = "",
    val isCloudTokenConfigured: Boolean = false,
    val maskedCloudTokenHint: String? = null,
    val isTestingCloud: Boolean = false,
    val isTriggeringCloudSync: Boolean = false,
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
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val hasPendingImportConfirmation: Boolean = false,
    val cloudCompanion: CloudCompanionState = CloudCompanionState(),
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
    private val cloudAggregatorSourceAdapter: CloudAggregatorSourceAdapter,
) : ViewModel() {

    private val localStateFlow = MutableStateFlow(
        SettingsLocalState(
            permissionStatus = readSystemPermissionStatus(),
            apiKeyStatuses = ApiKeySlot.entries.map { ApiKeyStatus(slot = it, isConfigured = false) },
        ),
    )

    private val messageChannel = Channel<UiText>(Channel.BUFFERED)
    val messages: Flow<UiText> = messageChannel.receiveAsFlow()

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
            aiBaseUrl = local.aiBaseUrl,
            aiModel = local.aiModel,
            hasPendingImportConfirmation = local.pendingImportJson != null,
            cloudCompanion = CloudCompanionState(
                baseUrl = local.cloudBaseUrl,
                isTokenConfigured = local.isCloudTokenConfigured,
                maskedTokenHint = local.maskedCloudTokenHint,
                cloudSyncEnabled = prefs.cloudSyncEnabled,
                cloudFareProxyEnabled = prefs.cloudFareProxyEnabled,
                isTesting = local.isTestingCloud,
                isTriggeringSync = local.isTriggeringCloudSync,
            ),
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
            val (statuses, baseUrl, model) = withContext(Dispatchers.IO) {
                Triple(
                    readApiKeyStatuses(),
                    runCatching { secureKeyStore.getSecret(SecureKeyStore.KEY_AI_BASE_URL) }.getOrNull().orEmpty(),
                    runCatching { secureKeyStore.getSecret(SecureKeyStore.KEY_AI_MODEL) }.getOrNull().orEmpty(),
                )
            }
            val (cloudUrl, cloudToken) = withContext(Dispatchers.IO) {
                runCatching { secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL) }.getOrNull().orEmpty() to
                    runCatching { secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN) }.getOrNull()
            }
            localStateFlow.update {
                it.copy(
                    apiKeyStatuses = statuses,
                    aiBaseUrl = baseUrl,
                    aiModel = model,
                    cloudBaseUrl = cloudUrl,
                    isCloudTokenConfigured = !cloudToken.isNullOrBlank(),
                    maskedCloudTokenHint = maskSecret(cloudToken),
                )
            }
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

    fun addCustomFeedSource(
        name: String,
        type: FeedSourceType,
        url: String,
    ) {
        val trimmedName = name.trim()
        val trimmedUrl = url.trim()
        if (trimmedName.isEmpty()) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_source_err_name))
            return
        }
        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_source_err_url))
            return
        }
        viewModelScope.launch {
            promoRepository.addCustomFeedSource(
                name = trimmedName,
                type = type,
                platform = PromoPlatform.COMMUNITY_RSS,
                url = trimmedUrl,
            )
            messageChannel.trySend(UiText.StringResource(R.string.settings_source_added, trimmedName))
        }
    }

    fun deleteCustomFeedSource(sourceId: Long) {
        viewModelScope.launch {
            promoRepository.deleteFeedSource(sourceId)
            messageChannel.trySend(UiText.StringResource(R.string.settings_source_deleted))
        }
    }

    fun setNotificationListenerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesStore.setNotificationListenerEnabled(enabled)
        }
    }

    fun setNotificationListenerAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesStore.setNotificationListenerAlertEnabled(enabled)
        }
    }

    fun setIncludePartnerOffers(include: Boolean) {
        viewModelScope.launch {
            userPreferencesStore.setIncludePartnerOffers(include)
            messageChannel.trySend(
                UiText.StringResource(
                    if (include) R.string.settings_msg_partner_on else R.string.settings_msg_partner_off,
                ),
            )
        }
    }

    fun testAllFeedSources() {
        if (localStateFlow.value.isTestingSources) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isTestingSources = true) }
            try {
                val summary = promoRepository.syncAllEnabledSources(notifyNewDeals = false)
                val msg: UiText = when {
                    summary.sourcesChecked == 0 -> UiText.StringResource(R.string.settings_msg_test_none)
                    summary.sourcesFailed == 0 -> UiText.StringResource(
                        R.string.settings_msg_test_ok,
                        summary.sourcesSucceeded,
                        summary.sourcesChecked,
                        summary.newDealsInserted,
                    )
                    else -> UiText.StringResource(
                        R.string.settings_msg_test_partial,
                        summary.sourcesSucceeded,
                        summary.sourcesFailed,
                        summary.newDealsInserted,
                    )
                }
                messageChannel.trySend(msg)
            } catch (e: Exception) {
                val detail = e.message ?: appContext.getString(R.string.deals_msg_check_network)
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_test_fail, detail))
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
                val note: UiText = if (snapshot.isManualOverride) {
                    UiText.StringResource(R.string.settings_msg_fx_manual_kept)
                } else if (snapshot.sourceLabel == ExchangeRateRepository.SOURCE_OPEN_ER_API) {
                    UiText.StringResource(
                        R.string.settings_msg_fx_updated,
                        String.format(Locale.US, "%.4f", cny),
                        String.format(Locale.US, "%.4f", mop),
                    )
                } else {
                    UiText.StringResource(R.string.settings_msg_fx_offline)
                }
                messageChannel.trySend(note)
            } catch (e: Exception) {
                val detail = e.message ?: appContext.getString(R.string.deals_msg_network_error)
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_fail, detail))
            } finally {
                localStateFlow.update { it.copy(isRefreshingRates = false) }
            }
        }
    }

    fun saveManualExchangeRates(cnyRaw: String, mopRaw: String) {
        val cny = cnyRaw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        val mop = mopRaw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()

        if (cnyRaw.isNotBlank() && (cny == null || !cny.isFinite() || cny <= 0.0)) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_invalid_cny))
            return
        }
        if (mopRaw.isNotBlank() && (mop == null || !mop.isFinite() || mop <= 0.0)) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_invalid_mop))
            return
        }
        if (cny == null && mop == null) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_need_one))
            return
        }

        viewModelScope.launch {
            exchangeRateRepository.setManualOverride(cnyPerHkd = cny, mopPerHkd = mop)
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_manual_saved))
        }
    }

    fun clearManualExchangeRates() {
        viewModelScope.launch {
            exchangeRateRepository.clearManualOverride()
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_fx_auto_restored))
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            userPreferencesStore.setLanguage(language)
            val locales = if (language == AppLanguage.SYSTEM || language.languageTag.isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(language.languageTag)
            }
            withContext(Dispatchers.Main) {
                AppCompatDelegate.setApplicationLocales(locales)
            }
            messageChannel.trySend(
                UiText.StringResource(R.string.settings_msg_lang_switched, language.localizedName(appContext)),
            )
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
                minutes < 60 -> appContext.getString(R.string.settings_msg_poll_min, minutes)
                minutes % 60 == 0 -> appContext.getString(R.string.settings_msg_poll_hour, minutes / 60)
                else -> appContext.getString(R.string.settings_msg_poll_min, minutes)
            }
            messageChannel.trySend(UiText.StringResource(R.string.settings_msg_poll_updated, label))
        }
    }

    fun setFlashSaleLeadMinutes(firstMinutes: Int, secondMinutes: Int) {
        viewModelScope.launch {
            userPreferencesStore.setFlashSaleLeadMinutes(firstMinutes, secondMinutes)
            messageChannel.trySend(
                UiText.StringResource(R.string.settings_msg_leads_updated, firstMinutes, secondMinutes),
            )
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
                        ?: throw IOException(appContext.getString(R.string.settings_err_open_write))
                    outStream.use { stream ->
                        stream.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                }
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_export_ok))
            } catch (e: Exception) {
                val detail = e.message ?: appContext.getString(R.string.settings_err_write_file)
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_export_fail, detail))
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
                        ?: throw IOException(appContext.getString(R.string.settings_err_open_read))
                    inStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                if (rawJson.isBlank()) {
                    messageChannel.trySend(UiText.StringResource(R.string.settings_msg_import_empty))
                } else {
                    localStateFlow.update { it.copy(pendingImportJson = rawJson) }
                }
            } catch (e: Exception) {
                val detail = e.message ?: appContext.getString(R.string.settings_err_read_file)
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_import_read_fail, detail))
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
                        val modeLabel = appContext.getString(
                            if (replaceExisting) {
                                R.string.settings_msg_import_mode_replace
                            } else {
                                R.string.settings_msg_import_mode_merge
                            },
                        )
                        messageChannel.trySend(
                            UiText.StringResource(
                                R.string.settings_msg_import_ok,
                                modeLabel,
                                p.orders.size,
                                p.segments.size,
                                p.feedSources.size,
                            ),
                        )
                    }
                    is BackupImportResult.Invalid -> {
                        messageChannel.trySend(
                            UiText.StringResource(R.string.settings_msg_import_fail, result.reason),
                        )
                    }
                }
            } catch (e: Exception) {
                val detail = e.message ?: appContext.getString(R.string.settings_err_db_write)
                messageChannel.trySend(UiText.StringResource(R.string.settings_msg_import_fail, detail))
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
            messageChannel.trySend(
                UiText.StringResource(R.string.settings_msg_apikey_saved, slot.localizedTitle(appContext)),
            )
        }
    }

    fun saveAiParserConfig(
        apiKey: String,
        protocol: AiProviderProtocol,
        baseUrl: String,
        model: String,
    ) {
        val trimmedKey = apiKey.trim()
        val trimmedBaseUrl = baseUrl.trim()
        val trimmedModel = model.trim()
        viewModelScope.launch {
            userPreferencesStore.setAiProviderProtocol(protocol)
            withContext(Dispatchers.IO) {
                if (trimmedKey.isNotEmpty()) {
                    secureKeyStore.putSecret(SecureKeyStore.KEY_AI_API_KEY, trimmedKey)
                }
                if (trimmedBaseUrl.isNotEmpty()) {
                    secureKeyStore.putSecret(SecureKeyStore.KEY_AI_BASE_URL, trimmedBaseUrl)
                } else {
                    secureKeyStore.removeSecret(SecureKeyStore.KEY_AI_BASE_URL)
                }
                if (trimmedModel.isNotEmpty()) {
                    secureKeyStore.putSecret(SecureKeyStore.KEY_AI_MODEL, trimmedModel)
                } else {
                    secureKeyStore.removeSecret(SecureKeyStore.KEY_AI_MODEL)
                }
            }
            localStateFlow.update {
                it.copy(
                    apiKeyStatuses = readApiKeyStatuses(),
                    aiBaseUrl = trimmedBaseUrl,
                    aiModel = trimmedModel,
                )
            }
            messageChannel.trySend(
                UiText.StringResource(
                    R.string.settings_msg_apikey_saved,
                    ApiKeySlot.AI_PARSER.localizedTitle(appContext),
                ),
            )
        }
    }

    fun clearApiKey(slot: ApiKeySlot) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                secureKeyStore.removeSecret(slot.storeKey)
                if (slot == ApiKeySlot.AI_PARSER) {
                    secureKeyStore.removeSecret(SecureKeyStore.KEY_AI_BASE_URL)
                    secureKeyStore.removeSecret(SecureKeyStore.KEY_AI_MODEL)
                }
            }
            localStateFlow.update { state ->
                state.copy(
                    apiKeyStatuses = readApiKeyStatuses(),
                    aiBaseUrl = if (slot == ApiKeySlot.AI_PARSER) "" else state.aiBaseUrl,
                    aiModel = if (slot == ApiKeySlot.AI_PARSER) "" else state.aiModel,
                )
            }
            messageChannel.trySend(
                UiText.StringResource(R.string.settings_msg_apikey_cleared, slot.localizedTitle(appContext)),
            )
        }
    }

    fun notifyMessage(message: UiText) {
        messageChannel.trySend(message)
    }

    fun saveCloudConfig(baseUrl: String, bearerToken: String) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val cleanToken = bearerToken.trim()
        if (cleanUrl.isNotEmpty() &&
            !cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_err_url))
            return
        }
        viewModelScope.launch {
            val storedToken = withContext(Dispatchers.IO) {
                if (cleanUrl.isNotEmpty()) {
                    secureKeyStore.putSecret(SecureKeyStore.KEY_CLOUD_BASE_URL, cleanUrl)
                } else {
                    secureKeyStore.removeSecret(SecureKeyStore.KEY_CLOUD_BASE_URL)
                }
                if (cleanToken.isNotEmpty()) {
                    secureKeyStore.putSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN, cleanToken)
                }
                secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN)
            }
            val prefs = userPreferencesStore.getSnapshot()
            if (prefs.cloudSyncEnabled) {
                promoRepository.syncCloudAggregatorFeedSource(
                    enabled = cleanUrl.isNotEmpty() && !storedToken.isNullOrBlank(),
                    cloudBaseUrl = cleanUrl,
                )
            }
            localStateFlow.update {
                it.copy(
                    cloudBaseUrl = cleanUrl,
                    isCloudTokenConfigured = !storedToken.isNullOrBlank(),
                    maskedCloudTokenHint = maskSecret(storedToken),
                )
            }
            messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_saved))
        }
    }

    fun clearCloudConfig() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                secureKeyStore.removeSecret(SecureKeyStore.KEY_CLOUD_BASE_URL)
                secureKeyStore.removeSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN)
            }
            userPreferencesStore.setCloudSyncEnabled(false)
            userPreferencesStore.setCloudFareProxyEnabled(false)
            promoRepository.syncCloudAggregatorFeedSource(enabled = false, cloudBaseUrl = null)
            localStateFlow.update {
                it.copy(
                    cloudBaseUrl = "",
                    isCloudTokenConfigured = false,
                    maskedCloudTokenHint = null,
                )
            }
            messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_cleared))
        }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val baseUrl = withContext(Dispatchers.IO) {
                secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL)
            }
            userPreferencesStore.setCloudSyncEnabled(enabled)
            promoRepository.syncCloudAggregatorFeedSource(enabled = enabled, cloudBaseUrl = baseUrl)
        }
    }

    fun setCloudFareProxyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesStore.setCloudFareProxyEnabled(enabled)
        }
    }

    fun testCloudConnection() {
        if (localStateFlow.value.isTestingCloud) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isTestingCloud = true) }
            try {
                val (baseUrl, token) = withContext(Dispatchers.IO) {
                    secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL).orEmpty() to
                        secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN).orEmpty()
                }
                if (baseUrl.isBlank() || token.isBlank()) {
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_not_configured))
                    return@launch
                }
                val result = cloudAggregatorSourceAdapter.testConnection(baseUrl, token)
                result.onSuccess { count ->
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_test_ok, count))
                }.onFailure { err ->
                    val detail = err.message ?: appContext.getString(R.string.deals_msg_network_error)
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_test_fail, detail))
                }
            } finally {
                localStateFlow.update { it.copy(isTestingCloud = false) }
            }
        }
    }

    fun triggerCloudSync() {
        if (localStateFlow.value.isTriggeringCloudSync) return
        viewModelScope.launch {
            localStateFlow.update { it.copy(isTriggeringCloudSync = true) }
            try {
                val (baseUrl, token) = withContext(Dispatchers.IO) {
                    secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BASE_URL).orEmpty() to
                        secureKeyStore.getSecret(SecureKeyStore.KEY_CLOUD_BEARER_TOKEN).orEmpty()
                }
                if (baseUrl.isBlank() || token.isBlank()) {
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_not_configured))
                    return@launch
                }
                val result = cloudAggregatorSourceAdapter.triggerRemoteSync(baseUrl, token)
                result.onSuccess { newDeals ->
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_sync_ok, newDeals))
                }.onFailure { err ->
                    val detail = err.message ?: appContext.getString(R.string.deals_msg_network_error)
                    messageChannel.trySend(UiText.StringResource(R.string.settings_cloud_msg_sync_fail, detail))
                }
            } finally {
                localStateFlow.update { it.copy(isTriggeringCloudSync = false) }
            }
        }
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

        val notificationAccessGranted = runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(appContext)
                .contains(appContext.packageName)
        }.getOrDefault(false)

        return SystemPermissionStatus(
            notificationsGranted = notifEnabled,
            exactAlarmsAllowed = exactAllowed,
            ignoringBatteryOptimizations = ignoringBattery,
            isXiaomiDevice = isXiaomi,
            notificationAccessGranted = notificationAccessGranted,
        )
    }

    private fun readApiKeyStatuses(): List<ApiKeyStatus> {
        return ApiKeySlot.entries.map { slot ->
            val secret = runCatching { secureKeyStore.getSecret(slot.storeKey) }.getOrNull()
            val configured = !secret.isNullOrBlank()
            ApiKeyStatus(
                slot = slot,
                isConfigured = configured,
                maskedHint = maskSecret(secret),
            )
        }
    }

    private fun maskSecret(secret: String?): String? {
        if (secret.isNullOrBlank()) return null
        return if (secret.length >= 6) "••••${secret.takeLast(4)}" else "••••"
    }
}
