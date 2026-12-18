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
    @Test
    fun preservesSystemInstructionWhenBoundingHistory() = runBlocking {
        var received: AiRequest? = null
        val provider = object : AiProvider {
            override val providerId = "test"
            override val modelId = "fake-model"
            override suspend fun generate(request: AiRequest): AiResponse {
                received = request
                return AiResponse("ok", providerId, modelId)
            }
        }
        val history = listOf(AiMessage(AiRole.SYSTEM, "Tutor instruction")) +
            (1..10).map { AiMessage(AiRole.USER, "message-$it") }

        AiConversationEngine(provider, maxHistoryMessages = 4).send(history, "current")

        assertEquals(AiRole.SYSTEM, received?.messages?.first()?.role)
        assertEquals("Tutor instruction", received?.messages?.first()?.content)
        assertEquals("message-8", received?.messages?.get(1)?.content)
        assertEquals("current", received?.messages?.last()?.content)
        assertEquals(5, received?.messages?.size)
    }

    @Test
    fun rejectsMessagesAboveConfiguredLimit() = runBlocking {
        val result = AiConversationEngine(
            provider = null,
            maxUserMessageCharacters = 5
        ).send(emptyList(), "too long")
        assertTrue(result is AiTurnResult.MessageTooLong)
    }

    @Test
    fun classifiesNetworkFailures() = runBlocking {
        val provider = object : AiProvider {
            override val providerId = "test"
            override val modelId = "fake-model"
            override suspend fun generate(request: AiRequest): AiResponse {
                throw java.io.IOException("offline")
            }
        }
        val result = AiConversationEngine(provider).send(emptyList(), "hello")
        assertEquals(
            FailureCategory.NETWORK,
            (result as AiTurnResult.ProviderFailure).category
        )
    }

}
