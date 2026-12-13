package com.secq.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.SystemClock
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
    private var lastPromptPackage: String? = null
    private var lastPromptAt = 0L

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
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignored) return

        val unlocked = LockSession.unlockedPackage
        if (unlocked != null && unlocked != pkg) LockSession.clear()

        if (pkg !in locked || pkg == LockSession.unlockedPackage) return
        if (!store.hasCredential) return

        // Several window events fire as an app opens; prompt only once.
        val now = SystemClock.elapsedRealtime()
        if (pkg == lastPromptPackage && now - lastPromptAt < PROMPT_DEBOUNCE_MS) return
        lastPromptPackage = pkg
        lastPromptAt = now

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
        val keyboards = imm?.enabledInputMethodList?.map { it.packageName }.orEmpty()
        return setOf(packageName, "com.android.systemui") + keyboards
    }

    private companion object {
        const val PROMPT_DEBOUNCE_MS = 800L
    }
}
