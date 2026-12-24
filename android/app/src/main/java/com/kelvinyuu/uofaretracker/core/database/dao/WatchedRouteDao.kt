package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchedRouteDao {

    @Query("SELECT * FROM watched_routes ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeAllRoutes(): Flow<List<WatchedRouteEntity>>

    @Query("SELECT * FROM watched_routes ORDER BY createdAtEpochMs DESC, id DESC")
    suspend fun getAllRoutes(): List<WatchedRouteEntity>

    @Query("SELECT * FROM watched_routes WHERE enabled = 1 ORDER BY id ASC")
    suspend fun getEnabledRoutes(): List<WatchedRouteEntity>

    @Query("SELECT * FROM watched_routes WHERE id = :id LIMIT 1")
    suspend fun getRouteById(id: Long): WatchedRouteEntity?

    @Query("SELECT * FROM watched_routes WHERE id = :id LIMIT 1")
    fun observeRouteById(id: Long): Flow<WatchedRouteEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoute(route: WatchedRouteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutes(routes: List<WatchedRouteEntity>): List<Long>

    @Update
    suspend fun updateRoute(route: WatchedRouteEntity)

    @Query("UPDATE watched_routes SET enabled = :enabled WHERE id = :id")
    suspend fun setRouteEnabled(id: Long, enabled: Boolean)

    @Query(
        """
        UPDATE watched_routes
        SET lastCheckedAtEpochMs = :checkedAtEpochMs,
            lowestObservedMinor = :lowestMinor,
            lowestObservedCurrency = :currency
        WHERE id = :id
        """
    )
    suspend fun updateLowestObserved(
        id: Long,
        lowestMinor: Long?,
        currency: CurrencyCode?,
        checkedAtEpochMs: Long,
    )

    @Query("DELETE FROM watched_routes WHERE id = :id")
    suspend fun deleteRouteById(id: Long)

    @Query("DELETE FROM watched_routes")
    suspend fun deleteAllRoutes()

    @Query("SELECT * FROM price_snapshots WHERE routeId = :routeId ORDER BY capturedAtEpochMs DESC")
    fun observeSnapshotsForRoute(routeId: Long): Flow<List<PriceSnapshotEntity>>

    @Query("SELECT * FROM price_snapshots WHERE routeId = :routeId ORDER BY capturedAtEpochMs DESC LIMIT 1")
    suspend fun getLatestSnapshotForRoute(routeId: Long): PriceSnapshotEntity?

    @Query("SELECT * FROM price_snapshots WHERE routeId = :routeId ORDER BY priceMinor ASC LIMIT 1")
    suspend fun getLowestSnapshotForRoute(routeId: Long): PriceSnapshotEntity?

    @Query("SELECT * FROM price_snapshots ORDER BY capturedAtEpochMs DESC")
    suspend fun getAllSnapshots(): List<PriceSnapshotEntity>

    @Query("SELECT * FROM price_snapshots ORDER BY capturedAtEpochMs ASC, id ASC")
    fun observeAllSnapshots(): Flow<List<PriceSnapshotEntity>>

    @Query("SELECT * FROM price_snapshots WHERE routeId = :routeId ORDER BY capturedAtEpochMs ASC, id ASC")
    suspend fun getSnapshotsForRoute(routeId: Long): List<PriceSnapshotEntity>

    @Query("DELETE FROM watched_routes WHERE providerPreference = :providerPreference")
    suspend fun deleteRoutesByProvider(providerPreference: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: PriceSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshots(snapshots: List<PriceSnapshotEntity>): List<Long>

    @Query("DELETE FROM price_snapshots WHERE routeId = :routeId")
    suspend fun deleteSnapshotsForRoute(routeId: Long)
}
