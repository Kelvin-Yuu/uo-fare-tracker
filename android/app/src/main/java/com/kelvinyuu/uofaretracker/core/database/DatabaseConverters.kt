package com.kelvinyuu.uofaretracker.core.database

import androidx.room.TypeConverter
import com.kelvinyuu.uofaretracker.core.domain.model.BookingChannel
import com.kelvinyuu.uofaretracker.core.domain.model.CurrencyCode
import com.kelvinyuu.uofaretracker.core.domain.model.FeedSourceType
import com.kelvinyuu.uofaretracker.core.domain.model.PromoCategory
import com.kelvinyuu.uofaretracker.core.domain.model.PromoPlatform
import com.kelvinyuu.uofaretracker.core.domain.model.UoFareTier
import com.kelvinyuu.uofaretracker.core.domain.model.WatchTripType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Room type converters for domain enums and string collections.
 */
class DatabaseConverters {

    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromPromoPlatform(value: PromoPlatform): String = value.name

    @TypeConverter
    fun toPromoPlatform(value: String): PromoPlatform = PromoPlatform.fromNameOrDefault(value)

    @TypeConverter
    fun fromPromoCategory(value: PromoCategory): String = value.name

    @TypeConverter
    fun toPromoCategory(value: String): PromoCategory = PromoCategory.fromNameOrDefault(value)

    @TypeConverter
    fun fromFeedSourceType(value: FeedSourceType): String = value.name

    @TypeConverter
    fun toFeedSourceType(value: String): FeedSourceType = FeedSourceType.fromNameOrDefault(value)

    @TypeConverter
    fun fromUoFareTier(value: UoFareTier): String = value.name

    @TypeConverter
    fun toUoFareTier(value: String): UoFareTier = UoFareTier.fromNameOrDefault(value)

    @TypeConverter
    fun fromCurrencyCode(value: CurrencyCode): String = value.name

    @TypeConverter
    fun toCurrencyCode(value: String): CurrencyCode = CurrencyCode.fromNameOrDefault(value)

    @TypeConverter
    fun fromBookingChannel(value: BookingChannel): String = value.name

    @TypeConverter
    fun toBookingChannel(value: String): BookingChannel = BookingChannel.fromNameOrDefault(value)

    @TypeConverter
    fun fromWatchTripType(value: WatchTripType): String = value.name

    @TypeConverter
    fun toWatchTripType(value: String): WatchTripType = WatchTripType.fromNameOrDefault(value)

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<String>>(value)
        }.getOrElse {
            value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
    }
}
