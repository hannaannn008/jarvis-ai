package com.nexora.jarvis.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentinelPromptTest {
    @Test fun definesSentinelNotTutorRole() {
        val prompt = SentinelPrompt.instructions(emptyList(), null, null, null, null)
        assertTrue(prompt.contains("study-enforcement Sentinel"))
        assertTrue(prompt.contains("NOT a JEE tutor"))
        assertTrue(prompt.contains("Hold Fast owns restrictions"))
    }

    @Test fun includesOnlyProvidedAppContext() {
        val prompt = SentinelPrompt.instructions(
            listOf("prefers concise reminders"),
            "{\"focus\":{\"active\":true}}",
            "FOCUS ACTIVE · Study · Session · SCHEDULED",
            "2026-12-18: morning complete; afternoon pending; night pending",
            "Verified real-PYQ full-length uninterrupted mocks: 4. Latest recorded score: 182.0/300.0."
        )
        assertTrue(prompt.contains("prefers concise reminders"))
        assertTrue(prompt.contains("FOCUS ACTIVE"))
        assertTrue(prompt.contains("afternoon pending"))
        assertTrue(prompt.contains("182.0/300.0"))
        assertFalse(prompt.contains("invented score"))
    }

    @Test fun combinedAppContextNeverExceedsWorkerPerMessageLimit() {
        val prompt = SentinelPrompt.instructions(
            userPreferences = (1..20).map { "p".repeat(240) },
            holdFastSnapshot = "s".repeat(8_000),
            holdFastLiveStatus = "l".repeat(500),
            nexoraRecallStatus = "r".repeat(500),
            nexoraPerformanceSummary = "n".repeat(1_800)
        )
        assertTrue(prompt.length <= 8_000)
        assertTrue(prompt.startsWith("You are JARVIS"))
        assertTrue(prompt.contains("USER-APPROVED PREFERENCES"))
        assertTrue(prompt.contains("VERIFIED HOLD FAST SNAPSHOT"))
        assertTrue(prompt.contains("VERIFIED LIVE HOLD FAST"))
        assertTrue(prompt.contains("USER-APPROVED NEXORA REAL-PYQ"))
        assertTrue(prompt.contains("VERIFIED NEXORA DAILY RECALL"))
        assertTrue(prompt.contains("Hold Fast owns restrictions"))
    }
}
