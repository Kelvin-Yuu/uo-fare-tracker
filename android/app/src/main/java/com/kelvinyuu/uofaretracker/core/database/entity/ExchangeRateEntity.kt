package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import kotlinx.serialization.Serializable

/**
 * Cached foreign exchange rate relative to 1 HKD (e.g. CNY -> 0.92 means 1 HKD = 0.92 CNY).
 */
@Serializable
@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey
    val currencyCode: CurrencyCode,
    val ratePerHkd: Double,
    val source: String = "default",
    val updatedAtEpochMs: Long = 0L,
)
