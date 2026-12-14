package com.secq.app

import android.app.Activity
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.security.AppAuth
import com.secq.app.security.CredentialHasher
import com.secq.app.service.LockSession
import com.secq.app.ui.LockActivity
import com.secq.app.ui.MainActivity
import com.secq.app.ui.SetupActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Checks for the fixes from the security review. */
@RunWith(AndroidJUnit4::class)
class SecurityTest {

    private val prefs get() = appContext.getSharedPreferences("secq", 0)
    private val store get() = SecurePrefs(appContext)

    @Before
    fun setUp() {
        clearPrefs()
        LockSession.clear()
        AppAuth.lock()
    }

    private fun <A : Activity> ActivityScenario<A>.assertSecure() = onActivity {
        val flags = it.window.attributes.flags
        assertTrue("${it.javaClass.simpleName} allows screenshots", flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
    }

    @Test
    fun lockScreensBlockScreenshots() {
        store.setCredential(LockType.PIN, "4321")
        ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, "com.android.settings")).use {
            it.assertSecure()
        }
        ActivityScenario.launch<Activity>(LockActivity.selfUnlockIntent(appContext)).use { it.assertSecure() }
    }

    @Test
    fun setupAndHomeBlockScreenshots() {
        ActivityScenario.launch(SetupActivity::class.java).use { it.assertSecure() }
        store.setCredential(LockType.PIN, "4321")
        AppAuth.unlock()
        ActivityScenario.launch(MainActivity::class.java).use { it.assertSecure() }
    }

    @Test
    fun appearanceAndPreviewBlockScreenshots() {
        store.setCredential(LockType.PIN, "4321")
        AppAuth.unlock()
        ActivityScenario.launch(com.secq.app.ui.AppearanceActivity::class.java).use { it.assertSecure() }
        AppAuth.unlock()
        ActivityScenario.launch(com.secq.app.ui.LockPreviewActivity::class.java).use { it.assertSecure() }
    }

    @Test
    fun changeLockScreenRefusesWhenSecQIsLocked() {
        store.setCredential(LockType.PIN, "4321")
        // As if someone found SecQ left open on "Change lock" after the owner walked away.
        val scenario = ActivityScenario.launchActivityForResult(SetupActivity::class.java)
        eventually { assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode) }
        assertEquals(SecurePrefs.Result.OK, store.verify("4321"))
    }

    @Test
    fun changeLockScreenWorksWhenUnlocked() {
        store.setCredential(LockType.PIN, "4321")
        AppAuth.unlock()
        ActivityScenario.launch(SetupActivity::class.java).use {
            assertEquals(Lifecycle.State.RESUMED, it.state)
        }
    }

    @Test
    fun credentialIsTiedToThisPhonesKeystore() {
        store.setCredential(LockType.PIN, "4321")
        assertEquals(SecurePrefs.SCHEME_KEYSTORE, prefs.getInt("hash_scheme", 0))
        val copied = CredentialHasher.Hashed(
            salt = prefs.getString("salt", null)!!,
            hash = prefs.getString("hash", null)!!,
            iterations = prefs.getInt("iterations", 0),
        )
        // Someone with a copy of the stored hash but not this phone's key can't test guesses.
        assertFalse(CredentialHasher.verify("4321", copied))
        assertEquals(SecurePrefs.Result.OK, store.verify("4321"))
        assertEquals(SecurePrefs.Result.WRONG, store.verify("1234"))
    }

    @Test
    fun olderHashesStillUnlockAndAreUpgraded() {
        val old = CredentialHasher.hash("2468", iterations = 10_000)
        prefs.edit()
            .putString("lock_type", "PIN")
            .putString("salt", old.salt)
            .putString("hash", old.hash)
            .putInt("iterations", old.iterations)
            .commit()
        assertEquals(SecurePrefs.Result.WRONG, store.verify("1111"))
        assertEquals(SecurePrefs.Result.OK, store.verify("2468"))
        assertEquals(SecurePrefs.SCHEME_KEYSTORE, prefs.getInt("hash_scheme", 0))
        assertEquals(CredentialHasher.DEFAULT_ITERATIONS, prefs.getInt("iterations", 0))
        assertEquals(SecurePrefs.Result.OK, store.verify("2468"))
    }

    @Test
    fun lockoutIsEnforcedBeyondTheScreen() {
        store.setCredential(LockType.PIN, "4321")
        repeat(5) { assertEquals(SecurePrefs.Result.WRONG, store.verify("000$it")) }
        assertTrue(store.lockoutRemainingMillis() > 25_000)
        // Even the right PIN is not checked while locked out.
        assertEquals(SecurePrefs.Result.LOCKED_OUT, store.verify("4321"))
    }

    @Test
    fun lockoutSurvivesAWallClockChange() {
        store.setCredential(LockType.PIN, "4321")
        repeat(5) { store.verify("000$it") }
        // The old version stored a wall-clock deadline; a value from the past must not matter.
        prefs.edit().putLong("lockout_until", 0).commit()
        assertTrue(store.lockoutRemainingMillis() > 25_000)
    }

    @Test
    fun damagedSettingsDoNotCrash() {
        prefs.edit()
            .putString("lock_type", "PIN")
            .putString("salt", "%%% not base64")
            .putString("hash", "%%%")
            .putInt("hash_scheme", 1)
            .commit()
        assertEquals(SecurePrefs.Result.WRONG, store.verify("1234"))
        prefs.edit().putString("locked_packages", "not a set").commit()
        assertTrue(store.lockedPackages.isEmpty())
        prefs.edit().clear().putInt("lock_type", 3).commit()
        assertNull(store.lockType)
    }
}
