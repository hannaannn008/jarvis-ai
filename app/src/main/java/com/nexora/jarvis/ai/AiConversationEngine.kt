package com.nexora.jarvis.ai

import kotlinx.coroutines.CancellationException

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
        val cleanHistory = history.filter { it.content.isNotBlank() }
        val systemMessage = cleanHistory.firstOrNull { it.role == AiRole.SYSTEM }
        val recentHistory = cleanHistory
            .filterNot { it.role == AiRole.SYSTEM }
            .takeLast((maxHistoryMessages - if (systemMessage == null) 0 else 1).coerceAtLeast(0))
        var historyCharacters = systemMessage?.content?.length ?: 0
        val boundedRecent = ArrayDeque<AiMessage>()
        for (message in recentHistory.asReversed()) {
            if (historyCharacters + message.content.length > MAX_HISTORY_CHARACTERS) break
            boundedRecent.addFirst(message)
            historyCharacters += message.content.length
        }
        val boundedHistory = listOfNotNull(systemMessage) + boundedRecent.toList()

        return try {
            val response = activeProvider.generate(
                AiRequest(messages = boundedHistory + AiMessage(AiRole.USER, cleanText))
            )
            if (response.text.isBlank()) {
                AiTurnResult.EmptyProviderResponse
            } else {
                AiTurnResult.Success(response.copy(text = response.text.trim()))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AiTurnResult.ProviderFailure(classifyFailure(error))
        }
    }

    private fun classifyFailure(error: Exception): FailureCategory {
        val message = error.message.orEmpty().lowercase()
        return when {
            "401" in message || "403" in message || "unauthorized" in message ->
                FailureCategory.AUTHENTICATION
            "429" in message || "rate limit" in message ->
                FailureCategory.RATE_LIMIT
            Regex("\\b5\\d{2}\\b").containsMatchIn(message) ->
                FailureCategory.SERVER
            error is java.io.IOException -> FailureCategory.NETWORK
            else -> FailureCategory.UNKNOWN
        }
    }

    companion object {
        const val DEFAULT_MAX_HISTORY_MESSAGES = 20
        const val DEFAULT_MAX_USER_MESSAGE_CHARACTERS = 8_000
        const val MAX_HISTORY_CHARACTERS = 24_000
    }
}
