package com.secq.app.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.secq.app.R
import com.secq.app.data.SecurePrefs

/**
 * Uninstall protection: SecQ is a device admin app, so Android won't uninstall it until it is
 * deactivated, and the accessibility service asks for SecQ's lock before any of SecQ's pages in
 * Settings (App info, accessibility, deactivation) or the uninstall dialog can be used.
 *
 * SecQ asks for no admin powers at all (empty policy list); being an admin is only what makes
 * uninstalling a two-step job.
 */
object UninstallProtection {

    fun component(context: Context) = ComponentName(context, SecQDeviceAdmin::class.java)

    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    fun isActive(context: Context): Boolean =
        runCatching { dpm(context)?.isAdminActive(component(context)) == true }.getOrDefault(false)

    /** Android's "Activate device admin app?" screen for SecQ. */
    fun enableIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.uninstall_protection_admin_explanation))

    /** Turns protection off. Only called from inside SecQ, which is unlocked at that point. */
    fun disable(context: Context) {
        SecurePrefs(context).uninstallProtection = false
        runCatching { dpm(context)?.removeActiveAdmin(component(context)) }
    }

    /** Brings the saved switch in line with Android, e.g. after an update or a missed broadcast. */
    fun sync(context: Context): Boolean {
        val active = isActive(context)
        val store = SecurePrefs(context)
        if (store.uninstallProtection != active) store.uninstallProtection = active
        return active
    }
}

class SecQDeviceAdmin : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        SecurePrefs(context).uninstallProtection = true
    }

    override fun onDisabled(context: Context, intent: Intent) {
        SecurePrefs(context).uninstallProtection = false
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.uninstall_protection_disable_warning)
}
