package com.secq.app.service

/**
 * In-memory record of which locked app the user has just unlocked. It is cleared as soon as the
 * user leaves that app or the screen turns off, so the app locks again next time.
 */
object LockSession {
    @Volatile
    var unlockedPackage: String? = null

    fun clear() {
        unlockedPackage = null
    }
}
