package com.secq.app

import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.secq.app.data.Accent
import com.secq.app.data.Appearance
import com.secq.app.data.AppearanceStore
import com.secq.app.data.KeyStyle
import com.secq.app.data.LockBackground
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.data.ThemeMode
import com.secq.app.security.AppAuth
import com.secq.app.ui.AppearanceActivity
import com.secq.app.ui.LockActivity
import com.secq.app.ui.MainActivity
import com.secq.app.ui.PatternLockView
import com.secq.app.ui.PinDotsView
import com.secq.app.ui.PinPadView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceTest {

    private val store get() = AppearanceStore(appContext)

    @Before
    fun setUp() {
        clearPrefs()
        AppAuth.lock()
        resetNightMode()
    }

    @After
    fun tearDown() {
        clearPrefs()
        resetNightMode()
    }

    private fun resetNightMode() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    private fun setPin() = SecurePrefs(appContext).setCredential(LockType.PIN, "2468")

    @Test
    fun lockScreenHidesClockByDefault() {
        setPin()
        ActivityScenario.launch<LockActivity>(LockActivity.selfUnlockIntent(appContext))
        eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
        onView(withId(R.id.clockGroup)).check(matches(withEffectiveVisibility(Visibility.GONE)))
    }

    @Test
    fun lockScreenShowsClockAndStyledKeys() {
        setPin()
        store.save(Appearance(showClock = true, keyStyle = KeyStyle.FILLED, lockBackground = LockBackground.GRADIENT))
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.selfUnlockIntent(appContext))
        eventually { onView(withId(R.id.clock)).check(matches(isDisplayed())) }
        onView(withId(R.id.date)).check(matches(isDisplayed()))
        scenario.onActivity {
            assertEquals(KeyStyle.FILLED, it.findViewById<PinPadView>(R.id.pinPad).keyStyle)
        }
    }

    @Test
    fun filledKeysWithHiddenPressesStillUnlock() {
        setPin()
        store.save(Appearance(keyStyle = KeyStyle.FILLED, hideKeyAnimation = true, vibrateOnTouch = false))
        ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
        typePin("2468")
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
    }

    @Test
    fun hiddenPatternStillUnlocks() {
        SecurePrefs(appContext).setCredential(LockType.PATTERN, com.secq.app.security.CredentialRules.encodePattern(listOf(0, 1, 2, 5)))
        store.save(Appearance(showPatternTrail = false))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withText(R.string.draw_pattern)).check(matches(isDisplayed())) }
        onView(withId(R.id.patternView)).check { view, _ -> assertFalse((view as PatternLockView).showTrail) }
        onView(withId(R.id.patternView)).perform(drawPattern(0, 1, 2, 5))
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
        scenario.close()
    }

    @Test
    fun setupAlwaysShowsThePatternBeingSet() {
        store.save(Appearance(showPatternTrail = false))
        ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withId(R.id.choosePattern)).check(matches(isDisplayed())) }
        onView(withId(R.id.choosePattern)).perform(click())
        onView(withId(R.id.patternView)).check { view, _ -> assertTrue((view as PatternLockView).showTrail) }
    }

    @Test
    fun appearanceOpensFromMenuAndSavesChoices() {
        setPin()
        ActivityScenario.launch(MainActivity::class.java)
        eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
        typePin("2468")
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }

        openActionBarOverflowOrOptionsMenu(appContext)
        onView(withText(R.string.appearance)).perform(click())
        eventually { onView(withText(R.string.appearance_accent)).check(matches(isDisplayed())) }

        onView(withText(R.string.bg_black)).perform(scrollTo(), click())
        onView(withText(R.string.keys_outlined)).perform(scrollTo(), click())
        onView(withId(R.id.showClock)).perform(scrollTo(), click())
        onView(withId(R.id.showPatternTrail)).perform(scrollTo(), click())
        eventually {
            val saved = store.load()
            assertEquals(LockBackground.BLACK, saved.lockBackground)
            assertEquals(KeyStyle.OUTLINED, saved.keyStyle)
            assertTrue(saved.showClock)
            assertFalse(saved.showPatternTrail)
        }

        // A new accent redraws the screen and is kept.
        onView(withText(R.string.accent_teal)).perform(scrollTo(), click())
        eventually { assertEquals(Accent.TEAL, store.load().accent) }
        // The page is scrolled, so look for the toolbar title rather than a section title.
        eventually { onView(withText(R.string.appearance)).check(matches(isDisplayed())) }
        onView(withText(R.string.accent_teal)).check(matches(isDisplayed()))

        // Back on the home screen, still unlocked.
        pressBack()
        eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
        assertTrue(AppAuth.isUnlocked)
    }

    @Test
    fun darkThemeIsSavedAndApplied() {
        setPin()
        AppAuth.unlock()
        ActivityScenario.launch(AppearanceActivity::class.java)
        eventually { onView(withId(R.id.themeDark)).check(matches(isDisplayed())) }
        onView(withId(R.id.themeDark)).perform(click())
        eventually {
            assertEquals(ThemeMode.DARK, store.load().themeMode)
            assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())
        }
        // The screen comes back in dark mode with the choice still selected.
        eventually { onView(withId(R.id.themeDark)).check(matches(isDisplayed())) }
        onView(withId(R.id.themeGroup)).check { view, _ ->
            assertEquals(R.id.themeDark, (view as com.google.android.material.button.MaterialButtonToggleGroup).checkedButtonId)
        }
    }

    @Test
    fun appearanceClosesIfSecQIsLocked() {
        setPin()
        val scenario = ActivityScenario.launch(AppearanceActivity::class.java)
        eventually { assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state) }
    }

    @Test
    fun previewShowsLockScreenButChecksNothing() {
        setPin()
        AppAuth.unlock()
        ActivityScenario.launch(AppearanceActivity::class.java)
        eventually { onView(withId(R.id.previewButton)).perform(scrollTo(), click()) }
        eventually { onView(withText(R.string.preview_hint)).check(matches(isDisplayed())) }
        typePin("2468")
        onView(withText(R.string.preview_hint)).check(matches(isDisplayed()))
        onView(withId(R.id.pinDots)).check { view, _ -> assertEquals(0, (view as PinDotsView).count) }
        assertEquals(0, SecurePrefs(appContext).lockoutRemainingMillis())
        pressBack()
        // Back on Appearance, still scrolled down to the preview button.
        eventually { onView(withId(R.id.previewButton)).check(matches(isDisplayed())) }
    }

    @Test
    fun wallpaperBackgroundKeepsScreenSecure() {
        setPin()
        store.save(Appearance(lockBackground = LockBackground.WALLPAPER))
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.selfUnlockIntent(appContext))
        eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
        scenario.onActivity {
            val flags = it.window.attributes.flags
            assertTrue(flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)
            assertTrue(flags and android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER != 0)
        }
    }
}
