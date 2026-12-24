package com.kelvinyuu.uofaretracker.data.repository

import com.kelvinyuu.uofaretracker.core.database.dao.FeedSourceDao
import com.kelvinyuu.uofaretracker.core.database.dao.PromoDealDao
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.PromoDeduplicator
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoDealDraft
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.notification.ExactAlarmScheduler
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher
import com.kelvinyuu.uofaretracker.core.parser.HkExpressWebParser
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferences
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import com.kelvinyuu.uofaretracker.data.source.PromoSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.SourceFetchResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PromoSyncSummary(
    val sourcesChecked: Int,
    val sourcesSucceeded: Int,
    val sourcesFailed: Int,
    val newDealsInserted: Int,
    val notifiedCount: Int,
    val errors: List<String> = emptyList(),
)

/**
 * Coordinates HK Express promo/announcement ingestion across pluggable [PromoSourceAdapter]s,
 * deduplicates deals via [PromoDeduplicator], applies category/route quiet notification filters,
 * and manages bookmarks and flash-sale exact alarms.
 */
@Singleton
class PromoRepository @Inject constructor(
    private val promoDealDao: PromoDealDao,
    private val feedSourceDao: FeedSourceDao,
    private val adapters: Set<@JvmSuppressWildcards PromoSourceAdapter>,
    private val userPreferencesStore: UserPreferencesStore,
    private val exactAlarmScheduler: ExactAlarmScheduler,
    private val notificationDispatcher: UoNotificationDispatcher,
) {
    private val seedMutex = Mutex()
    @Volatile
    private var defaultSourcesSeeded = false

    fun observeDeals(includePartner: Boolean): Flow<List<PromoDealEntity>> =
        promoDealDao.observeFiltered(includePartner)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDealsForCurrentPreferences(): Flow<List<PromoDealEntity>> =
        userPreferencesStore.preferencesFlow.flatMapLatest { prefs ->
            promoDealDao.observeFiltered(prefs.includePartnerOffers)
        }

    fun observeDealsByCategory(category: PromoCategory): Flow<List<PromoDealEntity>> =
        promoDealDao.observeByCategory(category)

    fun observeBookmarkedDeals(): Flow<List<PromoDealEntity>> =
        promoDealDao.observeBookmarked()

    fun observeScheduledAlarms(): Flow<List<PromoDealEntity>> =
        promoDealDao.observeScheduledAlarms()

    fun observeDealById(dealId: Long): Flow<PromoDealEntity?> =
        promoDealDao.observeById(dealId)

    fun searchDeals(query: String, includePartner: Boolean): Flow<List<PromoDealEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isBlank()) {
            promoDealDao.observeFiltered(includePartner)
        } else {
            promoDealDao.search(trimmed, includePartner)
        }
    }

    fun observeFeedSources(): Flow<List<FeedSourceEntity>> = flow {
        ensureDefaultSourcesSeeded()
        emitAll(feedSourceDao.observeAll())
    }

    suspend fun getDealById(dealId: Long): PromoDealEntity? = promoDealDao.getById(dealId)

    suspend fun ensureDefaultSourcesSeeded(nowEpochMs: Long = System.currentTimeMillis()) {
        if (defaultSourcesSeeded) return
        seedMutex.withLock {
            if (defaultSourcesSeeded) return
            if (feedSourceDao.count() == 0) {
                feedSourceDao.insertAll(defaultOfficialSources(nowEpochMs))
            }
            runParserSchemaMigrationIfNeededLocked(nowEpochMs)
            defaultSourcesSeeded = true
        }
    }

    suspend fun runParserSchemaMigrationIfNeeded(nowEpochMs: Long = System.currentTimeMillis()) {
        seedMutex.withLock {
            runParserSchemaMigrationIfNeededLocked(nowEpochMs)
        }
    }

    private suspend fun runParserSchemaMigrationIfNeededLocked(nowEpochMs: Long) {
        val prefs = userPreferencesStore.getSnapshot()
        if (prefs.parserSchemaVersion >= CURRENT_PARSER_SCHEMA_VERSION) return

        // 1. Delete unbookmarked/non-alarmed social-link junk rows
        val junkIds = promoDealDao.getAll()
            .filter { deal ->
                !deal.isBookmarked &&
                    !deal.isAlarmScheduled &&
                    HkExpressWebParser.isBlockedSocialOrChromeDraft(deal.title, deal.url)
            }
            .map { it.id }
        if (junkIds.isNotEmpty()) {
            promoDealDao.deleteByIds(junkIds)
        }

        // 2. Update old OFFICIAL_ALERTS URL to OFFICIAL_ALERTS_CN_URL
        val existingSources = feedSourceDao.getAll()
        for (source in existingSources) {
            if (source.type == FeedSourceType.OFFICIAL_ALERTS &&
                source.url != HkExpressWebParser.OFFICIAL_ALERTS_CN_URL
            ) {
                feedSourceDao.update(
                    source.copy(url = HkExpressWebParser.OFFICIAL_ALERTS_CN_URL),
                )
            }
        }

        // 3. Ensure homepage CN source exists
        val hasHomeCn = existingSources.any {
            it.url.trimEnd('/') == HkExpressWebParser.OFFICIAL_HOME_CN_URL.trimEnd('/')
        }
        if (!hasHomeCn) {
            feedSourceDao.insert(
                FeedSourceEntity(
                    name = "HK Express 官网首页推荐（简体中文）",
                    type = FeedSourceType.OFFICIAL_OFFERS_CN,
                    platform = PromoPlatform.WEBSITE,
                    url = HkExpressWebParser.OFFICIAL_HOME_CN_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
        }

        // 4. Reset sync cursors so next sync re-fetches with the new Sitecore parser
        feedSourceDao.resetAllSyncCursors()
        userPreferencesStore.setParserSchemaVersion(CURRENT_PARSER_SCHEMA_VERSION)
    }

    suspend fun setFeedSourceEnabled(sourceId: Long, enabled: Boolean) {
        feedSourceDao.setEnabled(sourceId, enabled)
    }

    suspend fun addCustomFeedSource(
        name: String,
        type: FeedSourceType,
        platform: PromoPlatform,
        url: String,
    ): Long {
        ensureDefaultSourcesSeeded()
        return feedSourceDao.insert(
            FeedSourceEntity(
                name = name.trim(),
                type = type,
                platform = platform,
                url = url.trim(),
                enabled = true,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteFeedSource(sourceId: Long) {
        feedSourceDao.deleteById(sourceId)
    }

    suspend fun syncCloudAggregatorFeedSource(enabled: Boolean, cloudBaseUrl: String?) {
        val existing = feedSourceDao.getByType(FeedSourceType.CLOUD_AGGREGATOR)
        val normalizedBase = cloudBaseUrl?.trim()?.trimEnd('/')
        if (enabled && !normalizedBase.isNullOrEmpty()) {
            val dealsUrl = "$normalizedBase/v1/deals?includePartner=1&limit=100"
            if (existing != null) {
                val urlChanged = existing.url != dealsUrl
                feedSourceDao.update(
                    existing.copy(
                        url = dealsUrl,
                        enabled = true,
                        etag = if (urlChanged) null else existing.etag,
                        lastModified = if (urlChanged) null else existing.lastModified,
                        lastError = if (urlChanged) null else existing.lastError,
                        consecutiveFailures = if (urlChanged) 0 else existing.consecutiveFailures,
                    ),
                )
            } else {
                feedSourceDao.insert(
                    FeedSourceEntity(
                        name = "Cloud Companion",
                        type = FeedSourceType.CLOUD_AGGREGATOR,
                        platform = PromoPlatform.WEBSITE,
                        url = dealsUrl,
                        enabled = true,
                        createdAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        } else if (existing != null) {
            feedSourceDao.setEnabled(existing.id, false)
        }
    }

    suspend fun syncAllEnabledSources(
        notifyNewDeals: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): PromoSyncSummary {
        ensureDefaultSourcesSeeded(nowEpochMs)
        val enabledSources = feedSourceDao.getEnabled().sortedBy { source ->
            if (PromoDeduplicator.isSimplifiedChineseUrl(source.url) ||
                source.type == FeedSourceType.OFFICIAL_OFFERS_CN
            ) {
                0
            } else {
                1
            }
        }
        if (enabledSources.isEmpty()) {
            return PromoSyncSummary(
                sourcesChecked = 0,
                sourcesSucceeded = 0,
                sourcesFailed = 0,
                newDealsInserted = 0,
                notifiedCount = 0,
            )
        }

        val prefs = userPreferencesStore.getSnapshot()
        val existingDeals = promoDealDao.getAll()
        val hadExistingDeals = existingDeals.isNotEmpty()
        val canonicalToDeal = HashMap<String, PromoDealEntity>(existingDeals.size)
        for (deal in existingDeals) {
            val canonical = PromoDeduplicator.canonicalLocaleAgnosticUrl(deal.url) ?: continue
            val current = canonicalToDeal[canonical]
            if (current == null ||
                (!PromoDeduplicator.isSimplifiedChineseUrl(current.url) &&
                    PromoDeduplicator.isSimplifiedChineseUrl(deal.url))
            ) {
                canonicalToDeal[canonical] = deal
            }
        }

        var succeeded = 0
        var failed = 0
        var totalNewDeals = 0
        var totalNotified = 0
        val errors = mutableListOf<String>()

        for (source in enabledSources) {
            val adapter = adapters.firstOrNull { source.type in it.supportedTypes }
            if (adapter == null) {
                continue
            }

            when (val result = adapter.fetch(source)) {
                is SourceFetchResult.NotModified -> {
                    succeeded++
                    feedSourceDao.recordSyncSuccess(
                        id = source.id,
                        etag = source.etag,
                        lastModified = source.lastModified,
                        syncedAtEpochMs = nowEpochMs,
                    )
                }

                is SourceFetchResult.Failure -> {
                    failed++
                    val errorMsg = "${source.name}: ${result.errorMessage} (${result.code})"
                    errors.add(errorMsg)
                    feedSourceDao.recordSyncFailure(
                        id = source.id,
                        error = result.errorMessage,
                        syncedAtEpochMs = nowEpochMs,
                    )
                }

                is SourceFetchResult.Updated -> {
                    succeeded++
                    val uniqueDrafts = PromoDeduplicator.deduplicateDrafts(result.drafts)
                    val newlyInserted = mutableListOf<PromoDealEntity>()

                    for (draft in uniqueDrafts) {
                        val entity = draft.toEntity(
                            fallbackSourceId = source.id,
                            discoveredAtEpochMs = nowEpochMs,
                        )
                        val canonicalUrl = PromoDeduplicator.canonicalLocaleAgnosticUrl(entity.url)
                        val existingSameCanonical = canonicalUrl?.let { canonicalToDeal[it] }
                        if (existingSameCanonical != null) {
                            val incomingIsCn = PromoDeduplicator.isSimplifiedChineseUrl(entity.url)
                            val existingIsCn = PromoDeduplicator.isSimplifiedChineseUrl(existingSameCanonical.url)
                            if (incomingIsCn && !existingIsCn) {
                                val updatedEntity = entity.copy(
                                    id = existingSameCanonical.id,
                                    isBookmarked = existingSameCanonical.isBookmarked,
                                    isRead = existingSameCanonical.isRead,
                                    isAlarmScheduled = existingSameCanonical.isAlarmScheduled,
                                    alarmTargetEpochMs = existingSameCanonical.alarmTargetEpochMs,
                                    discoveredAtEpochMs = existingSameCanonical.discoveredAtEpochMs,
                                )
                                promoDealDao.update(updatedEntity)
                                canonicalToDeal[canonicalUrl] = updatedEntity
                            }
                            continue
                        }

                        val insertedId = promoDealDao.insertIgnore(entity)
                        if (insertedId > 0L) {
                            val insertedEntity = entity.copy(id = insertedId)
                            totalNewDeals++
                            newlyInserted.add(insertedEntity)
                            if (canonicalUrl != null) {
                                canonicalToDeal[canonicalUrl] = insertedEntity
                            }
                        }
                    }

                    feedSourceDao.recordSyncSuccess(
                        id = source.id,
                        etag = result.etag ?: source.etag,
                        lastModified = result.lastModified ?: source.lastModified,
                        syncedAtEpochMs = nowEpochMs,
                    )

                    if (notifyNewDeals && hadExistingDeals && newlyInserted.isNotEmpty()) {
                        for (deal in newlyInserted) {
                            if (totalNotified >= MAX_NOTIFICATIONS_PER_SYNC) break
                            if (shouldNotifyForDeal(deal, prefs)) {
                                val posted = notificationDispatcher.postNewDealNotification(
                                    dealId = deal.id,
                                    title = deal.title,
                                    summary = deal.summary,
                                    priceLabel = deal.minPriceLabel,
                                    url = deal.url,
                                )
                                if (posted) totalNotified++
                            }
                        }
                    }
                }
            }
        }

        return PromoSyncSummary(
            sourcesChecked = enabledSources.size,
            sourcesSucceeded = succeeded,
            sourcesFailed = failed,
            newDealsInserted = totalNewDeals,
            notifiedCount = totalNotified,
            errors = errors,
        )
    }

    suspend fun addManualDeal(
        draft: PromoDealDraft,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        val entity = draft.toEntity(fallbackSourceId = draft.sourceId, discoveredAtEpochMs = nowEpochMs)
        val insertedId = promoDealDao.insertIgnore(entity)
        return if (insertedId > 0L) {
            insertedId
        } else {
            promoDealDao.getByContentHash(entity.contentHash)?.id ?: -1L
        }
    }

    suspend fun toggleBookmark(dealId: Long): Boolean {
        val current = promoDealDao.getById(dealId) ?: return false
        val next = !current.isBookmarked
        promoDealDao.setBookmarked(dealId, next)
        return next
    }

    suspend fun setBookmarked(dealId: Long, bookmarked: Boolean) {
        promoDealDao.setBookmarked(dealId, bookmarked)
    }

    suspend fun markAsRead(dealId: Long) {
        promoDealDao.setRead(dealId, true)
    }

    suspend fun scheduleFlashSaleAlarm(
        dealId: Long,
        saleStartEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<Long> {
        val deal = promoDealDao.getById(dealId) ?: return emptyList()
        val prefs = userPreferencesStore.getSnapshot()
        val scheduledTimes = exactAlarmScheduler.scheduleFlashSaleAlarms(
            dealId = deal.id,
            title = deal.title,
            summary = deal.summary,
            url = deal.url,
            saleStartEpochMillis = saleStartEpochMs,
            firstLeadMinutes = prefs.flashSaleLeadMinutesFirst,
            secondLeadMinutes = prefs.flashSaleLeadMinutesSecond,
            nowEpochMillis = nowEpochMs,
        )
        promoDealDao.updateAlarmSchedule(
            id = deal.id,
            scheduled = scheduledTimes.isNotEmpty(),
            targetEpochMs = if (scheduledTimes.isNotEmpty()) saleStartEpochMs else null,
        )
        return scheduledTimes
    }

    suspend fun cancelFlashSaleAlarm(dealId: Long) {
        exactAlarmScheduler.cancelFlashSaleAlarms(dealId)
        promoDealDao.updateAlarmSchedule(
            id = dealId,
            scheduled = false,
            targetEpochMs = null,
        )
    }

    suspend fun rescheduleAllActiveFlashSaleAlarms(
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Int {
        val activeAlarms = promoDealDao.getActiveScheduledAlarms(nowEpochMs)
        if (activeAlarms.isEmpty()) return 0
        val prefs = userPreferencesStore.getSnapshot()
        var rescheduled = 0
        for (deal in activeAlarms) {
            val targetMs = deal.alarmTargetEpochMs ?: continue
            val times = exactAlarmScheduler.scheduleFlashSaleAlarms(
                dealId = deal.id,
                title = deal.title,
                summary = deal.summary,
                url = deal.url,
                saleStartEpochMillis = targetMs,
                firstLeadMinutes = prefs.flashSaleLeadMinutesFirst,
                secondLeadMinutes = prefs.flashSaleLeadMinutesSecond,
                nowEpochMillis = nowEpochMs,
            )
            if (times.isNotEmpty()) {
                rescheduled++
            } else {
                promoDealDao.updateAlarmSchedule(deal.id, scheduled = false, targetEpochMs = null)
            }
        }
        return rescheduled
    }

    suspend fun deleteDeal(dealId: Long) {
        exactAlarmScheduler.cancelFlashSaleAlarms(dealId)
        promoDealDao.deleteById(dealId)
    }

    private fun shouldNotifyForDeal(deal: PromoDealEntity, prefs: UserPreferences): Boolean {
        if (deal.category == PromoCategory.PARTNER_OTHER && !prefs.includePartnerOffers) {
            return false
        }
        if (deal.category == PromoCategory.TRAVEL_ALERT || deal.category == PromoCategory.NEW_ROUTE) {
            return true
        }
        val watched = prefs.watchedAirportIatas
        if (watched.isEmpty() || deal.destinationIatas.isEmpty()) {
            return true
        }
        return deal.destinationIatas.any { it in watched }
    }

    private fun PromoDealDraft.toEntity(
        fallbackSourceId: Long?,
        discoveredAtEpochMs: Long,
    ): PromoDealEntity = PromoDealEntity(
        contentHash = PromoDeduplicator.computeContentHash(this),
        sourceId = sourceId ?: fallbackSourceId,
        platform = platform,
        category = category,
        title = title,
        summary = summary,
        url = url,
        imageUrl = imageUrl,
        minPriceLabel = minPriceLabel,
        minPriceHkd = minPriceHkd,
        fareTierHint = fareTierHint,
        promoCode = promoCode,
        destinationIatas = destinationIatas,
        saleStartEpochMs = saleStartEpochMs,
        saleEndEpochMs = saleEndEpochMs,
        travelWindowText = travelWindowText,
        publishedAtEpochMs = publishedAtEpochMs,
        discoveredAtEpochMs = discoveredAtEpochMs,
    )

    companion object {
        private const val MAX_NOTIFICATIONS_PER_SYNC = 3
        const val CURRENT_PARSER_SCHEMA_VERSION = 2

        fun defaultOfficialSources(nowEpochMs: Long = System.currentTimeMillis()): List<FeedSourceEntity> =
            listOf(
                FeedSourceEntity(
                    name = "HK Express 官网优惠（简体中文）",
                    type = FeedSourceType.OFFICIAL_OFFERS_CN,
                    platform = PromoPlatform.WEBSITE,
                    url = HkExpressWebParser.OFFICIAL_OFFERS_CN_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
                FeedSourceEntity(
                    name = "HK Express 官网首页推荐（简体中文）",
                    type = FeedSourceType.OFFICIAL_OFFERS_CN,
                    platform = PromoPlatform.WEBSITE,
                    url = HkExpressWebParser.OFFICIAL_HOME_CN_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
                FeedSourceEntity(
                    name = "HK Express 官网优惠（繁体香港）",
                    type = FeedSourceType.OFFICIAL_OFFERS_HK,
                    platform = PromoPlatform.WEBSITE,
                    url = HkExpressWebParser.OFFICIAL_OFFERS_HK_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
                FeedSourceEntity(
                    name = "HK Express 新闻中心（新航线/公告）",
                    type = FeedSourceType.OFFICIAL_MEDIA_HK,
                    platform = PromoPlatform.MEDIA_CENTRE,
                    url = HkExpressWebParser.OFFICIAL_MEDIA_HK_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
                FeedSourceEntity(
                    name = "HK Express 重要出行通告",
                    type = FeedSourceType.OFFICIAL_ALERTS,
                    platform = PromoPlatform.WEBSITE,
                    url = HkExpressWebParser.OFFICIAL_ALERTS_CN_URL,
                    enabled = true,
                    createdAtEpochMs = nowEpochMs,
                ),
            )
    }
}
