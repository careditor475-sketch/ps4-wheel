package com.ps4wheel.app.input

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/** Reads the game rotation vector (gyro + accelerometer, no magnetometer). */
class SteeringSensor(
    private val sensorManager: SensorManager,
    private val onAngle: (degrees: Float) -> Unit,
) : SensorEventListener {
    private val sensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val matrix = FloatArray(9)
    private var raw: Float? = null
    private var center: Float? = null
    private var smoothed = 0f

    val available: Boolean get() = sensor != null

    /** The saved zero point, or null if none has been chosen yet. */
    var centerOffset: Float?
        get() = center
        set(value) { center = value }

    fun start() {
        sensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        smoothed = 0f
    }

    /** Makes the current position 0 degrees. Returns false if there is no usable reading. */
    fun calibrate(): Boolean {
        center = raw ?: return false
        smoothed = 0f
        onAngle(0f)
        return true
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val angle = SteeringMath.rawAngle(matrix) ?: return // keep the last value while flat
        raw = angle
        val zero = center ?: SteeringMath.defaultCenter(angle).also { center = it }
        val target = SteeringMath.wrap(angle - zero)
        // Light low-pass filter: removes hand tremor at about one sample of delay.
        smoothed = SteeringMath.wrap(smoothed + SMOOTHING * SteeringMath.wrap(target - smoothed))
        onAngle(smoothed)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SMOOTHING = 0.6f
    }
}
