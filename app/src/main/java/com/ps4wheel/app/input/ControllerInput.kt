package com.ps4wheel.app.input

/** Bit values for buttons match ChiakiControllerButton; bits above 15 are handled by the app. */
object Pad {
    const val CROSS = 1 shl 0
    const val CIRCLE = 1 shl 1
    const val SQUARE = 1 shl 2
    const val TRIANGLE = 1 shl 3
    const val DPAD_LEFT = 1 shl 4
    const val DPAD_RIGHT = 1 shl 5
    const val DPAD_UP = 1 shl 6
    const val DPAD_DOWN = 1 shl 7
    const val R1 = 1 shl 9
    const val OPTIONS = 1 shl 12
    const val PS = 1 shl 15
    const val L2 = 1 shl 16
    const val R2 = 1 shl 17
    const val WALK = 1 shl 18
    const val BUTTON_MASK = 0xFFFF
}

data class ControllerFrame(val buttons: Int, val l2: Int, val r2: Int, val leftX: Int, val leftY: Int)

/**
 * Combines touch, volume keys and steering into one controller state.
 * Touch and keys are tracked apart so releasing one does not release the other.
 */
class ControllerInput {
    private var touch = 0
    private var keys = 0
    var steering = 0

    fun setTouch(control: Int, down: Boolean) {
        touch = if (down) touch or control else touch and control.inv()
    }

    fun setKey(control: Int, down: Boolean) {
        keys = if (down) keys or control else keys and control.inv()
    }

    fun releaseButtons() {
        touch = 0
        keys = 0
    }

    fun frame(): ControllerFrame {
        val held = touch or keys
        return ControllerFrame(
            buttons = held and Pad.BUTTON_MASK,
            l2 = if (held and Pad.L2 != 0) 255 else 0,
            r2 = if (held and Pad.R2 != 0) 255 else 0,
            leftX = steering,
            leftY = if (held and Pad.WALK != 0) -32768 else 0,
        )
    }
}
