package com.secq.app

import android.app.Activity
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.pressImeActionButton
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.isNotEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.service.LockSession
import com.secq.app.ui.LockActivity
import org.hamcrest.Matchers.`is`
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LockScreenTest {

    private val target = "com.android.settings"

    @Before
    fun setUp() {
        clearPrefs()
        LockSession.clear()
    }

    private fun setLock(type: LockType, secret: String) = SecurePrefs(appContext).setCredential(type, secret)

    @Test
    fun correctPinUnlocksLockedApp() {
        setLock(LockType.PIN, "4321")
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target))
        onView(withText(R.string.enter_pin)).check(matches(isDisplayed()))
        typePin("4321")
        eventually { assertEquals(Lifecycle.State.DESTROYED, scenario.state) }
        assertEquals(target, LockSession.unlockedPackage)
    }

    @Test
    fun wrongPinKeepsAppLocked() {
        setLock(LockType.PIN, "4321")
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target))
        typePin("9999")
        eventually { onView(withText(R.string.wrong_pin)).check(matches(isDisplayed())) }
        assertNull(LockSession.unlockedPackage)
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun passwordUnlocks() {
        setLock(LockType.PASSWORD, "correct horse")
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target))
        onView(withText(R.string.enter_password)).check(matches(isDisplayed()))
        onView(withId(R.id.passwordField)).perform(typeText("wrong horse"), pressImeActionButton())
        eventually { onView(withText(R.string.wrong_password)).check(matches(isDisplayed())) }
        onView(withId(R.id.passwordField)).perform(typeText("correct horse"), pressImeActionButton())
        eventually { assertEquals(Lifecycle.State.DESTROYED, scenario.state) }
        assertEquals(target, LockSession.unlockedPackage)
    }

    @Test
    fun patternUnlocks() {
        setLock(LockType.PATTERN, "03678")
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target))
        onView(withText(R.string.draw_pattern)).check(matches(isDisplayed()))
        onView(withId(R.id.patternView)).perform(drawPattern(0, 1, 2))
        eventually { onView(withText(R.string.wrong_pattern)).check(matches(isDisplayed())) }
        Thread.sleep(800) // let the red error pattern clear
        onView(withId(R.id.patternView)).perform(drawPattern(0, 3, 6, 7, 8))
        eventually { assertEquals(Lifecycle.State.DESTROYED, scenario.state) }
        assertEquals(target, LockSession.unlockedPackage)
    }

    @Test
    fun selfUnlockReturnsOk() {
        setLock(LockType.PIN, "1357")
        val scenario = ActivityScenario.launchActivityForResult<Activity>(LockActivity.selfUnlockIntent(appContext))
        typePin("1357")
        eventually { assertEquals(Activity.RESULT_OK, scenario.result.resultCode) }
        // Unlocking SecQ itself must not mark some other app as unlocked.
        assertNull(LockSession.unlockedPackage)
    }

    @Test
    fun fiveWrongAttemptsLockOutInput() {
        setLock(LockType.PIN, "4321")
        ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target))
        repeat(4) { attempt ->
            typePin("000$attempt")
            // Wait for each check to finish (keypad re-enabled) before the next try.
            eventually { onView(withTagValue(`is`("key_1"))).check(matches(isEnabled())) }
        }
        typePin("0004")
        eventually { onView(withSubstring("Too many attempts")).check(matches(isDisplayed())) }
        onView(withTagValue(`is`("key_1"))).check(matches(isNotEnabled()))
        assertNull(LockSession.unlockedPackage)
    }
}
