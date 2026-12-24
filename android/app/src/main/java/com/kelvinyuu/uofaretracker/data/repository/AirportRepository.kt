package com.kelvinyuu.uofaretracker.data.repository

import android.content.Context
import com.kelvinyuu.uofaretracker.core.database.dao.AirportDao
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Provides HK Express airport reference data, lazily seeding [AirportDao]
 * from `assets/uo_airports.json` on first access.
 */
@Singleton
class AirportRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val airportDao: AirportDao,
    private val json: Json,
) {
    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    fun observeAirports(): Flow<List<AirportEntity>> = flow {
        ensureSeeded()
        emitAll(airportDao.observeAll())
    }

    fun observeAirportsByRegion(region: String): Flow<List<AirportEntity>> = flow {
        ensureSeeded()
        emitAll(airportDao.observeByRegion(region))
    }

    fun searchAirports(query: String): Flow<List<AirportEntity>> = flow {
        ensureSeeded()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            emitAll(airportDao.observeAll())
        } else {
            emitAll(airportDao.search(trimmed))
        }
    }

    suspend fun getAllAirports(): List<AirportEntity> {
        ensureSeeded()
        return airportDao.getAll()
    }

    suspend fun getByIata(iata: String): AirportEntity? {
        ensureSeeded()
        return airportDao.getByIata(iata.trim().uppercase(Locale.US))
    }

    suspend fun getByIatas(iatas: List<String>): Map<String, AirportEntity> {
        ensureSeeded()
        val normalized = iatas.map { it.trim().uppercase(Locale.US) }.distinct()
        if (normalized.isEmpty()) return emptyMap()
        return airportDao.getByIatas(normalized).associateBy { it.iata }
    }

    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            if (airportDao.count() > 0) {
                seeded = true
                return
            }
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(AIRPORTS_ASSET_FILE).bufferedReader().use { reader ->
                        val raw = reader.readText()
                        json.decodeFromString(ListSerializer(AirportEntity.serializer()), raw)
                    }
                }.getOrDefault(emptyList())
            }
            if (parsed.isNotEmpty()) {
                airportDao.upsertAll(parsed)
                seeded = true
            }
        }
    }

    companion object {
        const val AIRPORTS_ASSET_FILE = "uo_airports.json"
    }
}
