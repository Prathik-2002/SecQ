package com.secq.app.service

/**
 * In-memory record of what the user has just unlocked. It is cleared as soon as the user leaves
 * it or the screen turns off, so it locks again next time.
 */
object LockSession {
    /** The locked app the user has just unlocked. */
    @Volatile
    var unlockedPackage: String? = null

    /**
     * The user entered the lock to open SecQ's pages in Settings (uninstall protection). Stays
     * true while they move between Settings and the uninstall dialog.
     */
    @Volatile
    var guardUnlocked: Boolean = false

    fun clear() {
        unlockedPackage = null
        guardUnlocked = false
    }
}
