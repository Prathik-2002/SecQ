package com.secq.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hashes secrets (password, PIN or encoded pattern) with PBKDF2-HMAC-SHA256 and a random salt.
 * Only the salt and hash are ever stored, never the secret itself.
 *
 * When a [Pepper] is given, the secret is first run through it (on the phone this is an HMAC
 * with a key that lives in the Android Keystore and can never be read out). Then a copy of the
 * stored hash is useless off the device: a 4 digit PIN can't be guessed from it on a computer.
 */
object CredentialHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    /** A secret-keyed one-way function applied before PBKDF2. */
    fun interface Pepper {
        fun apply(secret: ByteArray): ByteArray
    }

    data class Hashed(val salt: String, val hash: String, val iterations: Int, val peppered: Boolean = false)

    fun hash(secret: String, iterations: Int = DEFAULT_ITERATIONS, pepper: Pepper? = null): Hashed {
        require(iterations > 0) { "iterations must be positive" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(secret, salt, iterations, pepper)
        val enc = Base64.getEncoder()
        return Hashed(enc.encodeToString(salt), enc.encodeToString(hash), iterations, pepper != null)
    }

    /**
     * True only if [secret] matches. Damaged stored values give false instead of crashing.
     * An exception from [pepper] (for example the Keystore failing) is passed on to the caller,
     * so it can tell "wrong secret" apart from "could not check".
     */
    fun verify(secret: String, stored: Hashed, pepper: Pepper? = null): Boolean {
        if (stored.peppered && pepper == null) return false
        val dec = Base64.getDecoder()
        val salt: ByteArray
        val expected: ByteArray
        try {
            salt = dec.decode(stored.salt)
            expected = dec.decode(stored.hash)
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (salt.isEmpty() || expected.size != KEY_BITS / 8 || stored.iterations <= 0) return false
        val actual = derive(secret, salt, stored.iterations, if (stored.peppered) pepper else null)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(secret: String, salt: ByteArray, iterations: Int, pepper: Pepper?): ByteArray {
        val chars = if (pepper == null) {
            secret.toCharArray()
        } else {
            val raw = secret.toByteArray(Charsets.UTF_8)
            val mac = try {
                pepper.apply(raw)
            } finally {
                raw.fill(0)
            }
            try {
                Base64.getEncoder().encodeToString(mac).toCharArray()
            } finally {
                mac.fill(0)
            }
        }
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
