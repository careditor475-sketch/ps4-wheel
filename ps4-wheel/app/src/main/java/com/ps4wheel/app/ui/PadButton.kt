package com.ps4wheel.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.TextView

/**
 * A hold-to-press button. Android delivers each finger to the view it landed on, so any number
 * of these can be held at once. The press lasts until the finger lifts, even if it slides off.
 */
class PadButton(context: Context, attrs: AttributeSet?) : TextView(context, attrs) {
    var onHold: ((down: Boolean) -> Unit)? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                hold(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> hold(false)
        }
        return true
    }

    private fun hold(down: Boolean) {
        isPressed = down
        onHold?.invoke(down)
    }
}
