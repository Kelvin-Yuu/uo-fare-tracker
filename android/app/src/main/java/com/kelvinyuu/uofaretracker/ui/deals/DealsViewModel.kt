package com.kelvinyuu.uofaretracker.ui.deals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.ExchangeRateConverter
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.repository.ExchangeRateRepository
import com.kelvinyuu.uofaretracker.data.repository.PromoRepository
import com.kelvinyuu.uofaretracker.data.repository.PromoSyncSummary
import dagger.hilt.android.lifecycle.HiltViewModel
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

enum class DealsFilter(val labelZh: String) {
    ALL("全部"),
    FLASH_SALE("机票大促"),
    NEW_ROUTE("新航线"),
    TRAVEL_ALERT("出行通告"),
    BOOKMARKED("已收藏"),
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
)

@HiltViewModel
class DealsViewModel @Inject constructor(
    private val promoRepository: PromoRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val userPreferencesStore: UserPreferencesStore,
    private val hkExpressWebParser: HkExpressWebParser,
    private val exactAlarmScheduler: ExactAlarmScheduler,
) : ViewModel() {

    private val selectedFilterFlow = MutableStateFlow(DealsFilter.ALL)
    private val searchQueryFlow = MutableStateFlow("")
    private val isSyncingFlow = MutableStateFlow(false)
    private val lastSyncSummaryFlow = MutableStateFlow<PromoSyncSummary?>(null)

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val filterInputsFlow = combine(
        selectedFilterFlow,
        searchQueryFlow,
        isSyncingFlow,
        lastSyncSummaryFlow,
    ) { filter, query, syncing, syncSummary ->
        DealsFilterInputs(
            selectedFilter = filter,
            searchQuery = query,
            isSyncing = syncing,
            lastSyncSummary = syncSummary,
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
                val message = when {
                    summary.sourcesChecked == 0 ->
                        "暂无已启用的采集源，请在「采集与设置」中开启官方源"
                    summary.newDealsInserted > 0 && summary.sourcesFailed == 0 ->
                        "同步成功：新增 ${summary.newDealsInserted} 条优惠（已检查 ${summary.sourcesChecked} 个源）"
                    summary.newDealsInserted > 0 && summary.sourcesFailed > 0 ->
                        "新增 ${summary.newDealsInserted} 条优惠，${summary.sourcesFailed} 个源同步失败"
                    summary.sourcesFailed == summary.sourcesChecked -> {
                        val detail = summary.errors.firstOrNull()?.take(48) ?: "请检查网络连接"
                        "同步失败：$detail"
                    }
                    summary.sourcesFailed > 0 ->
                        "已更新 ${summary.sourcesSucceeded}/${summary.sourcesChecked} 个源，暂无新增优惠"
                    else ->
                        "已是最新，暂无新增优惠（已检查 ${summary.sourcesChecked} 个源）"
                }
                _snackbarMessages.tryEmit(message)
            } catch (e: Exception) {
                _snackbarMessages.tryEmit("同步出错：${e.localizedMessage ?: "网络异常"}")
            } finally {
                isSyncingFlow.value = false
            }
        }
    }

    fun toggleBookmark(dealId: Long) {
        viewModelScope.launch {
            val nowBookmarked = promoRepository.toggleBookmark(dealId)
            _snackbarMessages.tryEmit(if (nowBookmarked) "已加入收藏" else "已取消收藏")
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
                _snackbarMessages.tryEmit("请选择至少 2 分钟后的未来开售时间")
                return@launch
            }
            val scheduledTimes = promoRepository.scheduleFlashSaleAlarm(
                dealId = dealId,
                saleStartEpochMs = saleStartEpochMs,
                nowEpochMs = now,
            )
            if (scheduledTimes.isEmpty()) {
                _snackbarMessages.tryEmit("开售提醒时间已过，请选择更晚的时间")
            } else {
                val formatted = Instant.ofEpochMilli(saleStartEpochMs)
                    .atZone(HKT_ZONE)
                    .format(ALARM_DISPLAY_FMT)
                val exactHint = if (exactAlarmScheduler.canScheduleExactAlarms()) "" else "（建议在设置中开启精准闹钟权限）"
                _snackbarMessages.tryEmit("已设抢票闹钟：$formatted HKT 开抢$exactHint")
            }
        }
    }

    fun cancelDealAlarm(dealId: Long) {
        viewModelScope.launch {
            promoRepository.cancelFlashSaleAlarm(dealId)
            _snackbarMessages.tryEmit("已取消该活动的抢票闹钟")
        }
    }

    fun deleteDeal(dealId: Long) {
        viewModelScope.launch {
            promoRepository.deleteDeal(dealId)
            _snackbarMessages.tryEmit("已删除该条优惠")
        }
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
            .ifBlank { "HK Express 优惠活动" }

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
            _snackbarMessages.tryEmit("请填写优惠标题")
            return
        }
        viewModelScope.launch {
            val priceHkd = minPriceHkdText.trim().toIntOrNull()?.takeIf { it > 0 }
            val resolvedPriceLabel = minPriceLabel.trim().ifBlank {
                priceHkd?.let { "HK\$$it 起" }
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
                _snackbarMessages.tryEmit("已收录到优惠雷达")
            } else {
                _snackbarMessages.tryEmit("该条优惠已存在")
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
                deal.destinationIatas.any { it.lowercase(Locale.ROOT).contains(trimmedQuery) }
        }
    }

    companion object {
        val HKT_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
        private val ALARM_DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm")
        private val URL_REGEX = Regex("""https?://[^\s\u4e00-\u9fa5<>"]+""", RegexOption.IGNORE_CASE)
        private val TRAVEL_WINDOW_REGEX = Regex(
            """(?:旅游日期|旅遊日期|出行日期|适用日期|適用日期|Travel\s*Period)[\s:：]*([^\n]{4,48})""",
            RegexOption.IGNORE_CASE,
        )
    }
}
