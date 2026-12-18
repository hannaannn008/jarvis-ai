package com.nexora.jarvis.ai

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared text/voice runtime with encrypted, bounded, user-controlled local history. */
object AiRuntime {
    private val mutex = Mutex()

    suspend fun send(context: Context, userText: String): AiTurnResult = mutex.withLock {
        val settings = AiBackendSettings(context)
        val endpoint = settings.endpoint()
        val token = settings.token()
        if (endpoint.isBlank() || token.isBlank()) return@withLock AiTurnResult.ProviderNotConfigured

        val vault = LocalDataVault(context)
        val system = buildSystemPrompt(
            vault.memories(),
            vault.studyContextForPrompt(),
            com.nexora.jarvis.focus.HoldFastStatusReceiver.currentSummary(context)?.text,
            com.nexora.jarvis.focus.NexoraRecallStatusReceiver.promptSummary(context),
            com.nexora.jarvis.focus.NexoraPerformanceSummaryReceiver.promptSummary(context)
        )
        val history = vault.loadConversation()
        val engine = AiConversationEngine(
            provider = CloudflareWorkerProvider(endpoint, token),
            maxHistoryMessages = AiConversationEngine.DEFAULT_MAX_HISTORY_MESSAGES,
            maxUserMessageCharacters = AiConversationEngine.DEFAULT_MAX_USER_MESSAGE_CHARACTERS
        )
        val result = engine.send(listOf(system) + history, userText)
        if (result is AiTurnResult.Success) {
            vault.saveConversation(
                history + AiMessage(AiRole.USER, userText.trim()) +
                    AiMessage(AiRole.ASSISTANT, result.response.text)
            )
        }
        result
    }

    suspend fun clearHistory(context: Context) = mutex.withLock {
        LocalDataVault(context).clearConversation()
    }

    private fun buildSystemPrompt(
        memories: List<LocalDataVault.Memory>,
        studyContext: String?,
        holdFastLiveStatus: String?,
        nexoraRecallStatus: String?,
        nexoraPerformanceSummary: String?
    ): AiMessage {
        val approvedPreferences = memories.take(LocalDataVault.MAX_MEMORIES).map { it.text }
        val instructions = SentinelPrompt.instructions(
            userPreferences = approvedPreferences,
            holdFastSnapshot = studyContext,
            holdFastLiveStatus = holdFastLiveStatus,
            nexoraRecallStatus = nexoraRecallStatus,
            nexoraPerformanceSummary = nexoraPerformanceSummary
        )
        return AiMessage(AiRole.SYSTEM, instructions)
    }
}
