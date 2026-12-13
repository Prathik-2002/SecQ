package com.secq.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors

/** Shows one filled dot per entered digit, so the PIN itself is never displayed. */
class PinDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var count: Int = 0
        set(value) {
            field = value
            contentDescription = "$value digits entered"
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@PinDotsView, com.google.android.material.R.attr.colorOnSurface)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize((240 * density).toInt(), widthMeasureSpec),
            resolveSize((24 * density).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (count == 0) return
        val radius = 6 * density
        val gap = 20 * density
        val total = gap * (count - 1)
        val startX = width / 2f - total / 2f
        for (i in 0 until count) canvas.drawCircle(startX + gap * i, height / 2f, radius, paint)
    }
}
