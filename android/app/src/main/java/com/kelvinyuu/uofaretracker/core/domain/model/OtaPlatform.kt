package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class OtaPlatform(val id: String) {
    HK_EXPRESS("HK_EXPRESS"),
    CTRIP("CTRIP"),
    FLIGGY("FLIGGY"),
    QUNAR("QUNAR"),
    GOOGLE_FLIGHTS("GOOGLE_FLIGHTS"),
    OTHER("OTHER");
}
