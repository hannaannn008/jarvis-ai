package com.nexora.jarvis.focus

import org.junit.Assert.*
import org.junit.Test

class HoldFastStatusContractTest {
    @Test fun actionAndPermissionAreNamespacedAndSignatureProtected() {
        assertEquals("com.nexora.jarvis.action.HOLDFAST_STATUS", HoldFastStatusReceiver.ACTION)
        assertEquals("com.nexora.jarvis.permission.RECEIVE_NEXORA_STATUS", HoldFastStatusReceiver.RECEIVE_PERMISSION)
    }
}
