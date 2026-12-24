package com.kelvinyuu.uofaretracker.ui.common

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.kelvinyuu.uofaretracker.R
import com.kelvinyuu.uofaretracker.core.database.entity.AirportEntity
import com.kelvinyuu.uofaretracker.core.database.entity.FeedSourceEntity
import com.kelvinyuu.uofaretracker.core.domain.calculator.LccCostLineItem
import com.kelvinyuu.uofaretracker.core.domain.calculator.PriceDropReason
import com.kelvinyuu.uofaretracker.core.domain.model.AiProviderProtocol
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroup
import com.kelvinyuu.uofaretracker.core.domain.model.AirportGroupCatalog
import com.kelvinyuu.uofaretracker.core.domain.model.AppLanguage
import com.kelvinyuu.uofaretracker.core.domain.model.BookingChannel
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FareProviderOption
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.OtaPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import com.kelvinyuu.uofaretracker.ui.settings.ApiKeySlot
import java.util.Locale

@Composable
fun currentAppLocale(): Locale {
    val locales = LocalConfiguration.current.locales
    return if (!locales.isEmpty) locales[0] else Locale.getDefault()
}

fun Context.currentAppLocale(): Locale {
    val locales = resources.configuration.locales
    return if (!locales.isEmpty) locales[0] else Locale.getDefault()
}

fun AirportEntity.localizedName(
    language: AppLanguage = AppLanguage.SYSTEM,
    locale: Locale = Locale.getDefault(),
): String {
    return when (language) {
        AppLanguage.ZH_HANS -> nameZhHans
        AppLanguage.ZH_HANT -> nameZhHant
        AppLanguage.EN -> nameEn
        AppLanguage.SYSTEM -> {
            if (locale.language.equals("zh", ignoreCase = true)) {
                val isTraditional = locale.script.equals("Hant", ignoreCase = true) ||
                    locale.country.uppercase(Locale.US) in TRADITIONAL_CHINESE_REGIONS
                if (isTraditional) nameZhHant else nameZhHans
            } else {
                nameEn
            }
        }
    }.ifBlank { iata }
}

@Composable
fun AirportEntity.localizedName(): String = localizedName(AppLanguage.SYSTEM, currentAppLocale())

fun AirportEntity.localizedName(context: Context): String =
    localizedName(AppLanguage.SYSTEM, context.currentAppLocale())

private val TRADITIONAL_CHINESE_REGIONS = setOf("HK", "TW", "MO")

@StringRes
fun PromoCategory.labelResId(): Int = when (this) {
    PromoCategory.FLASH_SALE -> R.string.category_flash_sale
    PromoCategory.NEW_ROUTE -> R.string.category_new_route
    PromoCategory.TRAVEL_ALERT -> R.string.category_travel_alert
    PromoCategory.PARTNER_OTHER -> R.string.category_partner_other
}

@Composable
fun PromoCategory.localizedLabel(): String = stringResource(labelResId())

fun PromoCategory.localizedLabel(context: Context): String = context.getString(labelResId())

@StringRes
fun PromoPlatform.labelResId(): Int = when (this) {
    PromoPlatform.WEBSITE -> R.string.platform_website
    PromoPlatform.MEDIA_CENTRE -> R.string.platform_media_centre
    PromoPlatform.WECHAT_SERVICE -> R.string.platform_wechat_service
    PromoPlatform.WECHAT_MINI -> R.string.platform_wechat_mini
    PromoPlatform.XIAOHONGSHU -> R.string.platform_xiaohongshu
    PromoPlatform.EMAIL_NEWSLETTER -> R.string.platform_email_newsletter
    PromoPlatform.COMMUNITY_RSS -> R.string.platform_community_rss
}

