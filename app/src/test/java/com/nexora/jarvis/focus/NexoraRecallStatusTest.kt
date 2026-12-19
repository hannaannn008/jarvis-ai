package com.nexora.jarvis.focus

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NexoraRecallStatusTest {
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun acceptsConsistentThreeSlotStatus() {
        val value = NexoraRecallStatus.parse(1, "2026-12-18", 2, true, false, true, today)
        assertNotNull(value)
        assertEquals(2, value!!.completedCount)
    }

    @Test fun rejectsCountMismatch() {
        assertNull(NexoraRecallStatus.parse(1, "2026-12-18", 3, true, false, true, today))
    }

    @Test fun rejectsUnknownSchema() {
        assertNull(NexoraRecallStatus.parse(2, "2026-12-18", 0, false, false, false, today))
    }

    @Test fun rejectsMalformedAndFutureDates() {
        assertNull(NexoraRecallStatus.parse(1, "18-12-2026", 0, false, false, false, today))
        assertNull(NexoraRecallStatus.parse(1, "2026-12-19", 0, false, false, false, today))
    }

    @Test fun mergesSameDayUpdatesWithoutLosingCompletedSlots() {
        val old = NexoraRecallStatus.parse(1, "2026-12-18", 1, true, false, false, today)!!
        val newer = NexoraRecallStatus.parse(1, "2026-12-18", 1, false, true, false, today)!!
        val merged = NexoraRecallStatus.merge(old, newer)
        assertEquals(2, merged.completedCount)
        assertTrue(merged.morning)
        assertTrue(merged.afternoon)
    }

    @Test fun olderDeliveryCannotReplaceNewerDay() {
        val todayStatus = NexoraRecallStatus.parse(1, "2026-12-18", 1, true, false, false, today)!!
        val yesterdayStatus = NexoraRecallStatus.parse(1, "2026-12-17", 3, true, true, true, today)!!
        assertEquals(todayStatus, NexoraRecallStatus.merge(todayStatus, yesterdayStatus))
    }

    @Test fun acceptsYesterdayForLateDeliveryButRejectsOlderData() {
        assertNotNull(NexoraRecallStatus.parse(1, "2026-12-17", 1, false, true, false, today))
        assertNull(NexoraRecallStatus.parse(1, "2026-12-16", 1, false, true, false, today))
    }
}
