package com.nexora.jarvis.ai

/**
 * Roles and payloads shared by every AI provider. Provider-specific JSON stays
 * outside the UI and conversation layer.
 */
enum class AiRole { SYSTEM, USER, ASSISTANT }

data class AiMessage(
    val role: AiRole,
    val content: String
)

data class AiRequest(
    val messages: List<AiMessage>,
    val maxOutputTokens: Int = 1200
)

data class AiResponse(
    val text: String,
    val providerId: String,
    val modelId: String
)

/** Implementations must obtain credentials from a protected runtime source. */
interface AiProvider {
    val providerId: String
    val modelId: String

    suspend fun generate(request: AiRequest): AiResponse
}

sealed interface AiTurnResult {
    data class Success(val response: AiResponse) : AiTurnResult
    data object ProviderNotConfigured : AiTurnResult
    data object EmptyMessage : AiTurnResult
    data object MessageTooLong : AiTurnResult
    data object EmptyProviderResponse : AiTurnResult
    data class ProviderFailure(val category: FailureCategory) : AiTurnResult
}

enum class FailureCategory {
    NETWORK,
    AUTHENTICATION,
    RATE_LIMIT,
    SERVER,
    UNKNOWN
}
