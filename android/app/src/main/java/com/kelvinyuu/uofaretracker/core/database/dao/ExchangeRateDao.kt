package com.kelvinyuu.uofaretracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kelvinyuu.uofaretracker.core.database.entity.ExchangeRateEntity
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import kotlinx.coroutines.flow.Flow

@Dao
interface ExchangeRateDao {

    @Query("SELECT * FROM exchange_rates ORDER BY currencyCode ASC")
    fun observeAll(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates ORDER BY currencyCode ASC")
    suspend fun getAll(): List<ExchangeRateEntity>

    @Query("SELECT * FROM exchange_rates WHERE currencyCode = :currencyCode LIMIT 1")
    suspend fun getByCurrency(currencyCode: CurrencyCode): ExchangeRateEntity?

    @Query("SELECT MAX(updatedAtEpochMs) FROM exchange_rates")
    suspend fun getLastUpdatedAtEpochMs(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rates: List<ExchangeRateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rate: ExchangeRateEntity)
}
