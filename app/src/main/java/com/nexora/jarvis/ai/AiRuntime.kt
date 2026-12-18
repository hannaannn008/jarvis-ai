package com.nexora.jarvis.ai

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One process-wide conversation engine shared by text and voice. History is
 * bounded and remains in memory only; it is not uploaded except as request context.
 */
object AiRuntime {
    private val mutex = Mutex()
    private val history = mutableListOf<AiMessage>()

    suspend fun send(context: Context, userText: String): AiTurnResult = mutex.withLock {
        val settings = AiBackendSettings(context)
        val endpoint = settings.endpoint()
        val token = settings.token()
        if (endpoint.isBlank() || token.isBlank()) return@withLock AiTurnResult.ProviderNotConfigured

        val engine = AiConversationEngine(
            provider = CloudflareWorkerProvider(endpoint, token),
            maxHistoryMessages = AiConversationEngine.DEFAULT_MAX_HISTORY_MESSAGES,
            maxUserMessageCharacters = AiConversationEngine.DEFAULT_MAX_USER_MESSAGE_CHARACTERS
        )
        val result = engine.send(history.toList(), userText)
        if (result is AiTurnResult.Success) {
            history += AiMessage(AiRole.USER, userText.trim())
            history += AiMessage(AiRole.ASSISTANT, result.response.text)
            while (history.size > AiConversationEngine.DEFAULT_MAX_HISTORY_MESSAGES) {
                history.removeAt(0)
            }
        }
        result
    }

    suspend fun clearHistory() = mutex.withLock { history.clear() }
}
