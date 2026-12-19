package com.nexora.jarvis.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalStudyAdvisorTest {
    @Test fun prefersHighPriorityThenEarliestDeadline() {
        val result = LocalStudyAdvisor.recommend(listOf(
            StudyTask("Low task", "low", 20261219),
            StudyTask("Later high", "high", 20261225),
            StudyTask("Earlier high", "high", 20261220)
        ))
        assertEquals("Earlier high", result?.title)
        assertEquals("high priority, deadline 20261220", result?.reason)
    }
    @Test fun returnsNullForNoUsableTasks() {
        assertNull(LocalStudyAdvisor.recommend(listOf(StudyTask(" ", "high", 20261219))))
    }
    @Test fun deterministicTieBreakUsesTitle() {
        val result = LocalStudyAdvisor.recommend(listOf(
            StudyTask("Zeta", "normal", 0), StudyTask("Alpha", "normal", 0)
        ))
        assertEquals("Alpha", result?.title)
    }
}
