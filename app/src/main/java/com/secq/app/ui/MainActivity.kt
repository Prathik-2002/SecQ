package com.secq.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.secq.app.R
import com.secq.app.data.AppEntry
import com.secq.app.data.InstalledApps
import com.secq.app.data.SecurePrefs
import com.secq.app.databinding.ActivityMainBinding
import com.secq.app.security.BiometricHelper
import com.secq.app.service.AppLockAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Home screen: protection status and the list of apps to lock. SecQ itself needs unlocking. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var store: SecurePrefs
    private lateinit var adapter: AppListAdapter
    private var allApps: List<AppEntry> = emptyList()
    private var authenticated = false
    private var awaitingResult = false

    private val setup = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        if (store.hasCredential) {
            authenticated = true
            refresh()
        } else {
            finish()
        }
    }

    private val changeLock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        if (it.resultCode == RESULT_OK) Snackbar.make(binding.root, R.string.lock_changed, Snackbar.LENGTH_SHORT).show()
        invalidateOptionsMenu()
    }

    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        awaitingResult = false
        if (it.resultCode == RESULT_OK) {
            authenticated = true
            refresh()
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        store = SecurePrefs(this)
        authenticated = savedInstanceState?.getBoolean(STATE_AUTH) ?: false

        adapter = AppListAdapter(
            isLocked = { it in store.lockedPackages },
            onToggle = { app, locked ->
                store.setLocked(app.packageName, locked)
                updateCount()
                if (locked && !isServiceEnabled(this)) showEnableServiceDialog()
            },
        )
        binding.appList.adapter = adapter
        binding.search.doAfterTextChanged { filter() }
        binding.enableService.setOnClickListener { openAccessibilitySettings() }
        loadApps()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AUTH, authenticated)
    }

    override fun onStart() {
        super.onStart()
        if (awaitingResult) return
        when {
            !store.hasCredential -> {
                awaitingResult = true
                setup.launch(Intent(this, SetupActivity::class.java))
            }
            !authenticated -> {
                awaitingResult = true
                unlock.launch(LockActivity.selfUnlockIntent(this))
            }
            else -> refresh()
        }
    }

    override fun onStop() {
        super.onStop()
        // Ask again next time SecQ comes back, unless we are only showing our own screens.
        if (!awaitingResult && !isChangingConfigurations) authenticated = false
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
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

    private fun toggleBiometric() {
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
                store.biometricEnabled = true
                invalidateOptionsMenu()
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
        val enabled = isServiceEnabled(this)
        binding.statusTitle.setText(if (enabled) R.string.status_on else R.string.status_off)
        binding.statusBody.setText(if (enabled) R.string.status_on_body else R.string.status_off_body)
        binding.statusIcon.setImageResource(if (enabled) R.drawable.ic_shield_check else R.drawable.ic_shield_alert)
        binding.enableService.isVisible = !enabled
        invalidateOptionsMenu()
        updateCount()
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
        private const val STATE_AUTH = "authenticated"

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
