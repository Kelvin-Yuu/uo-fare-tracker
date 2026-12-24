package com.kelvinyuu.uofaretracker.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * HK Express airport / hub reference row, seeded from `assets/uo_airports.json`.
 */
@Serializable
@Entity(tableName = "airports")
data class AirportEntity(
    @PrimaryKey
    val iata: String,
    val nameZhHans: String,
    val nameZhHant: String,
    val nameEn: String,
    val region: String,
    val timezone: String,
    val supportsOnlineCheckIn: Boolean = true,
    val departureTerminalHint: String = "",
)