@StringRes
fun PromoPlatform.shortLabelResId(): Int = when (this) {
    PromoPlatform.WEBSITE -> R.string.platform_short_website
    PromoPlatform.MEDIA_CENTRE -> R.string.platform_short_media_centre
    PromoPlatform.WECHAT_SERVICE -> R.string.platform_short_wechat_service
    PromoPlatform.WECHAT_MINI -> R.string.platform_short_wechat_mini
    PromoPlatform.XIAOHONGSHU -> R.string.platform_short_xiaohongshu
    PromoPlatform.EMAIL_NEWSLETTER -> R.string.platform_short_email_newsletter
    PromoPlatform.COMMUNITY_RSS -> R.string.platform_short_community_rss
}

@Composable
fun PromoPlatform.localizedLabel(): String = stringResource(labelResId())

@Composable
fun PromoPlatform.shortLabel(): String = stringResource(shortLabelResId())

fun PromoPlatform.shortLabel(context: Context): String = context.getString(shortLabelResId())

@StringRes
fun UoFareTier.nameResId(): Int = when (this) {
    UoFareTier.ULTRA_LITE -> R.string.tier_ultra_lite
    UoFareTier.LITE -> R.string.tier_lite
    UoFareTier.ESSENTIAL -> R.string.tier_essential
    UoFareTier.MAX -> R.string.tier_max
}

@StringRes
fun UoFareTier.baggageWarningResId(): Int = when (this) {
    UoFareTier.ULTRA_LITE -> R.string.tier_ultra_lite_baggage_warning
    UoFareTier.LITE -> R.string.tier_lite_baggage_warning
    UoFareTier.ESSENTIAL -> R.string.tier_essential_baggage_warning
    UoFareTier.MAX -> R.string.tier_max_baggage_warning
}

@Composable
fun UoFareTier.localizedName(): String = stringResource(nameResId())

fun UoFareTier.localizedName(context: Context): String = context.getString(nameResId())

@Composable
fun UoFareTier.localizedBaggageWarning(): String = stringResource(baggageWarningResId())

fun UoFareTier.localizedBaggageWarning(context: Context): String =
    context.getString(baggageWarningResId())

@StringRes
fun BookingChannel.nameResId(): Int = when (this) {
    BookingChannel.OFFICIAL_WEB -> R.string.booking_channel_official_web
    BookingChannel.WECHAT_MINI -> R.string.booking_channel_wechat_mini
    BookingChannel.OFFICIAL_APP -> R.string.booking_channel_official_app
    BookingChannel.OTA -> R.string.booking_channel_ota
}

@Composable
fun BookingChannel.localizedName(): String = stringResource(nameResId())

fun BookingChannel.localizedName(context: Context): String = context.getString(nameResId())

@StringRes
fun CurrencyCode.shortNameResId(): Int = when (this) {
    CurrencyCode.CNY -> R.string.currency_short_cny
    CurrencyCode.HKD -> R.string.currency_short_hkd
    CurrencyCode.MOP -> R.string.currency_short_mop
}

@StringRes
fun CurrencyCode.fullNameResId(): Int = when (this) {
    CurrencyCode.CNY -> R.string.currency_cny
    CurrencyCode.HKD -> R.string.currency_hkd
    CurrencyCode.MOP -> R.string.currency_mop
}

@Composable
fun CurrencyCode.localizedShortName(): String = stringResource(shortNameResId())

@Composable
fun CurrencyCode.localizedFullName(): String = stringResource(fullNameResId())

@StringRes
fun AppLanguage.nameResId(): Int = when (this) {
    AppLanguage.ZH_HANS -> R.string.lang_zh_hans
    AppLanguage.ZH_HANT -> R.string.lang_zh_hant
    AppLanguage.EN -> R.string.lang_en
    AppLanguage.SYSTEM -> R.string.lang_system
}

@Composable
fun AppLanguage.localizedName(): String = stringResource(nameResId())

fun AppLanguage.localizedName(context: Context): String = context.getString(nameResId())

