package com.kelvinyuu.uofaretracker.data.source

import com.kelvinyuu.uofaretracker.core.database.entity.WatchedRouteEntity
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.preferences.UserPreferencesStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FareProviderRouter @Inject constructor(
    private val serpApiFareProvider: SerpApiFareProvider,
    private val searchApiFareProvider: SearchApiFareProvider,
    private val travelpayoutsFareProvider: TravelpayoutsFareProvider,
    private val customHttpJsonFareProvider: CustomHttpJsonFareProvider,
    private val demoMockFareProvider: DemoMockFareProvider,
    private val userPreferencesStore: UserPreferencesStore,
) {
    suspend fun fetchFare(
        route: WatchedRouteEntity,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): FareProviderResult {
        val preference = FareProviderOption.fromCodeOrDefault(route.providerPreference, FareProviderOption.AUTO)

        return when (preference) {
            FareProviderOption.MANUAL_ONLY ->
                FareProviderResult.Unavailable("Route is set to manual entry only")

            FareProviderOption.DEMO_MOCK ->
                demoMockFareProvider.fetchLowestFare(route, nowEpochMs)

            FareProviderOption.SERP_API ->
                fetchWithQuotaCheck(serpApiFareProvider, route, nowEpochMs)

            FareProviderOption.SEARCH_API ->
                fetchWithQuotaCheck(searchApiFareProvider, route, nowEpochMs)

            FareProviderOption.TRAVELPAYOUTS ->
                travelpayoutsFareProvider.fetchLowestFare(route, nowEpochMs)

            FareProviderOption.CUSTOM_HTTP ->
                customHttpJsonFareProvider.fetchLowestFare(route, nowEpochMs)

            FareProviderOption.AUTO -> {
                val prefs = userPreferencesStore.getSnapshot()
                val chain = if (prefs.cloudFareProxyEnabled) {
                    listOf(
                        customHttpJsonFareProvider,
                        serpApiFareProvider,
                        searchApiFareProvider,
                        travelpayoutsFareProvider,
                    )
                } else {
                    listOf(
                        serpApiFareProvider,
                        searchApiFareProvider,
                        travelpayoutsFareProvider,
                        customHttpJsonFareProvider,
                    )
                }
                var sawQuotaLimit = false
                var lastFailure: FareProviderResult? = null

                for (provider in chain) {
                    val result = if (provider.option == FareProviderOption.SERP_API ||
                        provider.option == FareProviderOption.SEARCH_API
                    ) {
                        fetchWithQuotaCheck(provider, route, nowEpochMs)
                    } else {
                        provider.fetchLowestFare(route, nowEpochMs)
                    }

                    when (result) {
                        is FareProviderResult.Success -> return result
                        is FareProviderResult.Unavailable -> {
                            if (result.quotaLimited) sawQuotaLimit = true
                            lastFailure = result
                        }
                        is FareProviderResult.Error -> {
                            if (result.quotaLimited) sawQuotaLimit = true
                            lastFailure = result
                        }
                    }
                }

                when (val failure = lastFailure) {
                    is FareProviderResult.Error -> failure.copy(quotaLimited = failure.quotaLimited || sawQuotaLimit)
                    is FareProviderResult.Unavailable -> failure.copy(quotaLimited = failure.quotaLimited || sawQuotaLimit)
                    null -> FareProviderResult.Unavailable("No fare providers configured", quotaLimited = sawQuotaLimit)
                    is FareProviderResult.Success -> failure
                }
            }
        }
    }

    private suspend fun fetchWithQuotaCheck(
        provider: FarePriceProvider,
        route: WatchedRouteEntity,
        nowEpochMs: Long,
    ): FareProviderResult {
        val prefs = userPreferencesStore.getSnapshot()
        if (prefs.serpApiUsedCount >= prefs.serpApiMonthlyQuotaLimit) {
            return FareProviderResult.Unavailable(
                reason = "Monthly API quota limit reached (${prefs.serpApiUsedCount}/${prefs.serpApiMonthlyQuotaLimit})",
                quotaLimited = true,
            )
        }

        val result = provider.fetchLowestFare(route, nowEpochMs)
        if (result is FareProviderResult.Success) {
            userPreferencesStore.incrementSerpApiUsedCount(1)
        }
        return result
    }
}
