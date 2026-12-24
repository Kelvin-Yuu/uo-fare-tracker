package com.kelvinyuu.uofaretracker.core.parser

import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class UoBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long,
    val appId: String = "com.kelvinyuu.uofaretracker",
    val orders: List<BookingOrderEntity> = emptyList(),
    val segments: List<FlightSegmentEntity> = emptyList(),
    val passengers: List<PassengerAllowanceEntity> = emptyList(),
    val feedSources: List<FeedSourceEntity> = emptyList(),
    val watchedRoutes: List<WatchedRouteEntity> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed interface BackupImportResult {
    data class Success(val payload: UoBackupPayload) : BackupImportResult
    data class Invalid(val reason: String) : BackupImportResult
}

/**
 * Serializes and deserializes local Room data (Orders + Segments + Passengers + FeedSources +
 * WatchedRoutes) into a versioned JSON snapshot for personal offline backup and restore.
 */
@Singleton
class BackupJsonSerializer @Inject constructor(
    private val json: Json,
) {
    private val prettyJson: Json by lazy {
        Json(json) {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    fun export(
        orders: List<BookingOrderEntity>,
        segments: List<FlightSegmentEntity>,
        passengers: List<PassengerAllowanceEntity>,
        feedSources: List<FeedSourceEntity>,
        watchedRoutes: List<WatchedRouteEntity>,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val payload = UoBackupPayload(
            schemaVersion = UoBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtEpochMs = exportedAtEpochMs,
            orders = orders,
            segments = segments,
            passengers = passengers,
            feedSources = feedSources,
            watchedRoutes = watchedRoutes,
        )
        return prettyJson.encodeToString(UoBackupPayload.serializer(), payload)
    }

    fun import(rawJson: String): BackupImportResult {
        if (rawJson.isBlank()) {
            return BackupImportResult.Invalid("备份文件为空")
        }
        return try {
            val payload = prettyJson.decodeFromString(UoBackupPayload.serializer(), rawJson)
            if (payload.schemaVersion < 1 || payload.schemaVersion > MAX_SUPPORTED_SCHEMA_VERSION) {
                return BackupImportResult.Invalid(
                    "不支持的备份版本号: v${payload.schemaVersion}（当前仅支持 v1–v$MAX_SUPPORTED_SCHEMA_VERSION）",
                )
            }
            BackupImportResult.Success(payload)
        } catch (e: SerializationException) {
            BackupImportResult.Invalid("备份 JSON 格式无效：${e.message ?: "解析失败"}")
        } catch (e: IllegalArgumentException) {
            BackupImportResult.Invalid("备份数据结构无效：${e.message ?: "参数错误"}")
        }
    }

    companion object {
        const val MAX_SUPPORTED_SCHEMA_VERSION = UoBackupPayload.CURRENT_SCHEMA_VERSION
    }
}
