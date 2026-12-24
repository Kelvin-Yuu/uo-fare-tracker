package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AirportDao {

    @Query("SELECT * FROM airports ORDER BY region ASC, iata ASC")
    fun observeAll(): Flow<List<AirportEntity>>

    @Query("SELECT * FROM airports ORDER BY region ASC, iata ASC")
    suspend fun getAll(): List<AirportEntity>

    @Query("SELECT * FROM airports WHERE iata = :iata LIMIT 1")
    suspend fun getByIata(iata: String): AirportEntity?

    @Query("SELECT * FROM airports WHERE iata IN (:iatas)")
    suspend fun getByIatas(iatas: List<String>): List<AirportEntity>

    @Query("SELECT * FROM airports WHERE region = :region ORDER BY iata ASC")
    fun observeByRegion(region: String): Flow<List<AirportEntity>>

    @Query(
        """
        SELECT * FROM airports
        WHERE iata LIKE '%' || :query || '%'
           OR nameZhHans LIKE '%' || :query || '%'
           OR nameZhHant LIKE '%' || :query || '%'
           OR nameEn LIKE '%' || :query || '%'
        ORDER BY iata ASC
        """
    )
    fun search(query: String): Flow<List<AirportEntity>>

    @Query("SELECT COUNT(*) FROM airports")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(airports: List<AirportEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(airport: AirportEntity)
}
