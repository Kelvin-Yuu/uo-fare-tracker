package com.kelvinyuu.uofaretracker.ui.deals

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.parser.AiPromoAndBookingParser
import com.kelvinyuu.uofaretracker.core.parser.AiPromoExtractionResult
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.core.parser.OcrExtractionResult
import com.kelvinyuu.uofaretracker.core.parser.OfflineOcrRecognizer
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import com.kelvinyuu.uofaretracker.data.repository.PromoSyncSummary
import com.kelvinyuu.uofaretracker.ui.common.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DealsFilter(@StringRes val labelRes: Int) {
    ALL(R.string.deals_filter_all),
    FLASH_SALE(R.string.deals_filter_flash_sale),
    NEW_ROUTE(R.string.deals_filter_new_route),
    TRAVEL_ALERT(R.string.deals_filter_travel_alert),
    BOOKMARKED(R.string.deals_filter_bookmarked),
}

data class DealsUiState(
    val deals: List<PromoDealEntity> = emptyList(),
    val totalAvailableCount: Int = 0,
    val selectedFilter: DealsFilter = DealsFilter.ALL,
    val searchQuery: String = "",
    val primaryCurrency: CurrencyCode = CurrencyCode.CNY,
    val ratesPerHkd: Map<CurrencyCode, Double> = ExchangeRateConverter.DEFAULT_RATES_PER_HKD,
    val includePartnerOffers: Boolean = false,
    val isSyncing: Boolean = false,
    val flashSaleLeadFirstMin: Int = ExactAlarmScheduler.DEFAULT_FLASH_LEAD_FIRST_MINUTES,
    val flashSaleLeadSecondMin: Int = ExactAlarmScheduler.DEFAULT_FLASH_LEAD_SECOND_MINUTES,
    val canScheduleExactAlarms: Boolean = true,
    val lastSyncSummary: PromoSyncSummary? = null,
    val aiConfigured: Boolean = false,
)

data class ManualPromoPrefill(
    val title: String = "",
    val summary: String = "",
    val url: String = "",
    val platform: PromoPlatform = PromoPlatform.XIAOHONGSHU,
    val category: PromoCategory = PromoCategory.FLASH_SALE,
    val minPriceHkdText: String = "",
    val minPriceLabel: String = "",
    val promoCode: String = "",
    val fareTierHint: UoFareTier? = null,
    val destinationIatas: List<String> = emptyList(),
    val travelWindowText: String = "",
)

private data class DealsFilterInputs(
    val selectedFilter: DealsFilter,
    val searchQuery: String,
    val isSyncing: Boolean,
    val lastSyncSummary: PromoSyncSummary?,
    val aiConfigured: Boolean,
)

