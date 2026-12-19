package com.nexora.jarvis.focus

import com.nexora.jarvis.brain.ActivityKind
import org.junit.Assert.*
import org.junit.Test

class SustainedDistractionGateTest {
    @Test fun requiresAContinuousVisitBeforeTriggering() {
        val gate = SustainedDistractionGate(gracePeriodMs = 20_000L)
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 1_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 20_999L))
        assertTrue(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 21_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 40_000L))
    }

    @Test fun changingPackageStartsANewVisit() {
        val gate = SustainedDistractionGate(gracePeriodMs = 20_000L)
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 1_000L))
        assertFalse(gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 30_000L))
        assertFalse(gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 49_999L))
        assertTrue(gate.shouldIntervene("com.netflix.mediaclient", ActivityKind.ENTERTAINMENT, 50_000L))
    }

    @Test fun unknownOrMissingPackageResetsTheVisit() {
        val gate = SustainedDistractionGate(gracePeriodMs = 20_000L)
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 1_000L))
        assertFalse(gate.shouldIntervene("com.android.chrome", ActivityKind.UNKNOWN, 25_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 25_001L))
        assertFalse(gate.shouldIntervene(null, ActivityKind.SOCIAL, 50_000L))
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 50_001L))
    }

    @Test fun explicitResetRequiresACompletelyNewVisit() {
        val gate = SustainedDistractionGate(gracePeriodMs = 20_000L)
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 1_000L))
        gate.reset()
        assertFalse(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 30_000L))
        assertTrue(gate.shouldIntervene("com.instagram.android", ActivityKind.SOCIAL, 50_000L))
    }
}
