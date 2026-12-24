package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class WatchedRouteLeg(
    val originIata: String,
    val destinationIata: String,
    val departDateIso: String,
    val preferredFlightNumber: String? = null,
)
