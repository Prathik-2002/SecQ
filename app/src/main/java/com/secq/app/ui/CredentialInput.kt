package com.secq.app.ui

import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import com.secq.app.data.Appearance
import com.secq.app.data.LockType
import com.secq.app.databinding.ViewCredentialInputBinding
import com.secq.app.security.CredentialRules
import com.secq.app.security.CredentialRules.MAX_PIN_LENGTH

/**
 * Drives the shared credential entry area (PIN keypad, password field or pattern pad) used by
 * both the lock screen and setup, and hands the finished secret to [onSubmit].
 */
class CredentialInput(
    private val binding: ViewCredentialInputBinding,
    private val onSubmit: (String) -> Unit,
) {
    private val pin = StringBuilder()
    var type: LockType = LockType.PIN
        private set

    init {
        // Keep the keyboard from learning or suggesting what is typed as the password.
        binding.passwordField.imeOptions =
            binding.passwordField.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        binding.pinPad.onDigit = { d ->
            if (pin.length < MAX_PIN_LENGTH) pin.append(d)
            binding.pinDots.count = pin.length
        }
        binding.pinPad.onBackspace = {
            if (pin.isNotEmpty()) pin.deleteCharAt(pin.length - 1)
            binding.pinDots.count = pin.length
        }
        binding.pinPad.onOk = { if (pin.isNotEmpty()) onSubmit(pin.toString()) }

        binding.passwordField.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_DONE || isEnter) {
                submitPassword()
                true
            } else {
                false
            }
        }
        binding.passwordSubmit.setOnClickListener { submitPassword() }

        binding.patternView.onPatternComplete = { dots -> onSubmit(CredentialRules.encodePattern(dots)) }
    }

    /**
     * Applies keypad style and touch settings. A hidden pattern trail only applies on the lock
     * screen: while setting a new pattern the owner needs to see it.
     */
    fun applyAppearance(appearance: Appearance, onLockScreen: Boolean) {
        binding.pinPad.setStyle(appearance.keyStyle, appearance.hideKeyAnimation)
        binding.pinPad.vibrateOnTouch = appearance.vibrateOnTouch
        binding.patternView.vibrateOnTouch = appearance.vibrateOnTouch
        binding.patternView.showTrail = !onLockScreen || appearance.showPatternTrail
    }

    fun show(type: LockType) {
        this.type = type
        binding.pinGroup.isVisible = type == LockType.PIN
        binding.passwordGroup.isVisible = type == LockType.PASSWORD
        binding.patternView.isVisible = type == LockType.PATTERN
        reset()
        if (type == LockType.PASSWORD) binding.passwordField.requestFocus()
    }

    fun reset() {
        pin.clear()
        binding.pinDots.count = 0
        binding.passwordField.text = null
        binding.patternView.clear()
    }

    /** Shakes and clears the input after a wrong or rejected entry. */
    fun showError() {
        if (type == LockType.PATTERN) binding.patternView.showError() else reset()
        shake(binding.root)
    }

    fun setEnabled(enabled: Boolean) {
        binding.pinPad.isEnabled = enabled
        for (i in 0 until binding.pinPad.childCount) binding.pinPad.getChildAt(i).isEnabled = enabled
        binding.passwordField.isEnabled = enabled
        binding.passwordSubmit.isEnabled = enabled
        binding.patternView.isEnabled = enabled
    }

    private fun submitPassword() {
        val text = binding.passwordField.text?.toString().orEmpty()
        if (text.isNotEmpty()) onSubmit(text)
    }

    private fun shake(view: View) {
        view.animate().cancel()
        view.translationX = 0f
        val d = 12 * view.resources.displayMetrics.density
        view.animate().translationX(d).setDuration(50).withEndAction {
            view.animate().translationX(-d).setDuration(50).withEndAction {
                view.animate().translationX(d / 2).setDuration(50).withEndAction {
                    view.animate().translationX(0f).setDuration(50).start()
                }.start()
            }.start()
        }.start()
    }
}
