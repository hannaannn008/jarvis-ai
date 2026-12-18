package com.nexora.jarvis.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class JeeTutorEngineTest {
    @Test fun identifiesPyqRequests() {
        assertEquals(TutorIntent.PYQ_ANALYSIS, JeeTutorEngine.detectIntent("Analyse this PYQ"))
    }
    @Test fun identifiesRevisionRequests() {
        assertEquals(TutorIntent.REVISION, JeeTutorEngine.detectIntent("Give me a quick formula revision"))
    }
    @Test fun identifiesCalculationRequests() {
        assertEquals(TutorIntent.QUESTION_SOLVING, JeeTutorEngine.detectIntent("Calculate the resistance"))
    }
    @Test fun intentInstructionsAreDistinct() {
        assertEquals(false, JeeTutorEngine.instructions(TutorIntent.CONCEPT_LEARNING) ==
            JeeTutorEngine.instructions(TutorIntent.QUESTION_SOLVING))
    }

    @Test fun combinedMemoryAndStudyContextStayWithinWorkerMessageLimit() {
        val memories = (1..LocalDataVault.MAX_MEMORIES).map { index ->
            LocalDataVault.Memory(
                id = "memory-$index",
                text = "m".repeat(LocalDataVault.MAX_MEMORY_CHARS),
                updatedAt = index.toLong()
            )
        }
        val prompt = AiRuntime.buildSystemPrompt(
            memories,
            TutorIntent.CONCEPT_LEARNING,
            "s".repeat(8_000)
        ).content

        assertEquals(true, prompt.length <= 8_000)
        assertEquals(true, prompt.startsWith(JeeTutorEngine.instructions(TutorIntent.CONCEPT_LEARNING)))
        assertEquals(true, prompt.contains("USER-CONTROLLED LEARNER NOTES"))
        assertEquals(true, prompt.contains("RECENT HOLD FAST SNAPSHOT"))
    }
}
