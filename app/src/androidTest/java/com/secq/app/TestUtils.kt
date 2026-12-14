package com.secq.app

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import com.secq.app.ui.PatternLockView
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.`is`

val appContext get() = ApplicationProvider.getApplicationContext<android.content.Context>()

fun clearPrefs() {
    appContext.getSharedPreferences("secq", 0).edit().clear().commit()
    appContext.getSharedPreferences(com.secq.app.data.AppearanceStore.FILE, 0).edit().clear().commit()
}

/** Taps the given digits on the visible keypad, then the OK key. */
fun typePin(pin: String) {
    pin.forEach { onView(allOf(withTagValue(`is`("key_$it")), isDisplayed())).perform(click()) }
    onView(allOf(withTagValue(`is`("key_ok")), isDisplayed())).perform(click())
}

/** Retries [block] until it stops throwing, for work done off the main thread (hashing). */
fun eventually(timeoutMs: Long = 15_000, block: () -> Unit) {
    val end = SystemClock.uptimeMillis() + timeoutMs
    while (true) {
        try {
            block()
            return
        } catch (t: Throwable) {
            if (SystemClock.uptimeMillis() > end) throw t
            Thread.sleep(100)
        }
    }
}

/** Drags a finger through the given pattern dots (0..8, row by row). */
fun drawPattern(vararg dots: Int): ViewAction = object : ViewAction {
    override fun getConstraints(): Matcher<View> = allOf(isAssignableFrom(PatternLockView::class.java), isDisplayed())
    override fun getDescription() = "draw pattern ${dots.joinToString("")}"
    override fun perform(uiController: UiController, view: View) {
        val cell = minOf(view.width, view.height) / 3f
        val left = (view.width - cell * 3) / 2
        val top = (view.height - cell * 3) / 2
        fun x(i: Int) = left + cell * (i % 3) + cell / 2
        fun y(i: Int) = top + cell * (i / 3) + cell / 2
        // Inject real screen touches (like a finger), not direct view calls.
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val t = SystemClock.uptimeMillis()
        fun send(action: Int, px: Float, py: Float) {
            val e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, loc[0] + px, loc[1] + py, 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            uiController.injectMotionEvent(e)
            e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, x(dots.first()), y(dots.first()))
        for (k in 1 until dots.size) {
            val a = dots[k - 1]
            val b = dots[k]
            for (s in 1..10) {
                send(MotionEvent.ACTION_MOVE, x(a) + (x(b) - x(a)) * s / 10, y(a) + (y(b) - y(a)) * s / 10)
            }
        }
        send(MotionEvent.ACTION_UP, x(dots.last()), y(dots.last()))
        uiController.loopMainThreadUntilIdle()
    }
}
