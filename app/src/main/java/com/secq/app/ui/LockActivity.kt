package com.secq.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CountDownTimer
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.secq.app.R
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.databinding.ActivityLockBinding
import com.secq.app.security.AppAuth
import com.secq.app.security.BiometricHelper
import com.secq.app.service.LockSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The lock screen. Shown over a locked app by the accessibility service, and also used to unlock
 * SecQ itself (in that case it returns RESULT_OK instead of opening another app).
 */
open class LockActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLockBinding
    private lateinit var store: SecurePrefs
    private lateinit var input: CredentialInput
    private var targetPackage: String? = null
    /** Locking SecQ's own pages in Settings (uninstall protection), not an app. */
    private var guard = false
    private var lockoutTimer: CountDownTimer? = null
    private var biometricShown = false

    private val isSelfUnlock get() = this is SelfLockActivity

    override fun onCreate(savedInstanceState: Bundle?) {
        val appearance = Theming.applyLockTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        secureWindow()
        setContentView(binding.root)
        store = SecurePrefs(this)
        input = CredentialInput(binding.credential, ::check)
        Theming.styleLockScreen(this, binding, input, appearance)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
        binding.biometricButton.setOnClickListener { showBiometric() }
        bind(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The service asks again on every window change of the locked app. If this screen is
        // already locking that app, keep what the user has typed and don't re-show the prompt.
        if (intent.getStringExtra(EXTRA_PACKAGE) == targetPackage && intent.getBooleanExtra(EXTRA_GUARD, false) == guard) return
        setIntent(intent)
        biometricShown = false
        bind(intent)
    }

    override fun onResume() {
        super.onResume()
        updateLockout()
        if (!biometricShown && biometricReady()) {
            biometricShown = true
            binding.root.post { showBiometric() }
        }
    }

    override fun onStop() {
        super.onStop()
        // Coming back to this screen later should offer fingerprint / face again.
        if (!isChangingConfigurations) biometricShown = false
    }

    override fun onDestroy() {
        lockoutTimer?.cancel()
        super.onDestroy()
    }

    private fun bind(intent: Intent) {
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE)
        guard = intent.getBooleanExtra(EXTRA_GUARD, false)
        val type = store.lockType ?: LockType.PIN
        input.show(type)

        val target = targetPackage
        // Over SecQ's pages in Settings, show SecQ: that is what is being protected.
        if (target == null || guard) {
            binding.appIcon.setImageResource(R.mipmap.ic_launcher)
            binding.appName.text = getString(R.string.app_name)
        } else {
            val pm = packageManager
            try {
                val info = pm.getApplicationInfo(target, 0)
                binding.appIcon.setImageDrawable(pm.getApplicationIcon(info))
                binding.appName.text = pm.getApplicationLabel(info)
            } catch (_: PackageManager.NameNotFoundException) {
                binding.appName.text = target
            }
        }
        binding.prompt.setText(
            when (type) {
                LockType.PIN -> R.string.enter_pin
                LockType.PASSWORD -> R.string.enter_password
                LockType.PATTERN -> R.string.draw_pattern
            }
        )
        binding.error.text = null
        binding.biometricButton.isVisible = biometricReady()
    }

    private fun biometricReady() = store.biometricEnabled && BiometricHelper.isAvailable(this)

    private fun showBiometric() {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (store.lockoutRemainingMillis() > 0) return
        BiometricHelper.prompt(
            activity = this,
            title = getString(R.string.unlock_title, binding.appName.text),
            subtitle = getString(R.string.biometric_subtitle),
            negativeText = getString(R.string.use_lock_type, typeLabel()),
            onSuccess = {
                store.recordSuccess()
                unlocked()
            },
        )
    }

    private fun typeLabel() = when (store.lockType) {
        LockType.PASSWORD -> getString(R.string.type_password)
        LockType.PATTERN -> getString(R.string.type_pattern)
        else -> getString(R.string.type_pin)
    }

    private fun check(secret: String) {
        if (store.lockoutRemainingMillis() > 0) return
        input.setEnabled(false)
        lifecycleScope.launch {
            // PBKDF2 is deliberately slow, so keep it off the main thread.
            val result = withContext(Dispatchers.Default) { store.verify(secret) }
            input.setEnabled(true)
            when (result) {
                SecurePrefs.Result.OK -> unlocked()
                SecurePrefs.Result.LOCKED_OUT -> {
                    input.reset()
                    updateLockout()
                }
                SecurePrefs.Result.ERROR -> {
                    binding.error.setText(R.string.error_try_again)
                    input.showError()
                }
                SecurePrefs.Result.WRONG -> wrong()
            }
        }
    }

    private fun wrong() {
        binding.error.setText(
            when (input.type) {
                LockType.PIN -> R.string.wrong_pin
                LockType.PASSWORD -> R.string.wrong_password
                LockType.PATTERN -> R.string.wrong_pattern
            }
        )
        input.showError()
        updateLockout()
    }

    private fun updateLockout() {
        val remaining = store.lockoutRemainingMillis()
        lockoutTimer?.cancel()
        if (remaining <= 0) {
            input.setEnabled(true)
            return
        }
        input.setEnabled(false)
        lockoutTimer = object : CountDownTimer(remaining, 1000) {
            override fun onTick(ms: Long) {
                val seconds = (ms / 1000 + 1).toInt()
                binding.error.text = if (seconds > 90) {
                    getString(R.string.try_again_in_min, (seconds + 59) / 60)
                } else {
                    getString(R.string.try_again_in, seconds)
                }
            }

            override fun onFinish() {
                binding.error.text = null
                input.setEnabled(true)
            }
        }.start()
    }

    private fun unlocked() {
        if (isSelfUnlock) {
            AppAuth.unlock()
            setResult(RESULT_OK)
        } else {
            LockSession.unlockedPackage = targetPackage
            if (guard) LockSession.guardUnlocked = true
        }
        finish()
        overridePendingTransitionCompat()
    }

    /** Leaving without unlocking: a locked app goes to the home screen, SecQ just closes. */
    private fun leave() {
        if (!isSelfUnlock) {
            startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        setResult(RESULT_CANCELED)
        finish()
    }

    @Suppress("DEPRECATION")
    private fun overridePendingTransitionCompat() = overridePendingTransition(0, android.R.anim.fade_out)

    companion object {
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_GUARD = "guard"

        fun lockAppIntent(context: Context, packageName: String): Intent =
            Intent(context, LockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )

        /** Asks for the lock before SecQ's pages in Settings ([settingsPackage]) can be used. */
        fun guardIntent(context: Context, settingsPackage: String): Intent =
            lockAppIntent(context, settingsPackage).putExtra(EXTRA_GUARD, true)

        fun selfUnlockIntent(context: Context): Intent = Intent(context, SelfLockActivity::class.java)
    }
}

/** Launched for a result from SecQ's own screens; runs in the caller's task. */
class SelfLockActivity : LockActivity(), AppAuth.SecQScreen
