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

    // Stands in for the Keystore HMAC, which only exists on a phone.
    private fun hmacPepper(key: String) = CredentialHasher.Pepper { secret ->
        javax.crypto.Mac.getInstance("HmacSHA256").run {
            init(javax.crypto.spec.SecretKeySpec(key.toByteArray(), "HmacSHA256"))
            doFinal(secret)
        }
    }

    @Test
    fun pepperedHashNeedsTheSameKey() {
        val stored = CredentialHasher.hash("1234", iterations, hmacPepper("device key"))
        assertTrue(stored.peppered)
        assertTrue(CredentialHasher.verify("1234", stored, hmacPepper("device key")))
        assertFalse(CredentialHasher.verify("1235", stored, hmacPepper("device key")))
        // A copy of the stored hash can't be checked without the phone's key.
        assertFalse(CredentialHasher.verify("1234", stored, hmacPepper("other key")))
        assertFalse(CredentialHasher.verify("1234", stored, null))
    }

    @Test
    fun plainHashStillVerifiesWhenPepperIsAvailable() {
        val stored = CredentialHasher.hash("1234", iterations)
        assertFalse(stored.peppered)
        assertTrue(CredentialHasher.verify("1234", stored, hmacPepper("device key")))
    }

    @Test
    fun pepperFailureIsReportedNotTreatedAsWrong() {
        val stored = CredentialHasher.hash("1234", iterations, hmacPepper("k"))
        val broken = CredentialHasher.Pepper { throw IllegalStateException("keystore gone") }
        try {
            CredentialHasher.verify("1234", stored, broken)
            org.junit.Assert.fail("expected the Keystore error to be passed on")
        } catch (_: IllegalStateException) {
        }
    }

    @Test
    fun damagedStoredValuesFailInsteadOfCrashing() {
        val good = CredentialHasher.hash("1234", iterations)
        assertFalse(CredentialHasher.verify("1234", good.copy(salt = "not base64 %%%")))
        assertFalse(CredentialHasher.verify("1234", good.copy(hash = "not base64 %%%")))
        assertFalse(CredentialHasher.verify("1234", good.copy(hash = "")))
        assertFalse(CredentialHasher.verify("1234", good.copy(salt = "")))
        assertFalse(CredentialHasher.verify("1234", good.copy(iterations = 0)))
        assertFalse(CredentialHasher.verify("1234", good.copy(iterations = -5)))
        assertFalse(CredentialHasher.verify("1234", good.copy(hash = good.hash.substring(4))))
    }
}
