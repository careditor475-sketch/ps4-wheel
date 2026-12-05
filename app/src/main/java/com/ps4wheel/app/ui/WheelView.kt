package com.ps4wheel.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Draws a steering wheel turned to the current angle. */
class WheelView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(230, 237, 243)
    }
    private val mark = Paint(rim).apply { color = Color.rgb(255, 59, 48) }
    private val hub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 229, 255) }

    var angle = 0f
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.42f
        if (radius <= 0f) return
        rim.strokeWidth = radius * 0.14f
        mark.strokeWidth = rim.strokeWidth
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawCircle(cx, cy, radius, rim)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, rim)
        canvas.drawLine(cx, cy, cx, cy + radius, rim)
        canvas.drawLine(cx, cy - radius * 1.08f, cx, cy - radius * 0.92f, mark)
        canvas.drawCircle(cx, cy, radius * 0.22f, hub)
        canvas.restore()
    }
}
