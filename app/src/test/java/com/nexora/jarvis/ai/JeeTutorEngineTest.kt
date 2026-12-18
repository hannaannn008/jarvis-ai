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
}
