package com.ps4wheel.app.input

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure steering calculations, kept free of Android types so they can be unit tested. */
object SteeringMath {
    /** Below this the screen is close to flat on a table and the wheel angle is undefined. */
    private const val MIN_IN_PLANE_GRAVITY = 0.25f

    /**
     * Angle of "world up" within the screen plane, in degrees, from a row-major 3x3 rotation
     * matrix (device to world). Turning the wheel clockwise, as the driver sees it, increases it.
     *
     * The third matrix row is the world up axis in device coordinates. Using it directly avoids
     * the gimbal lock that Euler angles hit when the phone stands upright, and it does not matter
     * how far the wheel is leaned towards or away from the driver.
     */
    fun rawAngle(matrix: FloatArray): Float? {
        val x = matrix[6]
        val y = matrix[7]
        if (hypot(x, y) < MIN_IN_PLANE_GRAVITY) return null
        return Math.toDegrees(atan2(y, x).toDouble()).toFloat()
    }

    /** Wraps an angle difference into [-180, 180). */
    fun wrap(degrees: Float): Float {
        var d = (degrees + 180f) % 360f
        if (d < 0f) d += 360f
        return d - 180f
    }

    /** Zero point to use before the first calibration: 0 or 180 depending on which way up. */
    fun defaultCenter(raw: Float): Float = if (abs(raw) <= 90f) 0f else 180f

    /** Maps a steering angle (right positive) to the left stick X axis, -32768..32767. */
    fun toStick(angle: Float, maxAngle: Float, deadzone: Float): Int {
        val magnitude = abs(angle)
        if (magnitude <= deadzone || maxAngle <= deadzone) return 0
        val t = min((magnitude - deadzone) / (maxAngle - deadzone), 1f)
        return if (angle > 0f) (t * 32767f).roundToInt() else -(t * 32768f).roundToInt()
    }
}
