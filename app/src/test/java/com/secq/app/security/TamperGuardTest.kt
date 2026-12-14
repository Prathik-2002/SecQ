package com.secq.app.security

import com.secq.app.security.TamperGuard.Node
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TamperGuardTest {

    private val names = listOf("SecQ", "SecQ App Lock")

    private fun plain(vararg texts: String) = texts.map { Node(it, insideControl = false) }
    private fun rows(vararg texts: String) = texts.map { Node(it, insideControl = true) }

    @Test
    fun appInfoPageForSecQIsGuarded() {
        val screen = plain("App info", "SecQ", "Version 0.1.0") + rows("Open", "Uninstall", "Force stop")
        assertTrue(TamperGuard.isSecQScreen(screen, names))
    }

    @Test
    fun appInfoPageForAnotherAppIsNot() {
        val screen = plain("App info", "Chrome") + rows("Open", "Uninstall", "Force stop")
        assertFalse(TamperGuard.isSecQScreen(screen, names))
    }

    @Test
    fun listsThatMentionSecQInARowStayOpen() {
        // All apps, accessibility services, device admin apps, battery usage.
        val screen = plain("Apps", "Downloaded apps") + rows("Calculator", "SecQ", "SecQ App Lock", "Off")
        assertFalse(TamperGuard.isSecQScreen(screen, names))
    }

    @Test
    fun searchingSettingsForSecQStaysOpen() {
        assertFalse(TamperGuard.isSecQScreen(rows("secq", "SecQ App Lock"), names))
    }

    @Test
    fun accessibilityPageAndDialogsAreGuarded() {
        assertTrue(TamperGuard.isSecQScreen(plain("About SecQ App Lock") + rows("Use SecQ App Lock"), names))
        assertTrue(TamperGuard.isSecQScreen(plain("Stop SecQ App Lock?") + rows("Cancel", "Stop"), names))
        assertTrue(TamperGuard.isSecQScreen(plain("Do you want to uninstall this app?", "SecQ") + rows("Cancel", "OK"), names))
        assertTrue(TamperGuard.isSecQScreen(plain("Device admin app", "SecQ") + rows("Deactivate this device admin app"), names))
    }

    @Test
    fun matchIgnoresCase() {
        assertTrue(TamperGuard.isSecQScreen(plain("SECQ"), names))
    }

    @Test
    fun emptyOrTooShortNamesNeverMatch() {
        // A missing label must not turn every Settings screen into a lock screen.
        assertFalse(TamperGuard.isSecQScreen(plain("Settings", "App info"), listOf("", " ", "a")))
        assertFalse(TamperGuard.isSecQScreen(listOf(Node(null, false)), names))
    }

    @Test
    fun onlyChecksGuardedPackagesWhenOnAndNotYetUnlocked() {
        val guarded = setOf("com.android.settings")
        assertTrue(TamperGuard.shouldCheck("com.android.settings", true, guarded, null, false))
        assertFalse(TamperGuard.shouldCheck("com.android.settings", false, guarded, null, false))
        assertFalse(TamperGuard.shouldCheck("com.example.notes", true, guarded, null, false))
        assertFalse(TamperGuard.shouldCheck("com.android.settings", true, guarded, null, true))
        // Settings itself is a locked app and was just unlocked: don't ask a second time.
        assertFalse(TamperGuard.shouldCheck("com.android.settings", true, guarded, "com.android.settings", false))
        assertTrue(TamperGuard.shouldCheck("com.android.settings", true, guarded, "com.example.notes", false))
    }
}
