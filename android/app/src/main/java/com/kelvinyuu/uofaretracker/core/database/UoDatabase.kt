package com.kelvinyuu.uofaretracker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kelvinyuu.uofaretracker.core.database.dao.AirportDao
import com.kelvinyuu.uofaretracker.core.database.dao.BookingDao
import com.kelvinyuu.uofaretracker.core.database.dao.ExchangeRateDao
import com.kelvinyuu.uofaretracker.core.database.dao.FeedSourceDao
import com.kelvinyuu.uofaretracker.core.database.dao.PromoDealDao
import com.kelvinyuu.uofaretracker.core.database.dao.WatchedRouteDao
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.BookingOrderEntity
import com.kelvinyuu.uofaretracker.core.database.entity.ExchangeRateEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FlightSegmentEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PassengerAllowanceEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PriceSnapshotEntity
import com.kelvinyuu.uofaretracker.core.database.entity.PromoDealEntity
import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity

@Database(
    entities = [
        AirportEntity::class,
        FeedSourceEntity::class,
        PromoDealEntity::class,
        WatchedRouteEntity::class,
        PriceSnapshotEntity::class,
        BookingOrderEntity::class,
        FlightSegmentEntity::class,
        PassengerAllowanceEntity::class,
        ExchangeRateEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(DatabaseConverters::class)
abstract class UoDatabase : RoomDatabase() {
    abstract fun airportDao(): AirportDao
    abstract fun feedSourceDao(): FeedSourceDao
    abstract fun promoDealDao(): PromoDealDao
    abstract fun watchedRouteDao(): WatchedRouteDao
    abstract fun bookingDao(): BookingDao
    abstract fun exchangeRateDao(): ExchangeRateDao

    companion object {
        const val DATABASE_NAME: String = "uo_fare_tracker.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE watched_routes ADD COLUMN tripType TEXT NOT NULL DEFAULT 'ROUND_TRIP'")
                db.execSQL("ALTER TABLE watched_routes ADD COLUMN outboundFlightNumber TEXT")
                db.execSQL("ALTER TABLE watched_routes ADD COLUMN returnFlightNumber TEXT")
                db.execSQL("ALTER TABLE watched_routes ADD COLUMN legsJson TEXT")
                db.execSQL(
                    "UPDATE watched_routes SET tripType = CASE WHEN isRoundTrip = 1 THEN 'ROUND_TRIP' ELSE 'ONE_WAY' END",
                )
            }
        }
    }
}
