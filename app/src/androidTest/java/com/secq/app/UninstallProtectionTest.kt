package com.secq.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.UiAutomation
import android.content.ComponentName
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.secq.app.admin.UninstallProtection
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.security.AppAuth
import com.secq.app.security.TamperGuard
import com.secq.app.service.AppLockAccessibilityService
import com.secq.app.service.LockSession
import com.secq.app.ui.LockActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uninstall protection: the device admin switch, the lock shown over SecQ's pages in Settings,
 * and (with the real accessibility service turned on) that SecQ's App info page and uninstall
 * dialog really get locked while other apps' pages don't.
 */
@RunWith(AndroidJUnit4::class)
class UninstallProtectionTest {

    private val store get() = SecurePrefs(appContext)
    private val admin get() = UninstallProtection.component(appContext).flattenToShortString()
    private val service get() = ComponentName(appContext, AppLockAccessibilityService::class.java).flattenToString()
    private var previousServices: String? = null

    // Without this flag the test's own UiAutomation would switch SecQ's service off.
    private val automation: UiAutomation
        get() = InstrumentationRegistry.getInstrumentation()
            .getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)

    private fun shell(command: String): String {
        val pfd = automation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    @Before
    fun setUp() {
        clearPrefs()
        LockSession.clear()
        AppAuth.lock()
        store.setCredential(LockType.PIN, "4321")
    }

    @After
    fun tearDown() {
        shell("input keyevent KEYCODE_HOME")
        // Close whatever the test opened so nothing brings the lock screen back.
        TamperGuard.KNOWN_PACKAGES.forEach { shell("am force-stop $it") }
        previousServices?.let { restoreServices(it) }
        if (UninstallProtection.isActive(appContext)) UninstallProtection.disable(appContext)
        eventually { assertFalse("Device admin still active after tearDown", UninstallProtection.isActive(appContext)) }
        finishLockScreens()
        LockSession.clear()
    }

    @Test
    fun guardLockScreenShowsSecQAndUnlocksSettings() {
        val scenario = ActivityScenario.launch<LockActivity>(LockActivity.guardIntent(appContext, SETTINGS))
        onView(withId(R.id.appName)).check(matches(withText(R.string.app_name)))
        typePin("4321")
        eventually { assertEquals(Lifecycle.State.DESTROYED, scenario.state) }
        assertTrue(LockSession.guardUnlocked)
        assertEquals(SETTINGS, LockSession.unlockedPackage)
    }

    @Test
    fun wrongPinKeepsSettingsLocked() {
        ActivityScenario.launch<LockActivity>(LockActivity.guardIntent(appContext, SETTINGS)).use {
            typePin("1111")
            eventually { onView(withText(R.string.wrong_pin)).check(matches(isDisplayed())) }
            assertFalse(LockSession.guardUnlocked)
            assertEquals(Lifecycle.State.RESUMED, it.state)
        }
    }

    @Test
    fun activatingDeviceAdminTurnsProtectionOnAndOff() {
        assertFalse(UninstallProtection.isActive(appContext))
        shell("dpm set-active-admin $admin")
        eventually {
            assertTrue(UninstallProtection.isActive(appContext))
            assertTrue(store.uninstallProtection)
        }
        UninstallProtection.disable(appContext)
        eventually {
            assertFalse(UninstallProtection.isActive(appContext))
            assertFalse(store.uninstallProtection)
        }
    }

    @Test
    fun secqSettingsPagesAreLockedAndOtherAppsAreNot() {
        enableServiceAndProtection()

        // Another app's App info page stays open.
        open("android.settings.APPLICATION_DETAILS_SETTINGS", "com.android.shell")
        assertFalse("Another app's App info was locked", waitForGuard(4_000))

        // SecQ's App info page (uninstall, force stop, clear storage) asks for the lock.
        goHome()
        open("android.settings.APPLICATION_DETAILS_SETTINGS", appContext.packageName)
        assertTrue("SecQ's App info wasn't locked. ${screenText()}", waitForGuard())
        finishLockScreens()

        // So does the uninstall dialog, e.g. from the home screen or the app store.
        goHome()
        open("android.intent.action.DELETE", appContext.packageName)
        assertTrue("Uninstalling SecQ wasn't locked. ${screenText()}", waitForGuard())
    }

    @Test
    fun nothingIsLockedWithProtectionOff() {
        enableService()
        open("android.settings.APPLICATION_DETAILS_SETTINGS", appContext.packageName)
        assertFalse(waitForGuard(4_000))
    }

    private fun enableService() {
        previousServices = shell("settings get secure enabled_accessibility_services").trim()
        shell("settings put secure enabled_accessibility_services $service")
        shell("settings put secure accessibility_enabled 1")
        val am = appContext.getSystemService(AccessibilityManager::class.java)
        eventually(20_000) {
            val on = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.packageName == appContext.packageName }
            assertTrue("SecQ's service didn't start", on)
        }
    }

    private fun enableServiceAndProtection() {
        enableService()
        shell("dpm set-active-admin $admin")
        eventually { assertTrue("Device admin didn't turn protection on", store.uninstallProtection) }
        // Give the service a moment to switch on content events.
        Thread.sleep(1_000)
    }

    private fun restoreServices(previous: String) {
        if (previous.isEmpty() || previous == "null") {
            shell("settings delete secure enabled_accessibility_services")
        } else {
            shell("settings put secure enabled_accessibility_services $previous")
        }
    }

    /** Opened from the shell, like a person would from the launcher or app store. */
    private fun open(action: String, pkg: String) {
        // A fresh Settings each time; otherwise Android may bring back the page opened before.
        shell("am force-stop com.android.settings")
        shell("am start -W --activity-clear-task -a $action -d package:$pkg")
    }

    private fun goHome() {
        shell("input keyevent KEYCODE_HOME")
        Thread.sleep(1_000)
        LockSession.clear()
    }

    private fun lockScreens(): List<Activity> {
        var found = emptyList<Activity>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync { found = lockScreensOnMain() }
        return found
    }

    private fun guardShowing(): Boolean {
        var showing = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            showing = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .any { it is LockActivity && it.intent.getBooleanExtra(LockActivity.EXTRA_GUARD, false) }
        }
        return showing
    }

    private fun finishLockScreens() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { lockScreensOnMain().forEach { it.finish() } }
        eventually { assertTrue("Lock screen didn't close: ${lockScreens()}", lockScreens().isEmpty()) }
    }

    private fun lockScreensOnMain(): List<Activity> {
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        return listOf(Stage.RESUMED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED, Stage.CREATED)
            .flatMap { monitor.getActivitiesInStage(it) }
            .filter { it.javaClass == LockActivity::class.java }
    }

    /** Waits up to [timeoutMs] for the guard lock screen. */
    private fun waitForGuard(timeoutMs: Long = 20_000): Boolean {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (guardShowing()) return true
            Thread.sleep(200)
        }
        return false
    }

    /** What is on screen (text and whether it is inside something tappable), for failure messages. */
    private fun screenText(): String = runCatching {
        val root = automation.rootInActiveWindow ?: return "(no window)"
        val out = StringBuilder("window ${root.packageName}:")
        fun walk(node: AccessibilityNodeInfo, control: Boolean, depth: Int) {
            val c = control || node.isClickable || node.isEditable
            node.text?.let { out.append("\n  ").append(if (c) "[tap] " else "").append(it) }
            node.contentDescription?.let { out.append("\n  ").append(if (c) "[tap] " else "").append("desc: ").append(it) }
            if (depth < 40) for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, c, depth + 1) }
        }
        walk(root, false, 0)
        out.toString()
    }.getOrDefault("(couldn't read screen)")

    private companion object {
        const val SETTINGS = "com.android.settings"
    }
}