@HiltViewModel
class DealsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val promoRepository: PromoRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
    private val hkExpressWebParser: HkExpressWebParser,
    private val exactAlarmScheduler: ExactAlarmScheduler,
    private val offlineOcrRecognizer: OfflineOcrRecognizer,
    private val aiPromoAndBookingParser: AiPromoAndBookingParser,
) : ViewModel() {

    private val selectedFilterFlow = MutableStateFlow(DealsFilter.ALL)
    private val searchQueryFlow = MutableStateFlow("")
    private val isSyncingFlow = MutableStateFlow(false)
    private val lastSyncSummaryFlow = MutableStateFlow<PromoSyncSummary?>(null)
    private val aiConfiguredFlow = MutableStateFlow(false)

    private val _snackbarMessages = MutableSharedFlow<UiText>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<UiText> = _snackbarMessages.asSharedFlow()

    private val filterInputsFlow = combine(
        selectedFilterFlow,
        searchQueryFlow,
        isSyncingFlow,
        lastSyncSummaryFlow,
        aiConfiguredFlow,
    ) { filter, query, syncing, syncSummary, aiConfigured ->
        DealsFilterInputs(
            selectedFilter = filter,
            searchQuery = query,
            isSyncing = syncing,
            lastSyncSummary = syncSummary,
            aiConfigured = aiConfigured,
        )
    }

    val uiState: StateFlow<DealsUiState> = combine(
        promoRepository.observeDealsForCurrentPreferences(),
        exchangeRateRepository.observeEffectiveRates(),
        userPreferencesStore.preferencesFlow,
        filterInputsFlow,
    ) { allDeals, rates, prefs, inputs ->
        val filteredDeals = applyFilterAndSearch(
            deals = allDeals,
            filter = inputs.selectedFilter,
            query = inputs.searchQuery,
        )
        DealsUiState(
            deals = filteredDeals,
            totalAvailableCount = allDeals.size,
            selectedFilter = inputs.selectedFilter,
            searchQuery = inputs.searchQuery,
            primaryCurrency = prefs.primaryCurrency,
            ratesPerHkd = rates,
            includePartnerOffers = prefs.includePartnerOffers,
            isSyncing = inputs.isSyncing,
            flashSaleLeadFirstMin = prefs.flashSaleLeadMinutesFirst,
            flashSaleLeadSecondMin = prefs.flashSaleLeadMinutesSecond,
            canScheduleExactAlarms = exactAlarmScheduler.canScheduleExactAlarms(),
            lastSyncSummary = inputs.lastSyncSummary,
            aiConfigured = inputs.aiConfigured,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DealsUiState(),
    )

    init {
        viewModelScope.launch {
            runCatching { promoRepository.ensureDefaultSourcesSeeded() }
            runCatching { exchangeRateRepository.refreshIfStale() }
            refreshAiConfigured()
        }
    }

    fun selectFilter(filter: DealsFilter) {
        selectedFilterFlow.value = filter
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun resetFilters() {
        selectedFilterFlow.value = DealsFilter.ALL
        searchQueryFlow.value = ""
    }

    fun setPrimaryCurrency(currency: CurrencyCode) {
        viewModelScope.launch {
            userPreferencesStore.setPrimaryCurrency(currency)
        }
    }

    fun syncNow() {
        if (isSyncingFlow.value) return
        viewModelScope.launch {
            isSyncingFlow.value = true
            try {
                runCatching { exchangeRateRepository.refreshIfStale() }
                val summary = promoRepository.syncAllEnabledSources(notifyNewDeals = false)
                lastSyncSummaryFlow.value = summary
                val message: UiText = when {
                    summary.sourcesChecked == 0 ->
                        UiText.StringResource(R.string.deals_msg_no_sources)
                    summary.newDealsInserted > 0 && summary.sourcesFailed == 0 ->
                        UiText.StringResource(
                            R.string.deals_msg_sync_success_new,
                            summary.newDealsInserted,
                            summary.sourcesChecked,
                        )
                    summary.newDealsInserted > 0 && summary.sourcesFailed > 0 ->
                        UiText.StringResource(
                            R.string.deals_msg_sync_partial_new,
                            summary.newDealsInserted,
                            summary.sourcesFailed,
                        )
                    summary.sourcesFailed == summary.sourcesChecked -> {
                        val detail = summary.errors.firstOrNull()?.take(48)
                            ?: appContext.getString(R.string.deals_msg_check_network)
                        UiText.StringResource(R.string.deals_msg_sync_failed, detail)
                    }
                    summary.sourcesFailed > 0 ->
                        UiText.StringResource(
                            R.string.deals_msg_sync_partial_none,
                            summary.sourcesSucceeded,
                            summary.sourcesChecked,
                        )
                    else ->
                        UiText.StringResource(
                            R.string.deals_msg_sync_up_to_date,
                            summary.sourcesChecked,
                        )
                }
                _snackbarMessages.tryEmit(message)
            } catch (e: Exception) {
                val detail = e.localizedMessage ?: appContext.getString(R.string.deals_msg_network_error)
                _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_sync_error, detail))
            } finally {
                isSyncingFlow.value = false
            }
        }
    }

    fun toggleBookmark(dealId: Long) {
        viewModelScope.launch {
            val nowBookmarked = promoRepository.toggleBookmark(dealId)
            _snackbarMessages.tryEmit(
                UiText.StringResource(
                    if (nowBookmarked) R.string.deals_msg_bookmarked else R.string.deals_msg_unbookmarked,
                ),
            )
        }
    }

    fun markAsRead(dealId: Long) {
        viewModelScope.launch {
            promoRepository.markAsRead(dealId)
        }
    }

    fun scheduleDealAlarm(dealId: Long, saleStartEpochMs: Long) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (saleStartEpochMs <= now + 60_000L) {
                _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_alarm_future))
                return@launch
            }
            val scheduledTimes = promoRepository.scheduleFlashSaleAlarm(
                dealId = dealId,
                saleStartEpochMs = saleStartEpochMs,
                nowEpochMs = now,
            )
            if (scheduledTimes.isEmpty()) {
                _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_alarm_passed))
            } else {
                val formatted = Instant.ofEpochMilli(saleStartEpochMs)
                    .atZone(HKT_ZONE)
                    .format(ALARM_DISPLAY_FMT)
                val exactHint = if (exactAlarmScheduler.canScheduleExactAlarms()) {
                    ""
                } else {
                    appContext.getString(R.string.deals_msg_alarm_exact_hint)
                }
                _snackbarMessages.tryEmit(
                    UiText.StringResource(R.string.deals_msg_alarm_set, formatted, exactHint),
                )
            }
        }
    }

    fun cancelDealAlarm(dealId: Long) {
        viewModelScope.launch {
            promoRepository.cancelFlashSaleAlarm(dealId)
            _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_alarm_cancelled))
        }
    }

    fun deleteDeal(dealId: Long) {
        viewModelScope.launch {
            promoRepository.deleteDeal(dealId)
            _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_deleted))
        }
    }

    fun refreshAiConfigured() {
        viewModelScope.launch {
            aiConfiguredFlow.value = runCatching { aiPromoAndBookingParser.isConfigured() }.getOrDefault(false)
        }
    }

    suspend fun runOfflineOcr(uri: Uri): Result<OcrExtractionResult> {
        return offlineOcrRecognizer.recognizeFromUri(uri)
    }

    suspend fun runAiPromoExtract(
        rawText: String,
        imageUri: Uri? = null,
        includeImageMultimodal: Boolean = false,
    ): Result<AiPromoExtractionResult> {
        return aiPromoAndBookingParser.extractPromo(
            rawText = rawText,
            imageUri = imageUri,
            includeImageMultimodal = includeImageMultimodal,
        )
    }

    fun draftToPrefill(draft: PromoDealDraft): ManualPromoPrefill {
        return ManualPromoPrefill(
            title = draft.title,
            summary = draft.summary,
            url = draft.url,
            platform = draft.platform,
            category = draft.category,
            minPriceHkdText = draft.minPriceHkd?.toString().orEmpty(),
            minPriceLabel = draft.minPriceLabel.orEmpty(),
            promoCode = draft.promoCode.orEmpty(),
            fareTierHint = draft.fareTierHint,
            destinationIatas = draft.destinationIatas,
            travelWindowText = draft.travelWindowText.orEmpty(),
        )
    }

    fun parseSharedTextToPrefill(rawText: String): ManualPromoPrefill {
        val cleaned = rawText.replace("\r\n", "\n").trim()
        if (cleaned.isBlank()) return ManualPromoPrefill()

        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        val url = URL_REGEX.find(cleaned)?.value?.trimEnd(')', '）', ']', '】', '。', ',', '，').orEmpty()

        val firstNonUrlLine = lines.firstOrNull { !it.startsWith("http://") && !it.startsWith("https://") }
            ?: lines.firstOrNull().orEmpty()
        val title = firstNonUrlLine
            .replace(URL_REGEX, "")
            .trim()
            .take(80)
            .ifBlank { appContext.getString(R.string.deals_msg_default_title) }

        val summaryLines = lines.filterNot { it == firstNonUrlLine && it.length <= 80 }
        val summary = summaryLines.joinToString("\n").replace(URL_REGEX, "").trim()
            .ifBlank { cleaned.replace(URL_REGEX, "").trim() }

        val lower = cleaned.lowercase(Locale.ROOT)
        val platform = when {
            lower.contains("xiaohongshu") || lower.contains("xhslink") || cleaned.contains("小红书") || cleaned.contains("小紅書") ->
                PromoPlatform.XIAOHONGSHU
            lower.contains("mp.weixin.qq.com") || cleaned.contains("公众号") || cleaned.contains("微信") ->
                PromoPlatform.WECHAT_SERVICE
            lower.contains("hkexpress.com") || cleaned.contains("官网") || cleaned.contains("官網") ->
                PromoPlatform.WEBSITE
            else -> PromoPlatform.COMMUNITY_RSS
        }

        val (priceLabel, priceHkd) = hkExpressWebParser.extractMinPrice(cleaned)
        val fareTier = hkExpressWebParser.extractFareTierHint(cleaned)
        val promoCode = hkExpressWebParser.extractPromoCode(cleaned).orEmpty()
        val destinations = hkExpressWebParser.extractDestinationIatas(cleaned)
        val category = hkExpressWebParser.classifyCategory(
            title = title,
            summary = summary,
            url = url,
        )
        val travelWindow = TRAVEL_WINDOW_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        return ManualPromoPrefill(
            title = title,
            summary = summary,
            url = url,
            platform = platform,
            category = category,
            minPriceHkdText = priceHkd?.toString().orEmpty(),
            minPriceLabel = priceLabel.orEmpty(),
            promoCode = promoCode,
            fareTierHint = fareTier,
            destinationIatas = destinations,
            travelWindowText = travelWindow,
        )
    }

    fun addManualDeal(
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
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) {
            _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_title_required))
            return
        }
        viewModelScope.launch {
            val priceHkd = minPriceHkdText.trim().toIntOrNull()?.takeIf { it > 0 }
            val resolvedPriceLabel = minPriceLabel.trim().ifBlank {
                priceHkd?.let { appContext.getString(R.string.deals_price_from_hkd, it) }
            }
            val combinedText = "$trimmedTitle $summary $travelWindowText"
            val destinations = hkExpressWebParser.extractDestinationIatas(combinedText)
            val now = System.currentTimeMillis()
            val draft = PromoDealDraft(
                platform = platform,
                category = category,
                title = trimmedTitle,
                summary = summary.trim(),
                url = url.trim(),
                minPriceLabel = resolvedPriceLabel,
                minPriceHkd = priceHkd,
                fareTierHint = fareTierHint,
                promoCode = promoCode.trim().uppercase(Locale.US).ifBlank { null },
                destinationIatas = destinations,
                travelWindowText = travelWindowText.trim().ifBlank { null },
                publishedAtEpochMs = now,
            )
            val id = promoRepository.addManualDeal(draft, nowEpochMs = now)
            if (id > 0L) {
                _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_saved))
            } else {
                _snackbarMessages.tryEmit(UiText.StringResource(R.string.deals_msg_duplicate))
            }
        }
    }

    private fun applyFilterAndSearch(
        deals: List<PromoDealEntity>,
        filter: DealsFilter,
        query: String,
    ): List<PromoDealEntity> {
        val byFilter = when (filter) {
            DealsFilter.ALL -> deals
            DealsFilter.FLASH_SALE -> deals.filter { it.category == PromoCategory.FLASH_SALE }
            DealsFilter.NEW_ROUTE -> deals.filter { it.category == PromoCategory.NEW_ROUTE }
            DealsFilter.TRAVEL_ALERT -> deals.filter { it.category == PromoCategory.TRAVEL_ALERT }
            DealsFilter.BOOKMARKED -> deals.filter { it.isBookmarked }
        }
        val trimmedQuery = query.trim().lowercase(Locale.ROOT)
        if (trimmedQuery.isBlank()) return byFilter
        return byFilter.filter { deal ->
            deal.title.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                deal.summary.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                deal.promoCode?.lowercase(Locale.ROOT)?.contains(trimmedQuery) == true ||
                deal.minPriceLabel?.lowercase(Locale.ROOT)?.contains(trimmedQuery) == true ||
                deal.travelWindowText?.lowercase(Locale.ROOT)?.contains(trimmedQuery) == true ||
                deal.platform.displayNameZhHans.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                deal.platform.displayNameZhHant.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                deal.platform.displayNameEn.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                deal.destinationIatas.any { it.lowercase(Locale.ROOT).contains(trimmedQuery) }
        }
    }

    companion object {
        val HKT_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
        private val ALARM_DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        private val URL_REGEX = Regex("""https?://[^\s\u4e00-\u9fa5<>"]+""", RegexOption.IGNORE_CASE)
        private val TRAVEL_WINDOW_REGEX = Regex(
            """(?:旅游日期|旅遊日期|出行日期|适用日期|適用日期|Travel\s*Period)[\s:：]*([^\n]{4,48})""",
            RegexOption.IGNORE_CASE,
        )
    }
}
