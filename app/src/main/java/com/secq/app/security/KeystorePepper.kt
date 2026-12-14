package com.secq.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * HMAC-SHA256 with a key kept in the Android Keystore (in secure hardware on most phones). The key
 * never leaves the Keystore, so stored hashes can only be checked on this phone.
 */
object KeystorePepper {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "secq_credential_pepper"

    /** For hashing a new secret: creates the key the first time. */
    val forNewSecret = CredentialHasher.Pepper { mac(key(create = true)).doFinal(it) }

    /** For checking a stored secret: fails if the key has gone, rather than making a new one. */
    val forStoredSecret = CredentialHasher.Pepper { mac(key(create = false)).doFinal(it) }

    private fun mac(key: SecretKey) = Mac.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256).apply { init(key) }

    @Synchronized
    private fun key(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create) { "Credential key is missing from the Keystore" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE).run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
            generateKey()
        }
    }
}
