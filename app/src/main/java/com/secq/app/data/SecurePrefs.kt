package com.secq.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.secq.app.security.CredentialHasher
import com.secq.app.security.CredentialRules

/** Stores the lock credential, biometric preference, locked apps and failed-attempt counters. */
class SecurePrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("secq", Context.MODE_PRIVATE)

    val hasCredential: Boolean get() = lockType != null && prefs.contains(KEY_HASH)

    val lockType: LockType? get() = LockType.fromName(prefs.getString(KEY_TYPE, null))

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit { putBoolean(KEY_BIOMETRIC, value) }

    fun setCredential(type: LockType, secret: String) {
        val hashed = CredentialHasher.hash(secret)
        prefs.edit {
            putString(KEY_TYPE, type.name)
            putString(KEY_SALT, hashed.salt)
            putString(KEY_HASH, hashed.hash)
            putInt(KEY_ITERATIONS, hashed.iterations)
            putInt(KEY_FAILED, 0)
            putLong(KEY_LOCKOUT_UNTIL, 0)
        }
    }

    /** Checks [secret] against the stored credential and updates the failure counters. */
    fun verify(secret: String): Boolean {
        val salt = prefs.getString(KEY_SALT, null) ?: return false
        val hash = prefs.getString(KEY_HASH, null) ?: return false
        val iterations = prefs.getInt(KEY_ITERATIONS, CredentialHasher.DEFAULT_ITERATIONS)
        val ok = CredentialHasher.verify(secret, CredentialHasher.Hashed(salt, hash, iterations))
        if (ok) recordSuccess() else recordFailure()
        return ok
    }

    fun recordSuccess() = prefs.edit {
        putInt(KEY_FAILED, 0)
        putLong(KEY_LOCKOUT_UNTIL, 0)
    }

    private fun recordFailure() {
        val failed = prefs.getInt(KEY_FAILED, 0) + 1
        val seconds = CredentialRules.lockoutSeconds(failed)
        prefs.edit {
            putInt(KEY_FAILED, failed)
            if (seconds > 0) putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + seconds * 1000L)
        }
    }

    /** Milliseconds left in the current lockout, or 0 if input is allowed. */
    fun lockoutRemainingMillis(): Long =
        (prefs.getLong(KEY_LOCKOUT_UNTIL, 0) - System.currentTimeMillis()).coerceAtLeast(0)

    var lockedPackages: Set<String>
        get() = prefs.getStringSet(KEY_LOCKED, emptySet())!!.toSet()
        set(value) = prefs.edit { putStringSet(KEY_LOCKED, value.toSet()) }

    fun setLocked(packageName: String, locked: Boolean) {
        lockedPackages = if (locked) lockedPackages + packageName else lockedPackages - packageName
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        const val KEY_LOCKED = "locked_packages"
        private const val KEY_TYPE = "lock_type"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_ITERATIONS = "iterations"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_FAILED = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
    }
}