@StringRes
fun ApiKeySlot.titleResId(): Int = when (this) {
    ApiKeySlot.SERP_API -> R.string.apikey_serp_title
    ApiKeySlot.SEARCH_API -> R.string.apikey_search_title
    ApiKeySlot.TRAVELPAYOUTS -> R.string.apikey_tp_title
    ApiKeySlot.AI_PARSER -> R.string.apikey_ai_title
}

@StringRes
fun ApiKeySlot.subtitleResId(): Int = when (this) {
    ApiKeySlot.SERP_API -> R.string.apikey_serp_subtitle
    ApiKeySlot.SEARCH_API -> R.string.apikey_search_subtitle
    ApiKeySlot.TRAVELPAYOUTS -> R.string.apikey_tp_subtitle
    ApiKeySlot.AI_PARSER -> R.string.apikey_ai_subtitle
}

@StringRes
fun ApiKeySlot.placeholderResId(): Int = when (this) {
    ApiKeySlot.SERP_API -> R.string.apikey_serp_placeholder
    ApiKeySlot.SEARCH_API -> R.string.apikey_search_placeholder
    ApiKeySlot.TRAVELPAYOUTS -> R.string.apikey_tp_placeholder
    ApiKeySlot.AI_PARSER -> R.string.apikey_ai_placeholder
}

@Composable
fun ApiKeySlot.localizedTitle(): String = stringResource(titleResId())

fun ApiKeySlot.localizedTitle(context: Context): String = context.getString(titleResId())

@Composable
fun ApiKeySlot.localizedSubtitle(): String = stringResource(subtitleResId())

@Composable
fun ApiKeySlot.localizedPlaceholder(): String = stringResource(placeholderResId())

fun FeedSourceEntity.localizedName(context: Context): String = when (type) {
    FeedSourceType.OFFICIAL_OFFERS_HK -> context.getString(R.string.feed_source_official_offers_hk)
    FeedSourceType.OFFICIAL_OFFERS_CN -> context.getString(R.string.feed_source_official_offers_cn)
    FeedSourceType.OFFICIAL_MEDIA_HK -> context.getString(R.string.feed_source_official_media_hk)
    FeedSourceType.OFFICIAL_ALERTS -> context.getString(R.string.feed_source_official_alerts)
    FeedSourceType.RSS -> name.ifBlank { context.getString(R.string.feed_source_rss) }
    FeedSourceType.WEBHOOK -> name.ifBlank { context.getString(R.string.feed_source_webhook) }
    FeedSourceType.LOCAL_NOTIF -> name.ifBlank { context.getString(R.string.feed_source_local_notif) }
    FeedSourceType.CLOUD_AGGREGATOR -> context.getString(R.string.feed_source_cloud_aggregator)
}

@Composable
fun FeedSourceEntity.localizedName(): String = when (type) {
    FeedSourceType.OFFICIAL_OFFERS_HK -> stringResource(R.string.feed_source_official_offers_hk)
    FeedSourceType.OFFICIAL_OFFERS_CN -> stringResource(R.string.feed_source_official_offers_cn)
    FeedSourceType.OFFICIAL_MEDIA_HK -> stringResource(R.string.feed_source_official_media_hk)
    FeedSourceType.OFFICIAL_ALERTS -> stringResource(R.string.feed_source_official_alerts)
    FeedSourceType.RSS -> name.ifBlank { stringResource(R.string.feed_source_rss) }
    FeedSourceType.WEBHOOK -> name.ifBlank { stringResource(R.string.feed_source_webhook) }
    FeedSourceType.LOCAL_NOTIF -> name.ifBlank { stringResource(R.string.feed_source_local_notif) }
    FeedSourceType.CLOUD_AGGREGATOR -> stringResource(R.string.feed_source_cloud_aggregator)
}

@Composable
fun LccCostLineItem.localizedLabel(): String {
    val locale = currentAppLocale()
    return if (locale.language.equals("en", ignoreCase = true)) labelEn else labelZh
}

