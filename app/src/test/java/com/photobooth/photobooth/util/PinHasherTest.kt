package com.photobooth.photobooth.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `hash never matches plaintext and verifies correctly`() {
        val rawPin = "5678"
        val hashed = PinHasher.hash(rawPin)

        assertNotEquals(rawPin, hashed)
        assertTrue(hashed.length == 64)
        assertTrue(PinHasher.verify("5678", hashed))
        assertFalse(PinHasher.verify("1234", hashed))
    }
}
