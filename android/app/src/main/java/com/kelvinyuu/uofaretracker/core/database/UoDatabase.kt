package com.kelvinyuu.uofaretracker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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
    version = 1,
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
    }
}
