package com.secq.app

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.security.AppAuth
import com.secq.app.ui.MainActivity
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {

    @Before
    fun setUp() {
        clearPrefs()
        AppAuth.lock()
    }

    @Test
    fun firstLaunchStartsSetupThenShowsAppList() {
        ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withText(R.string.setup_choose_title)).check(matches(isDisplayed())) }
        onView(withId(R.id.choosePin)).perform(click())
        typePin("2468")
        typePin("2468")
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
        onView(withId(R.id.appList)).check(matches(isDisplayed()))
    }

    @Test
    fun openingSecQAsksForUnlock() {
        SecurePrefs(appContext).setCredential(LockType.PIN, "2468")
        ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
        typePin("2468")
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
    }
}
