package com.nexora.jarvis.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentinelPromptTest {
    @Test fun definesSentinelNotTutorRole() {
        val prompt = SentinelPrompt.instructions(emptyList(), null, null, null)
        assertTrue(prompt.contains("study-enforcement Sentinel"))
        assertTrue(prompt.contains("NOT a JEE tutor"))
        assertTrue(prompt.contains("Hold Fast owns restrictions"))
    }

    @Test fun includesOnlyProvidedAppContext() {
        val prompt = SentinelPrompt.instructions(
            listOf("prefers concise reminders"),
            "{\"focus\":{\"active\":true}}",
            "FOCUS ACTIVE · Study · Session · SCHEDULED",
            "2026-12-18: morning complete; afternoon pending; night pending"
        )
        assertTrue(prompt.contains("prefers concise reminders"))
        assertTrue(prompt.contains("FOCUS ACTIVE"))
        assertTrue(prompt.contains("afternoon pending"))
        assertFalse(prompt.contains("invented score"))
    }
}
