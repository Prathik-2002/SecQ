package com.secq.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hashes secrets (password, PIN or encoded pattern) with PBKDF2-HMAC-SHA256 and a random salt.
 * Only the salt and hash are ever stored, never the secret itself.
 */
object CredentialHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    data class Hashed(val salt: String, val hash: String, val iterations: Int)

    fun hash(secret: String, iterations: Int = DEFAULT_ITERATIONS): Hashed {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(secret, salt, iterations)
        val enc = Base64.getEncoder()
        return Hashed(enc.encodeToString(salt), enc.encodeToString(hash), iterations)
    }

    fun verify(secret: String, stored: Hashed): Boolean {
        val dec = Base64.getDecoder()
        val salt = dec.decode(stored.salt)
        val expected = dec.decode(stored.hash)
        val actual = derive(secret, salt, stored.iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = secret.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
