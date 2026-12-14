package com.secq.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.secq.app.security.CredentialHasher
import com.secq.app.security.CredentialRules
import com.secq.app.security.KeystorePepper
import com.secq.app.security.Lockout

/** Stores the lock credential, biometric preference, locked apps and failed-attempt counters. */
class SecurePrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("secq", Context.MODE_PRIVATE)

    enum class Result { OK, WRONG, LOCKED_OUT, ERROR }

    val hasCredential: Boolean get() = lockType != null && prefs.contains(KEY_HASH)

    val lockType: LockType? get() = LockType.fromName(safeString(KEY_TYPE))

    var biometricEnabled: Boolean
        get() = runCatching { prefs.getBoolean(KEY_BIOMETRIC, false) }.getOrDefault(false)
        set(value) = prefs.edit { putBoolean(KEY_BIOMETRIC, value) }

    /** Hashes and saves a new credential. Uses the Keystore key when the phone allows it. */
    fun setCredential(type: LockType, secret: String) = synchronized(LOCK) {
        val hashed = runCatching { CredentialHasher.hash(secret, pepper = KeystorePepper.forNewSecret) }
            .getOrElse { CredentialHasher.hash(secret) }
        prefs.edit(commit = true) {
            putString(KEY_TYPE, type.name)
            putHashed(hashed)
            putInt(KEY_FAILED, 0)
            clearLockout()
        }
    }

    /**
     * Checks [secret] against the stored credential and updates the failure counters. Refuses to
     * check at all while locked out, so the lockout holds even if the screen is bypassed.
     */
    fun verify(secret: String): Result = synchronized(LOCK) {
        if (lockoutRemainingMillis() > 0) return Result.LOCKED_OUT
        val stored = storedHash() ?: return Result.ERROR
        val ok = try {
            CredentialHasher.verify(secret, stored, if (stored.peppered) KeystorePepper.forStoredSecret else null)
        } catch (_: Exception) {
            // The Keystore failed. Not the user's fault, so don't count it as a wrong guess.
            return Result.ERROR
        }
        if (!ok) {
            recordFailure()
            return Result.WRONG
        }
        recordSuccess()
        upgradeIfNeeded(secret, stored)
        Result.OK
    }

    fun recordSuccess() = synchronized(LOCK) {
        prefs.edit {
            putInt(KEY_FAILED, 0)
            clearLockout()
        }
    }

    private fun recordFailure() {
        val failed = safeInt(KEY_FAILED) + 1
        val seconds = CredentialRules.lockoutSeconds(failed)
        prefs.edit(commit = true) {
            putInt(KEY_FAILED, failed)
            if (seconds > 0) {
                putLockout(Lockout.start(seconds * 1000L, SystemClock.elapsedRealtime(), bootCount()))
            }
        }
    }

    /** Milliseconds left in the current lockout, or 0 if input is allowed. */
    fun lockoutRemainingMillis(): Long = synchronized(LOCK) {
        val state = Lockout.State(
            startElapsed = safeLong(KEY_LOCKOUT_START),
            bootCount = safeInt(KEY_LOCKOUT_BOOT),
            durationMillis = safeLong(KEY_LOCKOUT_DURATION),
        )
        val check = Lockout.check(state, SystemClock.elapsedRealtime(), bootCount())
        check.restarted?.let { prefs.edit(commit = true) { putLockout(it) } }
        check.remainingMillis
    }

    /** Uninstall protection is on (SecQ is an active device admin). Watched by the service. */
    var uninstallProtection: Boolean
        get() = runCatching { prefs.getBoolean(KEY_UNINSTALL_PROTECTION, false) }.getOrDefault(false)
        set(value) = prefs.edit(commit = true) { putBoolean(KEY_UNINSTALL_PROTECTION, value) }

    var lockedPackages: Set<String>
        get() = runCatching { prefs.getStringSet(KEY_LOCKED, null)?.toSet() }.getOrNull() ?: emptySet()
        set(value) = prefs.edit { putStringSet(KEY_LOCKED, value.toSet()) }

    fun setLocked(packageName: String, locked: Boolean) = synchronized(LOCK) {
        lockedPackages = if (locked) lockedPackages + packageName else lockedPackages - packageName
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    private fun storedHash(): CredentialHasher.Hashed? {
        val salt = safeString(KEY_SALT) ?: return null
        val hash = safeString(KEY_HASH) ?: return null
        return CredentialHasher.Hashed(
            salt = salt,
            hash = hash,
            iterations = safeInt(KEY_ITERATIONS, CredentialHasher.DEFAULT_ITERATIONS),
            peppered = safeInt(KEY_SCHEME, SCHEME_PLAIN) == SCHEME_KEYSTORE,
        )
    }

    /** Older or weaker hashes are re-saved in the current format once the user unlocks. */
    private fun upgradeIfNeeded(secret: String, stored: CredentialHasher.Hashed) {
        if (stored.peppered && stored.iterations >= CredentialHasher.DEFAULT_ITERATIONS) return
        val upgraded = runCatching { CredentialHasher.hash(secret, pepper = KeystorePepper.forNewSecret) }
            .getOrNull() ?: return
        prefs.edit(commit = true) { putHashed(upgraded) }
    }

    private fun SharedPreferences.Editor.putHashed(hashed: CredentialHasher.Hashed) {
        putString(KEY_SALT, hashed.salt)
        putString(KEY_HASH, hashed.hash)
        putInt(KEY_ITERATIONS, hashed.iterations)
        putInt(KEY_SCHEME, if (hashed.peppered) SCHEME_KEYSTORE else SCHEME_PLAIN)
    }

    private fun SharedPreferences.Editor.putLockout(state: Lockout.State) {
        putLong(KEY_LOCKOUT_START, state.startElapsed)
        putInt(KEY_LOCKOUT_BOOT, state.bootCount)
        putLong(KEY_LOCKOUT_DURATION, state.durationMillis)
    }

    private fun SharedPreferences.Editor.clearLockout() {
        remove(KEY_LOCKOUT_START)
        remove(KEY_LOCKOUT_BOOT)
        remove(KEY_LOCKOUT_DURATION)
        remove(KEY_LEGACY_LOCKOUT_UNTIL)
    }

    private fun bootCount(): Int =
        runCatching { Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    // A damaged or hand-edited prefs file must not crash the lock screen.
    private fun safeString(key: String) = runCatching { prefs.getString(key, null) }.getOrNull()
    private fun safeInt(key: String, default: Int = 0) = runCatching { prefs.getInt(key, default) }.getOrDefault(default)
    private fun safeLong(key: String) = runCatching { prefs.getLong(key, 0) }.getOrDefault(0)

    companion object {
        const val KEY_LOCKED = "locked_packages"
        const val KEY_UNINSTALL_PROTECTION = "uninstall_protection"
        private const val KEY_TYPE = "lock_type"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_ITERATIONS = "iterations"
        private const val KEY_SCHEME = "hash_scheme"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_FAILED = "failed_attempts"
        private const val KEY_LOCKOUT_START = "lockout_start_elapsed"
        private const val KEY_LOCKOUT_BOOT = "lockout_boot_count"
        private const val KEY_LOCKOUT_DURATION = "lockout_duration_ms"
        private const val KEY_LEGACY_LOCKOUT_UNTIL = "lockout_until"

        const val SCHEME_PLAIN = 1
        const val SCHEME_KEYSTORE = 2

        /** One lock for every instance, so two screens can't race on the failure counter. */
        private val LOCK = Any()
    }
}
