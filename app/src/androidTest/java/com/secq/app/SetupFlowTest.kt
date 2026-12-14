package com.secq.app

import android.app.Activity
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.pressImeActionButton
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.ui.SetupActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupFlowTest {

    @Before
    fun setUp() = clearPrefs()

    private val store get() = SecurePrefs(appContext)

    @Test
    fun setPin() {
        val scenario = ActivityScenario.launchActivityForResult(SetupActivity::class.java)
        onView(withId(R.id.choosePin)).perform(click())
        onView(withText(R.string.setup_enter_pin)).check(matches(isDisplayed()))
        typePin("2580")
        onView(withText(R.string.setup_confirm_pin)).check(matches(isDisplayed()))
        typePin("2580")
        // The test emulator has no enrolled biometric, so setup finishes right after saving.
        eventually { assertEquals(Activity.RESULT_OK, scenario.result.resultCode) }
        assertEquals(LockType.PIN, store.lockType)
        assertEquals(SecurePrefs.Result.OK, store.verify("2580"))
        assertEquals(SecurePrefs.Result.WRONG, store.verify("0000"))
    }

    @Test
    fun pinTooShortIsRejected() {
        ActivityScenario.launch(SetupActivity::class.java)
        onView(withId(R.id.choosePin)).perform(click())
        typePin("12")
        onView(withId(R.id.error)).check(matches(withText("Use at least 4 digits")))
        onView(withText(R.string.setup_enter_pin)).check(matches(isDisplayed()))
        assertFalse(store.hasCredential)
    }

    @Test
    fun mismatchedConfirmIsRejected() {
        ActivityScenario.launch(SetupActivity::class.java)
        onView(withId(R.id.choosePin)).perform(click())
        typePin("1111")
        typePin("2222")
        onView(withText(R.string.setup_mismatch)).check(matches(isDisplayed()))
        assertFalse(store.hasCredential)
        // Still on the confirm step; the right PIN now saves it.
        typePin("1111")
        eventually { assertTrue(store.hasCredential) }
        assertEquals(SecurePrefs.Result.OK, store.verify("1111"))
    }

    @Test
    fun setPassword() {
        val scenario = ActivityScenario.launchActivityForResult(SetupActivity::class.java)
        onView(withId(R.id.choosePassword)).perform(click())
        onView(withId(R.id.passwordField)).perform(typeText("open sesame"), pressImeActionButton())
        onView(withText(R.string.setup_confirm_password)).check(matches(isDisplayed()))
        onView(withId(R.id.passwordField)).perform(typeText("open sesame"), pressImeActionButton())
        eventually { assertEquals(Activity.RESULT_OK, scenario.result.resultCode) }
        assertEquals(LockType.PASSWORD, store.lockType)
        assertEquals(SecurePrefs.Result.OK, store.verify("open sesame"))
    }

    @Test
    fun setPattern() {
        val scenario = ActivityScenario.launchActivityForResult(SetupActivity::class.java)
        onView(withId(R.id.choosePattern)).perform(click())
        onView(withId(R.id.patternView)).perform(drawPattern(0, 1, 2, 5, 8))
        onView(withText(R.string.setup_confirm_pattern)).check(matches(isDisplayed()))
        onView(withId(R.id.patternView)).perform(drawPattern(0, 1, 2, 5, 8))
        eventually { assertEquals(Activity.RESULT_OK, scenario.result.resultCode) }
        assertEquals(LockType.PATTERN, store.lockType)
        assertEquals(SecurePrefs.Result.OK, store.verify("01258"))
    }

    @Test
    fun patternTooShortIsRejected() {
        ActivityScenario.launch(SetupActivity::class.java)
        onView(withId(R.id.choosePattern)).perform(click())
        onView(withId(R.id.patternView)).perform(drawPattern(0, 1))
        onView(withId(R.id.error)).check(matches(withText("Connect at least 4 dots")))
        assertFalse(store.hasCredential)
    }
}
