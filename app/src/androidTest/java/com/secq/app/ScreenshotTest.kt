package com.secq.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import com.secq.app.data.Accent
import com.secq.app.data.Appearance
import com.secq.app.data.AppearanceStore
import com.secq.app.data.KeyStyle
import com.secq.app.data.LockBackground
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.security.AppAuth
import com.secq.app.ui.AppearanceActivity
import com.secq.app.ui.LockActivity
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Saves pictures of the theme options for review. SecQ blocks system screenshots (FLAG_SECURE),
 * so this draws the app's own views into a bitmap instead. CI uploads them as an artifact.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    @Before
    fun setUp() {
        clearPrefs()
        AppAuth.lock()
        SecurePrefs(appContext).setCredential(LockType.PIN, "2468")
    }

    @After
    fun tearDown() {
        clearPrefs()
        setNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    private fun setNightMode(mode: Int) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun <A : Activity> ActivityScenario<A>.capture(name: String) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(300)
        onActivity {
            val view = it.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            TestStorage().openOutputFile("screenshots/$name.png").use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
        }
    }

    private fun lockScreen(name: String, appearance: Appearance) {
        AppearanceStore(appContext).save(appearance)
        ActivityScenario.launch<LockActivity>(LockActivity.selfUnlockIntent(appContext)).use {
            eventually { onView(withText(R.string.enter_pin)).check(matches(isDisplayed())) }
            it.capture(name)
        }
    }

    @Test
    fun lockScreenStyles() {
        lockScreen("lock_1_default", Appearance())
        lockScreen(
            "lock_2_clock_gradient_filled",
            Appearance(showClock = true, lockBackground = LockBackground.GRADIENT, keyStyle = KeyStyle.FILLED),
        )
        lockScreen(
            "lock_3_black_outlined_teal",
            Appearance(lockBackground = LockBackground.BLACK, keyStyle = KeyStyle.OUTLINED, accent = Accent.TEAL),
        )
        lockScreen(
            "lock_4_clock_gradient_pink",
            Appearance(showClock = true, lockBackground = LockBackground.GRADIENT, accent = Accent.PINK, keyStyle = KeyStyle.FILLED),
        )
    }

    @Test
    fun appearanceScreen() {
        AppearanceStore(appContext).save(Appearance(showClock = true, keyStyle = KeyStyle.FILLED))
        setNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        AppAuth.unlock()
        ActivityScenario.launch(AppearanceActivity::class.java).use {
            eventually { onView(withText(R.string.appearance_accent)).check(matches(isDisplayed())) }
            it.capture("settings_1_light")
        }
        AppearanceStore(appContext).save(Appearance(accent = Accent.GREEN, lockBackground = LockBackground.BLACK))
        setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        AppAuth.unlock()
        ActivityScenario.launch(AppearanceActivity::class.java).use {
            eventually { onView(withText(R.string.appearance_accent)).check(matches(isDisplayed())) }
            it.capture("settings_2_dark_green")
        }
    }
}