fun AirportGroup.localizedName(
    language: AppLanguage = AppLanguage.SYSTEM,
    locale: Locale = Locale.getDefault(),
): String {
    return when (language) {
        AppLanguage.ZH_HANS -> nameZhHans
        AppLanguage.ZH_HANT -> nameZhHant
        AppLanguage.EN -> nameEn
        AppLanguage.SYSTEM -> {
            if (locale.language.equals("zh", ignoreCase = true)) {
                val isTraditional = locale.script.equals("Hant", ignoreCase = true) ||
                    locale.country.uppercase(Locale.US) in TRADITIONAL_CHINESE_REGIONS
                if (isTraditional) nameZhHant else nameZhHans
            } else {
                nameEn
            }
        }
    }.ifBlank { code }
}

@Composable
fun AirportGroup.localizedName(): String = localizedName(AppLanguage.SYSTEM, currentAppLocale())

@Composable
fun resolveAirportOrGroupLabel(code: String, airports: List<AirportEntity>): String {
    AirportGroupCatalog.findByCode(code)?.let { return it.localizedName() }
    airports.firstOrNull { it.iata.equals(code, ignoreCase = true) }?.let { return it.localizedName() }
    return code
}

@StringRes
fun WatchTripType.labelResId(): Int = when (this) {
    WatchTripType.ONE_WAY -> R.string.watch_trip_one_way
    WatchTripType.ROUND_TRIP -> R.string.watch_trip_round_trip
    WatchTripType.MULTI_CITY -> R.string.watch_trip_multi_city
}

@Composable
fun WatchTripType.localizedLabel(): String = stringResource(labelResId())

@StringRes
fun FareProviderOption.labelResId(): Int = when (this) {
    FareProviderOption.AUTO -> R.string.fare_provider_auto
    FareProviderOption.SERP_API -> R.string.fare_provider_serp_api
    FareProviderOption.SEARCH_API -> R.string.fare_provider_search_api
    FareProviderOption.TRAVELPAYOUTS -> R.string.fare_provider_travelpayouts
    FareProviderOption.CUSTOM_HTTP -> R.string.fare_provider_custom_http
    FareProviderOption.DEMO_MOCK -> R.string.fare_provider_demo_mock
    FareProviderOption.MANUAL_ONLY -> R.string.fare_provider_manual_only
}

@Composable
fun FareProviderOption.localizedLabel(): String = stringResource(labelResId())

@StringRes
fun OtaPlatform.labelResId(): Int = when (this) {
    OtaPlatform.HK_EXPRESS -> R.string.ota_hk_express
    OtaPlatform.CTRIP -> R.string.ota_ctrip
    OtaPlatform.FLIGGY -> R.string.ota_fliggy
    OtaPlatform.QUNAR -> R.string.ota_qunar
    OtaPlatform.GOOGLE_FLIGHTS -> R.string.ota_google_flights
    OtaPlatform.OTHER -> R.string.ota_other
}

@Composable
fun OtaPlatform.localizedLabel(): String = stringResource(labelResId())

@StringRes
fun PriceDropReason.labelResId(): Int = when (this) {
    PriceDropReason.HIT_TARGET -> R.string.price_drop_hit_target
    PriceDropReason.DROP_15_PERCENT_VS_AVG -> R.string.price_drop_15_pct_avg
    PriceDropReason.NEW_HISTORICAL_LOW -> R.string.price_drop_new_low
}

@Composable
fun PriceDropReason.localizedLabel(): String = stringResource(labelResId())

@StringRes
fun AiProviderProtocol.labelResId(): Int = when (this) {
    AiProviderProtocol.GEMINI -> R.string.ai_protocol_gemini
    AiProviderProtocol.OPENAI_COMPATIBLE -> R.string.ai_protocol_openai_compatible
}

@Composable
fun AiProviderProtocol.localizedLabel(): String = stringResource(labelResId())

fun AiProviderProtocol.localizedLabel(context: Context): String = context.getString(labelResId())
