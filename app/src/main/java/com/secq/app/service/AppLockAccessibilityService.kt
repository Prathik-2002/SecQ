package com.secq.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.secq.app.R
import com.secq.app.admin.UninstallProtection
import com.secq.app.data.SecurePrefs
import com.secq.app.security.TamperGuard
import com.secq.app.ui.LockActivity

/**
 * Watches which app is in the foreground and shows [LockActivity] over any app the user has
 * locked. An accessibility service gets window changes immediately and is allowed to start an
 * activity from the background, which a usage-stats poller is not.
 *
 * With uninstall protection on it also looks at the text of Settings and package installer
 * screens, and locks the ones that could turn SecQ off or remove it (see [TamperGuard]).
 */
class AppLockAccessibilityService : AccessibilityService() {

    private lateinit var store: SecurePrefs
    private var locked: Set<String> = emptySet()
    private var ignored: Set<String> = emptySet()
    private var guarded: Set<String> = emptySet()
    private var secqNames: List<String> = emptyList()
    @Volatile private var guardEnabled = false
    private val handler = Handler(Looper.getMainLooper())
    private var pendingContentPackage: String? = null
    private var contentCheckPending = false
    private val contentCheck = Runnable {
        contentCheckPending = false
        try {
            pendingContentPackage?.let { guardIfNeeded(it) }
        } catch (_: RuntimeException) {
        }
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            SecurePrefs.KEY_LOCKED -> locked = store.lockedPackages
            SecurePrefs.KEY_UNINSTALL_PROTECTION -> updateGuard(store.uninstallProtection)
        }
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
        guarded = buildGuardedPackages()
        secqNames = listOfNotNull(
            runCatching { applicationInfo.loadLabel(packageManager).toString() }.getOrNull(),
            getString(R.string.app_name),
            getString(R.string.accessibility_service_label),
        ).distinct()
        store.registerListener(prefsListener)
        updateGuard(UninstallProtection.sync(this))
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    /** Content changes are only needed (and only asked for) while uninstall protection is on. */
    private fun updateGuard(enabled: Boolean) {
        guardEnabled = enabled
        runCatching {
            val info = serviceInfo ?: return
            info.eventTypes = if (enabled) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            } else {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            }
            serviceInfo = info
        }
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
        if (event == null || !::store.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignored) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowChanged(pkg)
            // Settings fills in a page after it opens, so its text may only be there now.
            // Checked at most every CONTENT_CHECK_DELAY_MS, not on each of the many content
            // events, but always once more after the last one.
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (!guardEnabled || pkg !in guarded) return
                pendingContentPackage = pkg
                if (!contentCheckPending) {
                    contentCheckPending = true
                    handler.postDelayed(contentCheck, CONTENT_CHECK_DELAY_MS)
                }
            }
        }
    }

    private fun onWindowChanged(pkg: String) {
        val unlocked = LockSession.unlockedPackage
        if (unlocked != null && unlocked != pkg) LockSession.unlockedPackage = null
        if (LockSession.guardUnlocked && pkg !in guarded) LockSession.guardUnlocked = false

        if (pkg in locked && pkg != LockSession.unlockedPackage && store.hasCredential) {
            // Asked on every window change of a locked app, with no debounce: a quick switch
            // back to the app (for example from recent apps) must never slip through. If the lock
            // screen is already up for this app, it just keeps showing.
            startActivity(LockActivity.lockAppIntent(this, pkg))
            return
        }
        guardIfNeeded(pkg)
    }

    private fun guardIfNeeded(pkg: String) {
        if (!TamperGuard.shouldCheck(pkg, guardEnabled, guarded, LockSession.unlockedPackage, LockSession.guardUnlocked)) return
        if (!store.hasCredential) return
        val root = rootInActiveWindow ?: return
        try {
            // Only the window in front counts, not one behind SecQ's own lock screen.
            if (root.packageName?.toString() != pkg) return
            if (TamperGuard.isSecQScreen(visibleText(root), secqNames)) {
                startActivity(LockActivity.guardIntent(this, pkg))
            }
        } finally {
            recycle(root)
        }
    }

    /** The text of the window, each marked with whether it sits inside something tappable. */
    private fun visibleText(root: AccessibilityNodeInfo): List<TamperGuard.Node> {
        val out = ArrayList<TamperGuard.Node>()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Boolean>>()
        stack.addLast(root to false)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_NODES) {
            val (node, parentControl) = stack.removeLast()
            visited++
            val control = parentControl || node.isClickable || node.isEditable
            if (node.isVisibleToUser) {
                node.text?.let { out += TamperGuard.Node(it.toString(), control) }
                node.contentDescription?.let { out += TamperGuard.Node(it.toString(), control) }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.addLast(it to control) }
            }
            if (node !== root) recycle(node)
        }
        stack.forEach { if (it.first !== root) recycle(it.first) }
        return out
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        // A no-op from Android 13; before that it returns the node to a shared pool.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) runCatching { node.recycle() }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(contentCheck)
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

    /** This phone's Settings and uninstall apps, plus the usual ones on other phones. */
    private fun buildGuardedPackages(): Set<String> {
        val pm = packageManager
        fun handlers(intent: Intent) = runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
        }.getOrNull().orEmpty()
        val found = handlers(Intent(Settings.ACTION_SETTINGS)) +
            handlers(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) +
            handlers(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)))
        return TamperGuard.KNOWN_PACKAGES + found - ignored
    }

    private companion object {
        const val MAX_NODES = 400
        const val CONTENT_CHECK_DELAY_MS = 150L
    }
}
