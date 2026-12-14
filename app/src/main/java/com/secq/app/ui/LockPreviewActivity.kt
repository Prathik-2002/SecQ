package com.secq.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.color.MaterialColors
import com.secq.app.R
import com.secq.app.data.LockType
import com.secq.app.data.SecurePrefs
import com.secq.app.databinding.ActivityLockBinding
import com.secq.app.security.AppAuth

/**
 * Shows the lock screen with the current look so the owner can try it. Nothing typed here is
 * checked or stored: entering anything just clears it again.
 */
class LockPreviewActivity : AppCompatActivity(), AppAuth.SecQScreen {

    private lateinit var binding: ActivityLockBinding
    private lateinit var input: CredentialInput

    override fun onCreate(savedInstanceState: Bundle?) {
        val appearance = Theming.applyLockTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        secureWindow()
        setContentView(binding.root)
        input = CredentialInput(binding.credential) { input.reset() }
        Theming.styleLockScreen(this, binding, input, appearance)

        val type = SecurePrefs(this).lockType ?: LockType.PIN
        input.show(type)
        binding.appIcon.setImageResource(R.mipmap.ic_launcher)
        binding.appName.text = getString(R.string.app_name)
        binding.prompt.setText(
            when (type) {
                LockType.PIN -> R.string.enter_pin
                LockType.PASSWORD -> R.string.enter_password
                LockType.PATTERN -> R.string.draw_pattern
            }
        )
        binding.error.setText(R.string.preview_hint)
        binding.error.setTextColor(MaterialColors.getColor(binding.error, com.google.android.material.R.attr.colorOnSurfaceVariant))
    }

    override fun onStart() {
        super.onStart()
        if (!AppAuth.isUnlocked) finish()
    }
}
