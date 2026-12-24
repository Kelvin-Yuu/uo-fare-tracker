package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedSourceDao {

    @Query("SELECT * FROM feed_sources ORDER BY id ASC")
    fun observeAll(): Flow<List<FeedSourceEntity>>

    @Query("SELECT * FROM feed_sources ORDER BY id ASC")
    suspend fun getAll(): List<FeedSourceEntity>

    @Query("SELECT * FROM feed_sources WHERE enabled = 1 ORDER BY id ASC")
    fun observeEnabled(): Flow<List<FeedSourceEntity>>

    @Query("SELECT * FROM feed_sources WHERE enabled = 1 ORDER BY id ASC")
    suspend fun getEnabled(): List<FeedSourceEntity>

    @Query("SELECT * FROM feed_sources WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FeedSourceEntity?

    @Query("SELECT * FROM feed_sources WHERE type = :type LIMIT 1")
    suspend fun getByType(type: FeedSourceType): FeedSourceEntity?

    @Query("SELECT COUNT(*) FROM feed_sources")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(source: FeedSourceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sources: List<FeedSourceEntity>): List<Long>

    @Update
    suspend fun update(source: FeedSourceEntity)

    @Query("UPDATE feed_sources SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query(
        """
        UPDATE feed_sources
        SET etag = :etag,
            lastModified = :lastModified,
            lastSyncedAtEpochMs = :syncedAtEpochMs,
            lastSuccessAtEpochMs = :syncedAtEpochMs,
            lastError = NULL,
            consecutiveFailures = 0
        WHERE id = :id
        """
    )
    suspend fun recordSyncSuccess(
        id: Long,
        etag: String?,
        lastModified: String?,
        syncedAtEpochMs: Long,
    )

    @Query(
        """
        UPDATE feed_sources
        SET lastSyncedAtEpochMs = :syncedAtEpochMs,
            lastError = :error,
            consecutiveFailures = consecutiveFailures + 1
        WHERE id = :id
        """
    )
    suspend fun recordSyncFailure(
        id: Long,
        error: String,
        syncedAtEpochMs: Long,
    )

    @Query("UPDATE feed_sources SET etag = NULL, lastModified = NULL")
    suspend fun resetAllSyncCursors()

    @Query("DELETE FROM feed_sources WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM feed_sources")
    suspend fun deleteAll()
}
