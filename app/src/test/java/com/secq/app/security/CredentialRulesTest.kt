package com.secq.app.security

import com.secq.app.data.LockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CredentialRulesTest {

    @Test
    fun pinRules() {
        assertNull(CredentialRules.validate(LockType.PIN, "1234"))
        assertNull(CredentialRules.validate(LockType.PIN, "123456789012"))
        assertNotNull(CredentialRules.validate(LockType.PIN, "123"))
        assertNotNull(CredentialRules.validate(LockType.PIN, "1234567890123"))
        assertNotNull(CredentialRules.validate(LockType.PIN, "12a4"))
        assertNotNull(CredentialRules.validate(LockType.PIN, ""))
    }

    @Test
    fun passwordRules() {
        assertNull(CredentialRules.validate(LockType.PASSWORD, "abcd"))
        assertNull(CredentialRules.validate(LockType.PASSWORD, "a b c d !"))
        assertNotNull(CredentialRules.validate(LockType.PASSWORD, "abc"))
    }

    @Test
    fun patternRules() {
        assertNull(CredentialRules.validate(LockType.PATTERN, "0124"))
        assertNull(CredentialRules.validate(LockType.PATTERN, "012345678"))
        assertNotNull(CredentialRules.validate(LockType.PATTERN, "012"), )
        assertNotNull(CredentialRules.validate(LockType.PATTERN, "0120"))
        assertNotNull(CredentialRules.validate(LockType.PATTERN, "0129"))
        assertNotNull(CredentialRules.validate(LockType.PATTERN, "01a3"))
    }

    @Test
    fun patternEncoding() {
        assertEquals("0368", CredentialRules.encodePattern(listOf(0, 3, 6, 8)))
        assertEquals("", CredentialRules.encodePattern(emptyList()))
    }

    @Test
    fun lockoutGrowsWithFailures() {
        assertEquals(0, CredentialRules.lockoutSeconds(0))
        assertEquals(0, CredentialRules.lockoutSeconds(4))
        assertEquals(30, CredentialRules.lockoutSeconds(5))
        assertEquals(30, CredentialRules.lockoutSeconds(9))
        assertEquals(300, CredentialRules.lockoutSeconds(10))
        assertEquals(300, CredentialRules.lockoutSeconds(14))
        assertEquals(3600, CredentialRules.lockoutSeconds(15))
        assertEquals(3600, CredentialRules.lockoutSeconds(1_000))
    }

    @Test
    fun lockTypeFromName() {
        assertEquals(LockType.PIN, LockType.fromName("PIN"))
        assertEquals(LockType.PATTERN, LockType.fromName("PATTERN"))
        assertNull(LockType.fromName("FACE"))
        assertNull(LockType.fromName(null))
    }
}
