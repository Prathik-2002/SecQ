package com.secq.app.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppAuthTest {

    @Before
    fun reset() {
        // Bring the shared counter back to zero between tests.
        repeat(10) { AppAuth.screenStopped(changingConfigurations = false) }
        AppAuth.lock()
    }

    @Test
    fun locksWhenTheLastSecQScreenCloses() {
        AppAuth.screenStarted()
        AppAuth.unlock()
        AppAuth.screenStopped(changingConfigurations = false)
        assertFalse(AppAuth.isUnlocked)
    }

    @Test
    fun movingBetweenSecQScreensKeepsItUnlocked() {
        AppAuth.screenStarted() // home screen
        AppAuth.unlock()
        AppAuth.screenStarted() // change lock screen opens on top
        AppAuth.screenStopped(changingConfigurations = false) // home screen goes behind it
        assertTrue(AppAuth.isUnlocked)
        AppAuth.screenStarted() // back to home
        AppAuth.screenStopped(changingConfigurations = false) // change lock screen closes
        assertTrue(AppAuth.isUnlocked)
        AppAuth.screenStopped(changingConfigurations = false) // user leaves SecQ
        assertFalse(AppAuth.isUnlocked)
    }

    @Test
    fun rotatingTheScreenKeepsItUnlocked() {
        AppAuth.screenStarted()
        AppAuth.unlock()
        AppAuth.screenStopped(changingConfigurations = true)
        assertTrue(AppAuth.isUnlocked)
        AppAuth.screenStarted()
        assertTrue(AppAuth.isUnlocked)
    }

    @Test
    fun startsLocked() {
        assertFalse(AppAuth.isUnlocked)
    }
}
