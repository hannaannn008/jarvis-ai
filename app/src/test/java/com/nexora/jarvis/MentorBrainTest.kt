package com.nexora.jarvis

import com.nexora.jarvis.brain.*
import org.junit.Assert.*
import org.junit.Test

class MentorBrainTest {
    private val brain = MentorBrain()

    @Test fun lowConfidenceNeverInterrupts() {
        val result = brain.evaluate(ActivityKind.SOCIAL, .4f, 5, "Physics")
        assertEquals(InterventionLevel.NONE, result.level)
        assertFalse(result.shouldRequestHoldFastAction)
    }

    @Test fun repeatedDistractionUsesStrictButRespectfulTone() {
        val result = brain.evaluate(ActivityKind.ENTERTAINMENT, .95f, 3, "Chemistry")
        assertEquals(InterventionLevel.STRICT, result.level)
        assertTrue(result.shouldRequestHoldFastAction)
        assertTrue(result.message.contains("Chemistry"))
    }

    @Test fun studyActivityIsNotInterrupted() {
        val result = brain.evaluate(ActivityKind.STUDY, .99f, 4, "Mathematics")
        assertEquals(InterventionLevel.NONE, result.level)
        assertFalse(result.shouldRequestHoldFastAction)
    }
}
