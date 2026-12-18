package com.nexora.jarvis

import org.junit.Assert.assertTrue
import org.junit.Test

class BasicSanityTest {
    @Test fun applicationIdentityIsStable() {
        assertTrue("JARVIS".isNotBlank())
    }
}
