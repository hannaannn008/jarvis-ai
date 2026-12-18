package com.nexora.jarvis.focus

import org.junit.Assert.*
import org.junit.Test

class InterventionThrottleTest {
    private val policy = InterventionThrottle(cooldownMs = 120_000L, maxPerLocalDay = 2)

    @Test fun enforcesCooldownAcrossRestoredState() {
        val state = policy.record(1_000L, "2026-12-18", InterventionThrottle.State())
        assertFalse(policy.canIntervene(120_999L, "2026-12-18", state))
        assertTrue(policy.canIntervene(121_000L, "2026-12-18", state))
    }

    @Test fun enforcesDailyCapAndResetsOnNewLocalDay() {
        var state = InterventionThrottle.State()
        state = policy.record(1_000L, "2026-12-18", state)
        state = policy.record(122_000L, "2026-12-18", state)
        assertFalse(policy.canIntervene(243_000L, "2026-12-18", state))
        assertTrue(policy.canIntervene(243_000L, "2026-12-19", state))
    }

    @Test fun rejectsClockRollbackAndInvalidTime() {
        val state = policy.record(50_000L, "2026-12-18", InterventionThrottle.State())
        assertFalse(policy.canIntervene(49_999L, "2026-12-18", state))
        assertFalse(policy.canIntervene(0L, "2026-12-18", state))
        assertFalse(policy.canIntervene(60_000L, "", state))
    }

    @Test fun recordStartsFreshCountOnDayChange() {
        val old = InterventionThrottle.State(10_000L, "2026-12-18", 2)
        val next = policy.record(20_000L, "2026-12-19", old)
        assertEquals(1, next.interventionsToday)
        assertEquals("2026-12-19", next.localDay)
    }
}
