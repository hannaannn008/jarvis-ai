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

        if (history.none { it.role == AiRole.SYSTEM }) {
            history.add(
                0,
                AiMessage(
                    AiRole.SYSTEM,
                    "You are JARVIS, a rigorous JEE Main and Advanced learning mentor. " +
                        "Explain from first principles when needed, define symbols, show where formulas come from, " +
                        "decode what a question asks before solving, and use clear step-by-step reasoning. " +
                        "Adapt detail to the learner's question. Be honest about uncertainty. " +
                        "Never claim to have changed device settings, completed tasks, or performed actions outside this chat. " +
                        "You have no device-control tools and must never suggest bypassing focus or safety enforcement."
                )
            )
        }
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
                val oldestNonSystem = if (history.firstOrNull()?.role == AiRole.SYSTEM) 1 else 0
                history.removeAt(oldestNonSystem)
            }
        }
        result
    }

    suspend fun clearHistory() = mutex.withLock { history.clear() }
}
