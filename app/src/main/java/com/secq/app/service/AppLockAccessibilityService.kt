package com.secq.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.secq.app.data.SecurePrefs
import com.secq.app.ui.LockActivity

/**
 * Watches which app is in the foreground and shows [LockActivity] over any app the user has
 * locked. An accessibility service gets window changes immediately and is allowed to start an
 * activity from the background, which a usage-stats poller is not.
 */
class AppLockAccessibilityService : AccessibilityService() {

    private lateinit var store: SecurePrefs
    private var locked: Set<String> = emptySet()
    private var ignored: Set<String> = emptySet()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == SecurePrefs.KEY_LOCKED) locked = store.lockedPackages
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) LockSession.clear()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = SecurePrefs(this)
        locked = store.lockedPackages
        ignored = buildIgnoredPackages()
        store.registerListener(prefsListener)
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // If this service crashes, Android turns it off and every app is left open, so nothing
        // that goes wrong in here may escape.
        try {
            handle(event)
        } catch (_: RuntimeException) {
        }
    }

    private fun handle(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!::store.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignored) return

        val unlocked = LockSession.unlockedPackage
        if (unlocked != null && unlocked != pkg) LockSession.clear()

        if (pkg !in locked || pkg == LockSession.unlockedPackage) return
        if (!store.hasCredential) return

        // Asked on every window change of a locked app, with no debounce: a quick switch back
        // to the app (for example from recent apps) must never slip through. If the lock screen
        // is already up for this app, it just keeps showing.
        startActivity(LockActivity.lockAppIntent(this, pkg))
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (::store.isInitialized) store.unregisterListener(prefsListener)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    /** Windows that should never relock the current app: SecQ itself, the shade, keyboards. */
    private fun buildIgnoredPackages(): Set<String> {
        val imm = getSystemService(InputMethodManager::class.java)
        val keyboards = runCatching { imm?.enabledInputMethodList?.map { it.packageName } }.getOrNull().orEmpty()
        return setOf(packageName, "com.android.systemui") + keyboards
    }
}
