package com.kelvinyuu.uofaretracker.core.di

import android.content.Context
import androidx.room.Room
import com.kelvinyuu.uofaretracker.core.database.UoDatabase
import com.kelvinyuu.uofaretracker.core.database.dao.AirportDao
import com.kelvinyuu.uofaretracker.core.database.dao.BookingDao
import com.kelvinyuu.uofaretracker.core.database.dao.ExchangeRateDao
import com.kelvinyuu.uofaretracker.core.database.dao.FeedSourceDao
import com.kelvinyuu.uofaretracker.core.database.dao.PromoDealDao
import com.kelvinyuu.uofaretracker.core.database.dao.WatchedRouteDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideUoDatabase(
        @ApplicationContext context: Context,
    ): UoDatabase = Room.databaseBuilder(
        context,
        UoDatabase::class.java,
        UoDatabase.DATABASE_NAME,
    )
        .addMigrations(UoDatabase.MIGRATION_1_2)
        .fallbackToDestructiveMigration()
        .build()

    @Provides
    fun provideAirportDao(database: UoDatabase): AirportDao = database.airportDao()

    @Provides
    fun provideFeedSourceDao(database: UoDatabase): FeedSourceDao = database.feedSourceDao()

    @Provides
    fun providePromoDealDao(database: UoDatabase): PromoDealDao = database.promoDealDao()

    @Provides
    fun provideWatchedRouteDao(database: UoDatabase): WatchedRouteDao = database.watchedRouteDao()

    @Provides
    fun provideBookingDao(database: UoDatabase): BookingDao = database.bookingDao()

    @Provides
    fun provideExchangeRateDao(database: UoDatabase): ExchangeRateDao = database.exchangeRateDao()
}
