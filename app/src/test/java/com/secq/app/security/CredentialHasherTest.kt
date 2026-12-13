package com.secq.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialHasherTest {
    // Fewer iterations keep the tests fast; the algorithm is the same.
    private val iterations = 1_000

    @Test
    fun correctSecretVerifies() {
        val stored = CredentialHasher.hash("1234", iterations)
        assertTrue(CredentialHasher.verify("1234", stored))
    }

    @Test
    fun wrongSecretFails() {
        val stored = CredentialHasher.hash("1234", iterations)
        assertFalse(CredentialHasher.verify("1235", stored))
        assertFalse(CredentialHasher.verify("", stored))
        assertFalse(CredentialHasher.verify("12345", stored))
    }

    @Test
    fun saltMakesEachHashUnique() {
        val a = CredentialHasher.hash("same secret", iterations)
        val b = CredentialHasher.hash("same secret", iterations)
        assertNotEquals(a.salt, b.salt)
        assertNotEquals(a.hash, b.hash)
        assertTrue(CredentialHasher.verify("same secret", a))
        assertTrue(CredentialHasher.verify("same secret", b))
    }

    @Test
    fun secretIsNotStoredInHash() {
        val stored = CredentialHasher.hash("hunter2", iterations)
        assertFalse(stored.hash.contains("hunter2"))
        assertFalse(stored.salt.contains("hunter2"))
    }

    @Test
    fun unicodeAndCaseMatter() {
        val stored = CredentialHasher.hash("Pässwörd", iterations)
        assertTrue(CredentialHasher.verify("Pässwörd", stored))
        assertFalse(CredentialHasher.verify("pässwörd", stored))
    }

    @Test
    fun iterationsAreRecorded() {
        assertEquals(iterations, CredentialHasher.hash("x", iterations).iterations)
        assertEquals(CredentialHasher.DEFAULT_ITERATIONS, CredentialHasher.hash("x").iterations)
    }
}
