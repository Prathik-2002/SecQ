package com.secq.app.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.GridLayout
import com.google.android.material.button.MaterialButton
import com.secq.app.R
import com.secq.app.data.KeyStyle

/** A phone-style 0-9 keypad with backspace and OK keys, like the system lock screen. */
class PinPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GridLayout(context, attrs) {

    var onDigit: ((Char) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var onOk: (() -> Unit)? = null

    var keyStyle: KeyStyle = KeyStyle.PLAIN
        private set

    /** When set, keys show no press highlight, so someone watching can't follow the taps. */
    var hidePressAnimation: Boolean = false
        private set

    var vibrateOnTouch: Boolean = true

    init {
        columnCount = 3
        rowCount = 4
        useDefaultMargins = false
        buildKeys()
    }

    /** Changes how the keys look. Rebuilds them, keeping the enabled state. */
    fun setStyle(style: KeyStyle, hidePressAnimation: Boolean) {
        if (style == keyStyle && hidePressAnimation == this.hidePressAnimation) return
        keyStyle = style
        this.hidePressAnimation = hidePressAnimation
        val enabled = childCount == 0 || getChildAt(0).isEnabled
        removeAllViews()
        buildKeys()
        for (i in 0 until childCount) getChildAt(i).isEnabled = enabled
    }

    private fun buildKeys() {
        KEYS.forEach { addView(makeKey(it)) }
    }

    private fun makeKey(key: String): MaterialButton {
        val isDigit = key != KEY_BACK && key != KEY_OK
        // Only digits get a circle, like the system keypad; delete and enter stay plain.
        val styleAttr = when (if (isDigit) keyStyle else KeyStyle.PLAIN) {
            KeyStyle.PLAIN -> com.google.android.material.R.attr.materialIconButtonStyle
            KeyStyle.OUTLINED -> com.google.android.material.R.attr.materialIconButtonOutlinedStyle
            KeyStyle.FILLED -> com.google.android.material.R.attr.materialIconButtonFilledTonalStyle
        }
        val button = MaterialButton(context, null, styleAttr)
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
        if (hidePressAnimation) {
            button.rippleColor = ColorStateList.valueOf(Color.TRANSPARENT)
            button.stateListAnimator = null
        }
        button.tag = "key_$key"
        return button
    }

    private fun haptic(v: android.view.View) {
        if (vibrateOnTouch) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    companion object {
        const val KEY_BACK = "back"
        const val KEY_OK = "ok"
        private const val MAX_KEYS = 32
        private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", KEY_BACK, "0", KEY_OK)
    }
}
