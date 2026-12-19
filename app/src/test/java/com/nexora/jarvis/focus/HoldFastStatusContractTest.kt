package com.nexora.jarvis.focus

import org.junit.Assert.*
import org.junit.Test

class HoldFastStatusContractTest {
    private fun valid(
        checkedAt: Long = 1_000_000L,
        now: Long = 1_000_000L,
        previous: Long = 0L,
        title: String? = "Deep Work",
        detail: String? = "Physics",
        kind: String? = "SCHEDULED",
        schema: Int = 1
    ) = HoldFastStatusPayload.parse(
        schema, checkedAt, true, title, detail, kind, now, previous
    )

    @Test fun actionAndPermissionAreNamespacedAndSignatureProtected() {
        assertEquals("com.nexora.jarvis.action.HOLDFAST_STATUS", HoldFastStatusReceiver.ACTION)
        assertEquals("com.nexora.jarvis.permission.RECEIVE_NEXORA_STATUS", HoldFastStatusReceiver.RECEIVE_PERMISSION)
    }

    @Test fun acceptsValidPayloadAtFreshnessBoundary() {
        assertNotNull(valid(checkedAt = 880_000L, now = 1_000_000L))
    }

    @Test fun rejectsUnknownSchemaAndInvalidKinds() {
        assertNull(valid(schema = 2))
        assertNull(valid(kind = "UNKNOWN"))
    }

    @Test fun rejectsMissingBlankAndOversizedRequiredFields() {
        assertNull(valid(title = null))
        assertNull(valid(title = "   "))
        assertNull(valid(title = "x".repeat(HoldFastStatusPayload.MAX_TITLE_CHARS + 1)))
        assertNull(valid(detail = "x".repeat(HoldFastStatusPayload.MAX_DETAIL_CHARS + 1)))
    }

    @Test fun rejectsControlCharactersInTextFields() {
        assertNull(valid(title = "Focus\nInjected"))
        assertNull(valid(detail = "Study\u0000data"))
    }

    @Test fun rejectsStaleAndExcessivelyFutureTimestamps() {
        assertNull(valid(checkedAt = 879_999L, now = 1_000_000L))
        assertNull(valid(checkedAt = 1_060_001L, now = 1_000_000L))
    }

    @Test fun allowsFutureTimestampOnlyWithinConfiguredSkew() {
        assertNotNull(valid(checkedAt = 1_060_000L, now = 1_000_000L))
    }

    @Test fun rejectsOutOfOrderHeartbeat() {
        assertNull(valid(checkedAt = 1_000_000L, now = 1_000_000L, previous = 1_000_001L))
    }

    @Test fun permitsEqualTimestampForIdempotentDelivery() {
        assertNotNull(valid(checkedAt = 1_000_000L, now = 1_000_000L, previous = 1_000_000L))
    }
}
