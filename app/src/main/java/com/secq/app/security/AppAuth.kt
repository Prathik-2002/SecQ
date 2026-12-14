package com.secq.app.security

/**
 * Whether SecQ's own settings are unlocked. Kept only in memory and dropped as soon as none of
 * SecQ's own screens is on screen any more, so leaving SecQ (home, recents, another app, or the
 * process being killed) always means unlocking again. Every screen that can change the lock or
 * the list of locked apps checks this when it starts.
 */
object AppAuth {

    /** Marks an activity as one of SecQ's own protected screens. */
    interface SecQScreen

    @Volatile
    var isUnlocked: Boolean = false
        private set

    private var startedScreens = 0

    fun unlock() {
        isUnlocked = true
    }

    fun lock() {
        isUnlocked = false
    }

    @Synchronized
    fun screenStarted() {
        startedScreens++
    }

    @Synchronized
    fun screenStopped(changingConfigurations: Boolean) {
        startedScreens = (startedScreens - 1).coerceAtLeast(0)
        // A rotation stops and restarts the screen; that is not leaving SecQ.
        if (startedScreens == 0 && !changingConfigurations) lock()
    }
}
