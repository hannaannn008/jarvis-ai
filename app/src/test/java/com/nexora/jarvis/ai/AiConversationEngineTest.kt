package com.nexora.jarvis.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConversationEngineTest {
    @Test
    fun returnsNotConfiguredWithoutProvider() = runBlocking {
        val result = AiConversationEngine(provider = null).send(emptyList(), "Explain SHM")
        assertTrue(result is AiTurnResult.ProviderNotConfigured)
    }

    @Test
    fun rejectsBlankMessage() = runBlocking {
        val result = AiConversationEngine(provider = null).send(emptyList(), "   ")
        assertTrue(result is AiTurnResult.EmptyMessage)
    }

    @Test
    fun forwardsHistoryAndCurrentMessageToProvider() = runBlocking {
        var received: AiRequest? = null
        val provider = object : AiProvider {
            override val providerId = "test"
            override val modelId = "fake-model"
            override suspend fun generate(request: AiRequest): AiResponse {
                received = request
                return AiResponse("  Start with displacement.  ", providerId, modelId)
            }
        }

        val result = AiConversationEngine(provider).send(
            listOf(AiMessage(AiRole.USER, "What is oscillation?")),
            "Explain SHM"
        )

        assertTrue(result is AiTurnResult.Success)
        assertEquals(2, received?.messages?.size)
        assertEquals("Explain SHM", received?.messages?.last()?.content)
        assertEquals(
            "Start with displacement.",
            (result as AiTurnResult.Success).response.text
        )
    }

    @Test
    fun limitsConversationHistory() = runBlocking {
        var received: AiRequest? = null
        val provider = object : AiProvider {
            override val providerId = "test"
            override val modelId = "fake-model"
            override suspend fun generate(request: AiRequest): AiResponse {
                received = request
                return AiResponse("ok", providerId, modelId)
            }
        }
        val history = (1..30).map { AiMessage(AiRole.USER, "message-$it") }

        AiConversationEngine(provider).send(history, "current")

        assertEquals(21, received?.messages?.size)
        assertEquals("message-11", received?.messages?.first()?.content)
    }
}
