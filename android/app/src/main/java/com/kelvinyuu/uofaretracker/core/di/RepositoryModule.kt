package com.kelvinyuu.uofaretracker.core.di

import com.kelvinyuu.uofaretracker.data.source.CloudAggregatorSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.HkExpressOfficialSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.PromoSourceAdapter
import com.kelvinyuu.uofaretracker.data.source.RssWebhookSourceAdapter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/**
 * Binds pluggable [PromoSourceAdapter] implementations into Hilt's multibinding set.
 * Repositories (`AirportRepository`, `ExchangeRateRepository`, `PromoRepository`, `TripRepository`)
 * are provided directly via `@Singleton` + `@Inject` constructors.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    @IntoSet
    abstract fun bindHkExpressOfficialSourceAdapter(
        adapter: HkExpressOfficialSourceAdapter,
    ): PromoSourceAdapter

    @Binds
    @Singleton
    @IntoSet
    abstract fun bindRssWebhookSourceAdapter(
        adapter: RssWebhookSourceAdapter,
    ): PromoSourceAdapter

    @Binds
    @Singleton
    @IntoSet
    abstract fun bindCloudAggregatorSourceAdapter(
        adapter: CloudAggregatorSourceAdapter,
    ): PromoSourceAdapter
}
