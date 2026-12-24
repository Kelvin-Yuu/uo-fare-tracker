package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface PromoDealDao {

    @Query("SELECT * FROM promo_deals ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC")
    fun observeAll(): Flow<List<PromoDealEntity>>

    @Query("SELECT * FROM promo_deals ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC")
    suspend fun getAll(): List<PromoDealEntity>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE (:includePartner = 1 OR category != 'PARTNER_OTHER')
        ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC
        """
    )
    fun observeFiltered(includePartner: Boolean): Flow<List<PromoDealEntity>>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE category = :category
        ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC
        """
    )
    fun observeByCategory(category: PromoCategory): Flow<List<PromoDealEntity>>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE isBookmarked = 1
        ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC
        """
    )
    fun observeBookmarked(): Flow<List<PromoDealEntity>>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE (:includePartner = 1 OR category != 'PARTNER_OTHER')
          AND (
              title LIKE '%' || :query || '%'
              OR summary LIKE '%' || :query || '%'
              OR destinationIatas LIKE '%' || :query || '%'
              OR promoCode LIKE '%' || :query || '%'
          )
        ORDER BY COALESCE(publishedAtEpochMs, discoveredAtEpochMs) DESC, id DESC
        """
    )
    fun search(query: String, includePartner: Boolean): Flow<List<PromoDealEntity>>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE isAlarmScheduled = 1 AND alarmTargetEpochMs IS NOT NULL
        ORDER BY alarmTargetEpochMs ASC
        """
    )
    fun observeScheduledAlarms(): Flow<List<PromoDealEntity>>

    @Query(
        """
        SELECT * FROM promo_deals
        WHERE isAlarmScheduled = 1
          AND alarmTargetEpochMs IS NOT NULL
          AND alarmTargetEpochMs > :nowEpochMs
        ORDER BY alarmTargetEpochMs ASC
        """
    )
    suspend fun getActiveScheduledAlarms(nowEpochMs: Long): List<PromoDealEntity>

    @Query("SELECT * FROM promo_deals WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PromoDealEntity?

    @Query("SELECT * FROM promo_deals WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<PromoDealEntity?>

    @Query("SELECT * FROM promo_deals WHERE contentHash = :contentHash LIMIT 1")
    suspend fun getByContentHash(contentHash: String): PromoDealEntity?

    @Query("SELECT contentHash FROM promo_deals")
    suspend fun getAllContentHashes(): List<String>

    @Query("SELECT COUNT(*) FROM promo_deals")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(deal: PromoDealEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(deals: List<PromoDealEntity>): List<Long>

    @Update
    suspend fun update(deal: PromoDealEntity)

    @Query("UPDATE promo_deals SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: Long, bookmarked: Boolean)

    @Query("UPDATE promo_deals SET isRead = :read WHERE id = :id")
    suspend fun setRead(id: Long, read: Boolean)

    @Query(
        """
        UPDATE promo_deals
        SET isAlarmScheduled = :scheduled,
            alarmTargetEpochMs = :targetEpochMs
        WHERE id = :id
        """
    )
    suspend fun updateAlarmSchedule(id: Long, scheduled: Boolean, targetEpochMs: Long?)

    @Query("DELETE FROM promo_deals WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM promo_deals WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query(
        """
        DELETE FROM promo_deals
        WHERE isBookmarked = 0
          AND isAlarmScheduled = 0
          AND discoveredAtEpochMs < :beforeEpochMs
        """
    )
    suspend fun pruneOldDeals(beforeEpochMs: Long): Int
}
