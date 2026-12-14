package com.secq.app.ui

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.secq.app.R
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.databinding.ActivitySetupBinding
import com.secq.app.security.AppAuth
import com.secq.app.security.BiometricHelper
import com.secq.app.security.CredentialRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sets or changes the lock: choose PIN, pattern or password, enter it twice, then optionally turn
 * on fingerprint / face unlock. Returns RESULT_OK once a credential is saved.
 */
class SetupActivity : AppCompatActivity(), AppAuth.SecQScreen {

    private enum class Step { CHOOSE, ENTER, CONFIRM, BIOMETRIC }

    private lateinit var binding: ActivitySetupBinding
    private lateinit var store: SecurePrefs
    private lateinit var input: CredentialInput
    private var step = Step.CHOOSE
    private var type = LockType.PIN
    private var first: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val appearance = Theming.applyAppTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySetupBinding.inflate(layoutInflater)
        secureWindow()
        setContentView(binding.root)
        store = SecurePrefs(this)
        input = CredentialInput(binding.credential, ::onEntered)
        input.applyAppearance(appearance, onLockScreen = false)

        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.choosePin.setOnClickListener { choose(LockType.PIN) }
        binding.choosePattern.setOnClickListener { choose(LockType.PATTERN) }
        binding.choosePassword.setOnClickListener { choose(LockType.PASSWORD) }
        binding.biometricOn.setOnClickListener { enableBiometric() }
        binding.biometricSkip.setOnClickListener { finishSetup(biometric = false) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (step) {
                    Step.CHOOSE -> finish()
                    Step.ENTER, Step.CONFIRM -> show(Step.CHOOSE)
                    Step.BIOMETRIC -> finishSetup(biometric = false)
                }
            }
        })
        show(Step.CHOOSE)
    }

    override fun onStart() {
        super.onStart()
        // Someone left SecQ on this screen and SecQ has locked since: don't let the lock (or
        // fingerprint and face unlock) be changed without unlocking first.
        if (needsUnlock()) {
            setResult(RESULT_CANCELED)
            finish()
        }
    }

    /** Changing an existing lock needs SecQ unlocked. Setting the very first lock does not. */
    private fun needsUnlock() = store.hasCredential && !AppAuth.isUnlocked

    private fun choose(type: LockType) {
        this.type = type
        first = null
        show(Step.ENTER)
    }

    private fun show(step: Step) {
        this.step = step
        binding.chooseGroup.isVisible = step == Step.CHOOSE
        binding.credentialGroup.isVisible = step == Step.ENTER || step == Step.CONFIRM
        binding.biometricGroup.isVisible = step == Step.BIOMETRIC
        binding.error.text = null
        when (step) {
            Step.CHOOSE -> binding.title.setText(R.string.setup_choose_title)
            Step.ENTER -> {
                binding.title.setText(
                    when (type) {
                        LockType.PIN -> R.string.setup_enter_pin
                        LockType.PATTERN -> R.string.setup_draw_pattern
                        LockType.PASSWORD -> R.string.setup_enter_password
                    }
                )
                binding.hint.text = when (type) {
                    LockType.PIN -> getString(R.string.setup_pin_hint, CredentialRules.MIN_PIN_LENGTH)
                    LockType.PATTERN -> getString(R.string.setup_pattern_hint, CredentialRules.MIN_PATTERN_DOTS)
                    LockType.PASSWORD -> getString(R.string.setup_password_hint, CredentialRules.MIN_PASSWORD_LENGTH)
                }
                input.show(type)
            }
            Step.CONFIRM -> {
                binding.title.setText(
                    when (type) {
                        LockType.PIN -> R.string.setup_confirm_pin
                        LockType.PATTERN -> R.string.setup_confirm_pattern
                        LockType.PASSWORD -> R.string.setup_confirm_password
                    }
                )
                binding.hint.text = null
                input.show(type)
            }
            Step.BIOMETRIC -> binding.title.setText(R.string.setup_biometric_title)
        }
    }

    private fun onEntered(secret: String) {
        when (step) {
            Step.ENTER -> {
                val problem = CredentialRules.validate(type, secret)
                if (problem != null) {
                    binding.error.text = problem
                    input.showError()
                } else {
                    first = secret
                    show(Step.CONFIRM)
                }
            }
            Step.CONFIRM -> {
                if (secret != first) {
                    binding.error.setText(R.string.setup_mismatch)
                    input.showError()
                    return
                }
                if (needsUnlock()) return
                input.setEnabled(false)
                lifecycleScope.launch {
                    val saved = withContext(Dispatchers.Default) {
                        runCatching { store.setCredential(type, secret) }.isSuccess
                    }
                    // Whoever just chose the lock knows it, so SecQ counts as unlocked for them,
                    // as long as they are still on this screen.
                    if (saved && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) AppAuth.unlock()
                    first = null
                    input.setEnabled(true)
                    when {
                        !saved -> {
                            binding.error.setText(R.string.error_try_again)
                            input.showError()
                        }
                        BiometricHelper.isAvailable(this@SetupActivity) -> show(Step.BIOMETRIC)
                        else -> finishSetup(biometric = false)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun enableBiometric() {
        // Confirm the sensor works before turning it on.
        BiometricHelper.prompt(
            activity = this,
            title = getString(R.string.setup_biometric_title),
            subtitle = getString(R.string.biometric_subtitle),
            negativeText = getString(android.R.string.cancel),
            onSuccess = { finishSetup(biometric = true) },
        )
    }


    private fun finishSetup(biometric: Boolean) {
        if (isFinishing || !AppAuth.isUnlocked) return
        store.biometricEnabled = biometric
        setResult(RESULT_OK)
        finish()
    }
}
