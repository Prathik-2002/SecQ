package com.secq.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.espresso.Root
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.secq.app.data.InstalledApps
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.security.AppAuth
import com.secq.app.service.LockSession
import com.secq.app.ui.LockActivity
import com.secq.app.ui.MainActivity
import com.secq.app.ui.SetupActivity
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures screenshots of SecQ's main screens for review. Skipped in normal test runs; run it
 * with the instrumentation argument `screenshots=true`. Images go to the app's files/screenshots.
 *
 * SecQ sets FLAG_SECURE, so the system screenshot tools return black frames. These are drawn
 * from the app's own views instead, which shows exactly what SecQ renders.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val outDir = File(appContext.filesDir, "screenshots")
    private val store get() = SecurePrefs(appContext)

    @Before
    fun setUp() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("screenshots") == "true")
        outDir.mkdirs()
        clearPrefs()
        LockSession.clear()
        AppAuth.lock()
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) }
    }

    @Test
    fun setupScreens() {
        ActivityScenario.launch(SetupActivity::class.java).use { s ->
            settle()
            capture(s, "01_setup_choose")
            onView(withId(R.id.choosePin)).perform(click())
            tap("1", "3", "5")
            capture(s, "02_setup_pin")
        }
        ActivityScenario.launch(SetupActivity::class.java).use { s ->
            onView(withId(R.id.choosePattern)).perform(click())
            settle()
            capture(s, "03_setup_pattern")
        }
        ActivityScenario.launch(SetupActivity::class.java).use { s ->
            onView(withId(R.id.choosePassword)).perform(click())
            settle()
            capture(s, "04_setup_password")
        }
    }

    @Test
    fun lockScreens() {
        val target = "com.android.settings"
        store.setCredential(LockType.PIN, "2468")
        ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target)).use { s ->
            onView(withText(R.string.enter_pin)).check(matches(isDisplayed()))
            tap("2", "4")
            capture(s, "05_lock_pin")
            tap("1", "1")
            onView(allOf(withTagValue(`is`("key_ok")), isDisplayed())).perform(click())
            eventually { onView(withText(R.string.wrong_pin)).check(matches(isDisplayed())) }
            capture(s, "06_lock_pin_wrong")
        }

        store.setCredential(LockType.PATTERN, "03678")
        ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target)).use { s ->
            onView(withText(R.string.draw_pattern)).check(matches(isDisplayed()))
            settle()
            capture(s, "07_lock_pattern")
            onView(withId(R.id.patternView)).perform(drawPattern(0, 1, 2, 5))
            eventually { onView(withText(R.string.wrong_pattern)).check(matches(isDisplayed())) }
            capture(s, "08_lock_pattern_wrong")
        }

        store.setCredential(LockType.PASSWORD, "correct horse")
        ActivityScenario.launch<LockActivity>(LockActivity.lockAppIntent(appContext, target)).use { s ->
            onView(withText(R.string.enter_password)).check(matches(isDisplayed()))
            onView(withId(R.id.passwordField)).perform(typeText("secret"), closeSoftKeyboard())
            settle()
            capture(s, "09_lock_password")
        }

        // Opening SecQ itself asks for the lock first.
        store.setCredential(LockType.PIN, "2468")
        ActivityScenario.launch<Activity>(LockActivity.selfUnlockIntent(appContext)).use { s ->
            onView(withText(R.string.enter_pin)).check(matches(isDisplayed()))
            settle()
            capture(s, "10_unlock_secq")
        }
    }

    @Test
    fun mainScreens() {
        mainScreen(dark = false, prefix = "11")
        mainScreen(dark = true, prefix = "15")
    }

    private fun mainScreen(dark: Boolean, prefix: String) {
        instrumentation.runOnMainSync {
            AppCompatDelegate.setDefaultNightMode(
                if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
        clearPrefs()
        store.setCredential(LockType.PIN, "2468")
        val apps = InstalledApps.load(appContext)
        apps.take(2).forEach { store.setLocked(it.packageName, true) }
        AppAuth.unlock()
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            eventually { onView(withText(R.string.status_off)).check(matches(isDisplayed())) }
            eventually {
                var count = 0
                s.onActivity { count = it.findViewById<RecyclerView>(R.id.appList).adapter?.itemCount ?: 0 }
                check(count > 0)
            }
            settle()
            capture(s, "${prefix}_apps${if (dark) "_dark" else ""}")
            if (dark) return

            openActionBarOverflowOrOptionsMenu(appContext)
            settle()
            capture(s, "12_menu", isPlatformPopup())
            onView(withText(R.string.about)).inRoot(isPlatformPopup()).perform(click())
            settle()
            capture(s, "13_about", isDialog())
            onView(withText(android.R.string.ok)).inRoot(isDialog()).perform(click())

            // Locking an app while protection is off asks to turn the service on.
            s.onActivity {
                val list = it.findViewById<RecyclerView>(R.id.appList)
                list.findViewHolderForAdapterPosition(minOf(2, list.adapter!!.itemCount - 1))!!.itemView.performClick()
            }
            eventually { onView(withText(R.string.enable_service_title)).inRoot(isDialog()).check(matches(isDisplayed())) }
            settle()
            capture(s, "14_enable_protection", isDialog())
        }
    }

    private fun tap(vararg keys: String) =
        keys.forEach { onView(allOf(withTagValue(`is`("key_$it")), isDisplayed())).perform(click()) }

    private fun settle() {
        instrumentation.waitForIdleSync()
        Thread.sleep(400)
    }

    /** Draws the activity's window, plus [overlay]'s window (a menu or dialog) on top if given. */
    private fun <A : Activity> capture(scenario: ActivityScenario<A>, name: String, overlay: Matcher<Root>? = null) {
        var overlayView: View? = null
        if (overlay != null) {
            onView(isRoot()).inRoot(overlay).perform(object : ViewAction {
                override fun getConstraints(): Matcher<View> = isRoot()
                override fun getDescription() = "grab window"
                override fun perform(uiController: UiController, view: View) {
                    overlayView = view.rootView
                }
            })
        }
        var bitmap: Bitmap? = null
        scenario.onActivity { activity ->
            val decor = activity.window.decorView
            val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            decor.draw(canvas)
            overlayView?.let { v ->
                val lp = v.layoutParams as? WindowManager.LayoutParams
                if (lp != null && lp.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                    canvas.drawColor(Color.argb((lp.dimAmount * 255).toInt(), 0, 0, 0))
                }
                val base = IntArray(2).also { decor.getLocationOnScreen(it) }
                val at = IntArray(2).also { v.getLocationOnScreen(it) }
                canvas.save()
                canvas.translate((at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat())
                v.draw(canvas)
                canvas.restore()
            }
            bitmap = bmp
        }
        File(outDir, "$name.png").outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
