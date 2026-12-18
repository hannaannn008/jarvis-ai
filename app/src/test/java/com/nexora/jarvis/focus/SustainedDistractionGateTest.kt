package com.nexora.jarvis.focus

import com.nexora.jarvis.brain.ActivityKind
import org.junit.Assert.*
import org.junit.Test

class SustainedDistractionGateTest {
    @Test fun ignoresShortVisitsAndIntervenesAfterGracePeriod() {
        val gate = SustainedDistractionGate(20_000L)
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 1_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 20_999L))
        assertTrue(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 21_000L))
    }

    @Test fun intervenesOnlyOncePerContinuousVisit() {
        val gate = SustainedDistractionGate(10_000L)
        gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 0L)
        assertTrue(gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 10_000L))
        assertFalse(gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 40_000L))
    }

    @Test fun resetsWhenUserLeavesOrUsesUnknownApp() {
        val gate = SustainedDistractionGate(10_000L)
        gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 0L)
        assertFalse(gate.shouldIntervene("com.youtube.android", ActivityKind.UNKNOWN, 10_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 20_000L))
    }
}
