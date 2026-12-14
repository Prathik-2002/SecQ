package com.secq.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.google.android.material.color.MaterialColors
import kotlin.math.hypot
import kotlin.math.min

/** A 3x3 pattern pad. Dots are numbered 0..8, left to right and top to bottom. */
class PatternLockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onPatternComplete: ((List<Int>) -> Unit)? = null

    /** When false, nothing shows where the finger went (like "Make pattern visible" off). */
    var showTrail: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var vibrateOnTouch: Boolean = true

    private val selected = mutableListOf<Int>()
    private var fingerX = -1f
    private var fingerY = -1f
    private var error = false

    private val density = resources.displayMetrics.density
    private val normalColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline)
    private val activeColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
    private val errorColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError)

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6 * density
        strokeCap = Paint.Cap.ROUND
    }

    private val cell get() = min(width, height) / 3f
    private val left get() = (width - cell * 3) / 2
    private val top get() = (height - cell * 3) / 2

    private fun centerX(i: Int) = left + cell * (i % 3) + cell / 2
    private fun centerY(i: Int) = top + cell * (i / 3) + cell / 2

    fun clear() {
        selected.clear()
        error = false
        invalidate()
    }

    fun showError() {
        error = true
        invalidate()
        postDelayed({ clear() }, 700)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val size = min(w, resources.getDimensionPixelSize(com.secq.app.R.dimen.pattern_size))
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        if (!showTrail) {
            dotPaint.color = normalColor
            for (i in 0 until 9) canvas.drawCircle(centerX(i), centerY(i), 8 * density, dotPaint)
            return
        }
        val color = if (error) errorColor else activeColor
        linePaint.color = color
        for (k in 1 until selected.size) {
            val a = selected[k - 1]
            val b = selected[k]
            canvas.drawLine(centerX(a), centerY(a), centerX(b), centerY(b), linePaint)
        }
        if (selected.isNotEmpty() && fingerX >= 0 && !error) {
            val last = selected.last()
            canvas.drawLine(centerX(last), centerY(last), fingerX, fingerY, linePaint)
        }
        for (i in 0 until 9) {
            val isOn = i in selected
            dotPaint.color = if (isOn) color else normalColor
            canvas.drawCircle(centerX(i), centerY(i), (if (isOn) 12 else 8) * density, dotPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                clear()
                parent?.requestDisallowInterceptTouchEvent(true)
                track(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> track(event.x, event.y)
            MotionEvent.ACTION_UP -> {
                fingerX = -1f
                invalidate()
                if (selected.isNotEmpty()) onPatternComplete?.invoke(selected.toList())
            }
            MotionEvent.ACTION_CANCEL -> clear()
        }
        return true
    }

    private fun track(x: Float, y: Float) {
        fingerX = x
        fingerY = y
        val hitRadius = cell * 0.35f
        for (i in 0 until 9) {
            if (i !in selected && hypot(x - centerX(i), y - centerY(i)) < hitRadius) {
                // Passing straight over a middle dot selects it too, like the system pattern pad.
                selected.lastOrNull()?.let { last ->
                    val mid = middleDot(last, i)
                    if (mid != null && mid !in selected) selected += mid
                }
                selected += i
                if (vibrateOnTouch) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                break
            }
        }
        invalidate()
    }

    private fun middleDot(a: Int, b: Int): Int? {
        val r = (a / 3 + b / 3)
        val c = (a % 3 + b % 3)
        return if (r % 2 == 0 && c % 2 == 0) (r / 2) * 3 + c / 2 else null
    }
}
