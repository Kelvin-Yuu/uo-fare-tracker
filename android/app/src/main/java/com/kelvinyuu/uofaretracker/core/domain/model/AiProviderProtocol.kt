package com.kelvinyuu.uofaretracker.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Supported AI provider protocols for poster/text extraction.
 */
@Serializable
enum class AiProviderProtocol {
    GEMINI,
    OPENAI_COMPATIBLE;

    companion object {
        fun fromNameOrDefault(
            name: String?,
            default: AiProviderProtocol = GEMINI,
        ): AiProviderProtocol {
            if (name.isNullOrBlank()) return default
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: default
        }
    }
}
