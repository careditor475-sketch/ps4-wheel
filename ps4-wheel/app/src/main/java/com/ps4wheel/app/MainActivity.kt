package com.ps4wheel.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Rect
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.ps4wheel.app.input.ControllerInput
import com.ps4wheel.app.input.Pad
import com.ps4wheel.app.input.SteeringMath
import com.ps4wheel.app.input.SteeringSensor
import com.ps4wheel.app.net.AccountId
import com.ps4wheel.app.net.ConsoleStore
import com.ps4wheel.app.net.RemotePlayClient
import com.ps4wheel.app.net.SessionState
import com.ps4wheel.app.ui.PadButton
import com.ps4wheel.app.ui.WheelView
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val input = ControllerInput()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: ConsoleStore
    private lateinit var sensor: SteeringSensor
    private lateinit var wheel: WheelView
    private lateinit var angleText: TextView
    private lateinit var statusText: TextView
    private lateinit var connectButton: Button
    private var pinDialog: AlertDialog? = null
    private var lastState = SessionState.IDLE

    private val poll = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContentView(R.layout.activity_main)

        store = ConsoleStore(this)
        wheel = findViewById(R.id.wheel)
        angleText = findViewById(R.id.angle)
        statusText = findViewById(R.id.status)
        connectButton = findViewById(R.id.connect)

        sensor = SteeringSensor(getSystemService(Context.SENSOR_SERVICE) as SensorManager, ::onSteering)
        sensor.centerOffset = store.center
        if (!sensor.available) toast(getString(R.string.no_sensor))

        bindControls()

        findViewById<Button>(R.id.recenter).setOnClickListener {
            if (sensor.calibrate()) {
                store.center = sensor.centerOffset
                toast(getString(R.string.centered))
            } else {
                toast(getString(R.string.hold_upright))
            }
        }
        findViewById<Button>(R.id.settings).setOnClickListener {
            releaseAll()
            SettingsDialog(this, store).show()
        }
        connectButton.setOnClickListener { toggleConnection() }
    }

    private fun bindControls() {
        val controls = mapOf(
            R.id.pedal_brake to Pad.L2,
            R.id.pedal_gas to Pad.R2,
            R.id.btn_r1 to Pad.R1,
            R.id.btn_triangle to Pad.TRIANGLE,
            R.id.btn_circle to Pad.CIRCLE,
            R.id.btn_options to Pad.OPTIONS,
            R.id.btn_cross to Pad.CROSS,
            R.id.btn_square to Pad.SQUARE,
            R.id.btn_left to Pad.DPAD_LEFT,
            R.id.btn_up to Pad.DPAD_UP,
            R.id.btn_down to Pad.DPAD_DOWN,
            R.id.btn_right to Pad.DPAD_RIGHT,
            R.id.btn_ps to Pad.PS,
            R.id.btn_walk to Pad.WALK,
        )
        for ((id, control) in controls) {
            findViewById<PadButton>(id).onHold = { down ->
                input.setTouch(control, down)
                send()
            }
        }
    }

    private fun onSteering(angle: Float) {
        input.steering = SteeringMath.toStick(angle, store.maxAngle.toFloat(), store.deadzone)
        wheel.angle = angle
        angleText.text = getString(R.string.angle_format, angle.roundToInt())
        send()
    }

    private fun send() = RemotePlayClient.send(input.frame())

    private fun releaseAll() {
        input.releaseButtons()
        send()
    }

    private fun toggleConnection() {
        val state = RemotePlayClient.status().state
        if (state != SessionState.IDLE && state != SessionState.QUIT) {
            RemotePlayClient.disconnect()
            return
        }
        val pairing = store.pairing
        val accountId = AccountId.parse(store.accountId)
        if (pairing == null || accountId == null || store.host.isEmpty()) {
            SettingsDialog(this, store).show()
            return
        }
        RemotePlayClient.connect(store.host, accountId, pairing)
    }

    private fun refreshStatus() {
        val status = RemotePlayClient.status()
        statusText.text = status.message
        statusText.setTextColor(
            getColor(
                when (status.state) {
                    SessionState.CONNECTED -> R.color.ok
                    SessionState.CONNECTING, SessionState.NEEDS_PIN -> R.color.warn
                    else -> R.color.bad
                }
            )
        )
        val active = status.state != SessionState.IDLE && status.state != SessionState.QUIT
        connectButton.setText(if (active) R.string.disconnect else R.string.connect)
        if (status.state == SessionState.CONNECTED && lastState != SessionState.CONNECTED) send()
        if (status.state == SessionState.NEEDS_PIN && lastState != SessionState.NEEDS_PIN) {
            askLoginPin(status.message)
        }
        lastState = status.state
    }

    private fun askLoginPin(message: String) {
        pinDialog?.dismiss()
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        pinDialog = AlertDialog.Builder(this)
            .setTitle(message)
            .setView(field)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                lastState = SessionState.CONNECTING // so a second request opens the dialog again
                RemotePlayClient.setLoginPin(field.text.toString())
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> RemotePlayClient.disconnect() }
            .setCancelable(false)
            .show()
    }

    /** Volume Up is the handbrake (R1), Volume Down is Triangle. */
    private fun keyControl(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> Pad.R1
        KeyEvent.KEYCODE_VOLUME_DOWN -> Pad.TRIANGLE
        else -> null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val control = keyControl(keyCode) ?: return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) {
            input.setKey(control, true)
            send()
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val control = keyControl(keyCode) ?: return super.onKeyUp(keyCode, event)
        input.setKey(control, false)
        send()
        return true
    }

    /** An accidental edge swipe must not close the app in the middle of a drive. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        AlertDialog.Builder(this)
            .setMessage(R.string.exit_question)
            .setPositiveButton(R.string.exit) { _, _ -> finish() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        sensor.start()
        handler.post(poll)
    }

    override fun onPause() {
        sensor.stop()
        handler.removeCallbacks(poll)
        input.steering = 0
        releaseAll()
        super.onPause()
    }

    override fun onStop() {
        pinDialog?.dismiss()
        lastState = SessionState.IDLE
        RemotePlayClient.disconnect()
        super.onStop()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            releaseAll()
            return
        }
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val root = window.decorView
            root.post {
                // keep the back gesture from stealing presses on the two pedals
                val edge = (48 * resources.displayMetrics.density).toInt()
                root.systemGestureExclusionRects = listOf(
                    Rect(0, 0, edge, root.height),
                    Rect(root.width - edge, 0, root.width, root.height),
                )
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
