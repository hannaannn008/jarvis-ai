package com.nexora.jarvis.ai

/**
 * Single entry point for text and speech transcripts.
 *
 * This class deliberately has no Android UI or provider-specific dependencies.
 * A future backend adapter can be injected without changing the conversation UI.
 */
class AiConversationEngine(
    private val provider: AiProvider?,
    private val maxHistoryMessages: Int = DEFAULT_MAX_HISTORY_MESSAGES,
    private val maxUserMessageCharacters: Int = DEFAULT_MAX_USER_MESSAGE_CHARACTERS
) {
    suspend fun send(
        history: List<AiMessage>,
        userText: String
    ): AiTurnResult {
        val cleanText = userText.trim()
        if (cleanText.isEmpty()) return AiTurnResult.EmptyMessage
        if (cleanText.length > maxUserMessageCharacters) {
            return AiTurnResult.MessageTooLong
        }
        val activeProvider = provider ?: return AiTurnResult.ProviderNotConfigured

        // Bound context growth and avoid allowing an old transcript to grow forever.
        val boundedHistory = history
            .asSequence()
            .filter { it.content.isNotBlank() }
            .takeLast(maxHistoryMessages)
            .toList()

        return try {
            val response = activeProvider.generate(
                AiRequest(messages = boundedHistory + AiMessage(AiRole.USER, cleanText))
            )
            if (response.text.isBlank()) {
                AiTurnResult.EmptyProviderResponse
            } else {
                AiTurnResult.Success(response.copy(text = response.text.trim()))
            }
        } catch (error: Throwable) {
            AiTurnResult.ProviderFailure(classifyFailure(error))
        }
    }

    private fun classifyFailure(error: Throwable): FailureCategory {
        val message = error.message.orEmpty().lowercase()
        return when {
            "401" in message || "403" in message || "unauthorized" in message ->
                FailureCategory.AUTHENTICATION
            "429" in message || "rate limit" in message ->
                FailureCategory.RATE_LIMIT
            "5" in message && ("http" in message || "server" in message) ->
                FailureCategory.SERVER
            error is java.io.IOException -> FailureCategory.NETWORK
            else -> FailureCategory.UNKNOWN
        }
    }

    companion object {
        const val DEFAULT_MAX_HISTORY_MESSAGES = 20
        const val DEFAULT_MAX_USER_MESSAGE_CHARACTERS = 12_000
    }
}
