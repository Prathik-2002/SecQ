package com.secq.app.ui

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.GridLayout
import com.google.android.material.button.MaterialButton
import com.secq.app.R

/** A phone-style 0-9 keypad with backspace and OK keys, like the system lock screen. */
class PinPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GridLayout(context, attrs) {

    var onDigit: ((Char) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var onOk: (() -> Unit)? = null

    init {
        columnCount = 3
        rowCount = 4
        useDefaultMargins = false
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", KEY_BACK, "0", KEY_OK)
        keys.forEach { addView(makeKey(it)) }
    }

    private fun makeKey(key: String): MaterialButton {
        val button = MaterialButton(context, null, com.google.android.material.R.attr.materialIconButtonStyle)
        val size = resources.getDimensionPixelSize(R.dimen.pin_key_size)
        val mh = resources.getDimensionPixelSize(R.dimen.pin_key_margin_h)
        val mv = resources.getDimensionPixelSize(R.dimen.pin_key_margin_v)
        button.layoutParams = LayoutParams().apply {
            width = size
            height = size
            setMargins(mh, mv, mh, mv)
            setGravity(Gravity.CENTER)
        }
        button.insetTop = 0
        button.insetBottom = 0
        button.cornerRadius = size / 2
        button.setPadding(0, 0, 0, 0)
        button.gravity = Gravity.CENTER
        when (key) {
            KEY_BACK -> {
                button.setIconResource(R.drawable.ic_backspace)
                button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                button.iconPadding = 0
                button.contentDescription = context.getString(R.string.key_backspace)
                button.setOnClickListener { haptic(it); onBackspace?.invoke() }
                button.setOnLongClickListener { repeat(MAX_KEYS) { onBackspace?.invoke() }; true }
            }
            KEY_OK -> {
                button.setIconResource(R.drawable.ic_check)
                button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                button.iconPadding = 0
                button.contentDescription = context.getString(R.string.key_ok)
                button.setOnClickListener { haptic(it); onOk?.invoke() }
            }
            else -> {
                button.text = key
                button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                button.contentDescription = key
                button.setOnClickListener { haptic(it); onDigit?.invoke(key[0]) }
            }
        }
        button.tag = "key_$key"
        return button
    }

    private fun haptic(v: android.view.View) = v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

    companion object {
        const val KEY_BACK = "back"
        const val KEY_OK = "ok"
        private const val MAX_KEYS = 32
    }
}
