package com.mrebrahimi.peygir

import com.mrebrahimi.peygir.core.PasswordHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun hashesWithRandomSaltAndVerifies() {
        val h1 = PasswordHasher.hash("1234")
        val h2 = PasswordHasher.hash("1234")
        assertNotEquals(h1, h2)
        assertTrue(PasswordHasher.verify("1234", h1))
        assertTrue(PasswordHasher.verify("1234", h2))
        assertFalse(PasswordHasher.verify("0000", h1))
        assertFalse(PasswordHasher.verify("1234", "invalid"))
    }
}