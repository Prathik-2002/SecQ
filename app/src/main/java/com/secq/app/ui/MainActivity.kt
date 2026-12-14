package com.secq.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.secq.app.R
import com.secq.app.admin.UninstallProtection
import com.secq.app.data.AppEntry
import com.secq.app.data.AppearanceStore
import com.secq.app.data.InstalledApps
import com.secq.app.data.SecurePrefs
import com.secq.app.databinding.ActivityMainBinding
import com.secq.app.security.AppAuth
import com.secq.app.security.BiometricHelper
import com.secq.app.service.AppLockAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Home screen: protection status and the list of apps to lock. SecQ itself needs unlocking. */
class MainActivity : AppCompatActivity(), AppAuth.SecQScreen {

    private lateinit var binding: ActivityMainBinding
    private lateinit var store: SecurePrefs
    private lateinit var adapter: AppListAdapter
    private var allApps: List<AppEntry> = emptyList()
    private var awaitingResult = false
    private var pendingMessage: Int? = null
    private var themeKey: Any? = null

    private val setup = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        // Backed out of first-time setup: close SecQ. Otherwise setup marked SecQ unlocked
        // once the owner chose a lock, and gate() handles the rest.
        if (store.hasCredential) gate() else finish()
    }

    private val changeLock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        if (it.resultCode == RESULT_OK) Snackbar.make(binding.root, R.string.lock_changed, Snackbar.LENGTH_SHORT).show()
        // The change screen closes itself if SecQ locked meanwhile; then ask to unlock here too.
        gate()
    }

    private val appearance = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        // A new accent only reaches screens created after it; redraw this one if it changed.
        if (themeKey != Theming.appThemeKey(AppearanceStore(this).load())) recreate() else gate()
    }

    private val enableUninstallProtection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        // Android's admin screen counts as leaving SecQ, so this usually asks to unlock again.
        if (UninstallProtection.sync(this)) pendingMessage = R.string.uninstall_protection_on
        gate()
    }

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        if (it.resultCode == RESULT_OK && AppAuth.isUnlocked) refresh() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        themeKey = Theming.appThemeKey(Theming.applyAppTheme(this))
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        secureWindow()
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        store = SecurePrefs(this)
        awaitingResult = savedInstanceState?.getBoolean(STATE_AWAITING) ?: false

        adapter = AppListAdapter(
            isLocked = { it in store.lockedPackages },
            onToggle = { app, locked ->
                if (AppAuth.isUnlocked) {
                    store.setLocked(app.packageName, locked)
                    updateCount()
                    if (locked && !isServiceEnabled(this)) showEnableServiceDialog()
                }
            },
        )
        binding.appList.adapter = adapter
        binding.search.doAfterTextChanged { filter() }
        binding.enableService.setOnClickListener { openAccessibilitySettings() }
        loadApps()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AWAITING, awaitingResult)
    }

    override fun onStart() {
        super.onStart()
        // A result from our own screen is on its way and will call gate() itself.
        if (!awaitingResult) gate()
    }

    /** Shows the app list only when SecQ is set up and unlocked; otherwise asks for that first. */
    private fun gate() {
        // Keep the app list hidden until SecQ is unlocked.
        binding.root.visibility = if (AppAuth.isUnlocked) View.VISIBLE else View.INVISIBLE
        when {
            !store.hasCredential -> {
                awaitingResult = true
                setup.launch(Intent(this, SetupActivity::class.java))
            }
            !AppAuth.isUnlocked -> {
                awaitingResult = true
                unlock.launch(LockActivity.selfUnlockIntent(this))
            }
            else -> refresh()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_uninstall_protection).isChecked = UninstallProtection.isActive(this)
        menu.findItem(R.id.action_biometric).apply {
            isVisible = BiometricHelper.isAvailable(this@MainActivity)
            isChecked = store.biometricEnabled
        }
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_change_lock -> {
            awaitingResult = true
            changeLock.launch(Intent(this, SetupActivity::class.java))
            true
        }
        R.id.action_biometric -> {
            toggleBiometric()
            true
        }
        R.id.action_uninstall_protection -> {
            toggleUninstallProtection()
            true
        }
        R.id.action_appearance -> {
            if (AppAuth.isUnlocked) {
                awaitingResult = true
                appearance.launch(Intent(this, AppearanceActivity::class.java))
            }
            true
        }
        R.id.action_about -> {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.app_name)
                .setMessage(R.string.about_text)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun toggleUninstallProtection() {
        if (!AppAuth.isUnlocked) return
        if (UninstallProtection.isActive(this)) {
            UninstallProtection.disable(this)
            invalidateOptionsMenu()
            Snackbar.make(binding.root, R.string.uninstall_protection_off, Snackbar.LENGTH_SHORT).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.uninstall_protection_title)
            .setMessage(R.string.uninstall_protection_body)
            .setPositiveButton(R.string.turn_on) { _, _ ->
                if (AppAuth.isUnlocked) {
                    awaitingResult = true
                    enableUninstallProtection.launch(UninstallProtection.enableIntent(this))
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun toggleBiometric() {
        if (!AppAuth.isUnlocked) return
        if (store.biometricEnabled) {
            store.biometricEnabled = false
            invalidateOptionsMenu()
            return
        }
        BiometricHelper.prompt(
            activity = this,
            title = getString(R.string.setup_biometric_title),
            subtitle = getString(R.string.biometric_subtitle),
            negativeText = getString(android.R.string.cancel),
            onSuccess = {
                if (AppAuth.isUnlocked) {
                    store.biometricEnabled = true
                    invalidateOptionsMenu()
                }
            },
        )
    }

    private fun loadApps() {
        binding.progress.isVisible = true
        lifecycleScope.launch {
            allApps = withContext(Dispatchers.IO) { InstalledApps.load(this@MainActivity) }
            binding.progress.isVisible = false
            filter()
        }
    }

    private fun filter() {
        val q = binding.search.text?.toString()?.trim().orEmpty()
        val locked = store.lockedPackages
        // Locked apps first, then alphabetical (the loader already sorted by name).
        val list = allApps
            .filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
            .sortedByDescending { it.packageName in locked }
        adapter.submitList(list)
        binding.empty.isVisible = list.isEmpty() && !binding.progress.isVisible
        updateCount()
    }

    private fun refresh() {
        binding.root.visibility = View.VISIBLE
        val enabled = isServiceEnabled(this)
        binding.statusTitle.setText(if (enabled) R.string.status_on else R.string.status_off)
        binding.statusBody.setText(if (enabled) R.string.status_on_body else R.string.status_off_body)
        binding.statusIcon.setImageResource(if (enabled) R.drawable.ic_shield_check else R.drawable.ic_shield_alert)
        binding.enableService.isVisible = !enabled
        invalidateOptionsMenu()
        updateCount()
        pendingMessage?.let {
            pendingMessage = null
            Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun updateCount() {
        val n = store.lockedPackages.size
        binding.lockedCount.text = resources.getQuantityString(R.plurals.locked_count, n, n)
    }

    private fun showEnableServiceDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.enable_service_title)
            .setMessage(R.string.enable_service_body)
            .setPositiveButton(R.string.open_settings) { _, _ -> openAccessibilitySettings() }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun openAccessibilitySettings() {
        awaitingResult = false
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    companion object {
        private const val STATE_AWAITING = "awaiting_result"

        fun isServiceEnabled(context: Context): Boolean {
            val expected = ComponentName(context, AppLockAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
