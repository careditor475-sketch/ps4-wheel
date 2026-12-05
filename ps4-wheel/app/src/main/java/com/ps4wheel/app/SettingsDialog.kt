package com.ps4wheel.app

import android.app.Activity
import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import com.ps4wheel.app.net.AccountId
import com.ps4wheel.app.net.ConsoleStore
import com.ps4wheel.app.net.Discovery
import com.ps4wheel.app.net.RemotePlayClient
import kotlin.concurrent.thread

/** Steering sliders plus PS4 search, pairing, wake and log. */
class SettingsDialog(private val activity: Activity, private val store: ConsoleStore) {
    private val view: View = LayoutInflater.from(activity).inflate(R.layout.dialog_settings, null)
    private val host: EditText = view.findViewById(R.id.host)
    private val account: EditText = view.findViewById(R.id.account_id)
    private val pin: EditText = view.findViewById(R.id.pin)
    private val result: TextView = view.findViewById(R.id.result)

    fun show() {
        host.setText(store.host)
        account.setText(store.accountId)
        store.pairing?.let { result.text = activity.getString(R.string.paired_with, it.nickname) }
        bindSliders()

        view.findViewById<Button>(R.id.find).setOnClickListener { find() }
        view.findViewById<Button>(R.id.pair).setOnClickListener { pair(it as Button) }
        view.findViewById<Button>(R.id.wake).setOnClickListener { wake() }
        view.findViewById<Button>(R.id.show_log).setOnClickListener { showLog() }

        AlertDialog.Builder(activity)
            .setTitle(R.string.settings_title)
            .setView(view)
            .setPositiveButton(R.string.done, null)
            .setOnDismissListener { save() }
            .show()
    }

    private fun save() {
        store.host = host.text.toString().trim()
        store.accountId = account.text.toString().trim()
    }

    private fun bindSliders() {
        val maxLabel: TextView = view.findViewById(R.id.max_label)
        val deadLabel: TextView = view.findViewById(R.id.dead_label)
        // slider 0..60 is 30..90 degrees
        slider(R.id.max_angle, store.maxAngle - 30) { progress, save ->
            val degrees = 30 + progress
            maxLabel.text = activity.getString(R.string.max_angle_format, degrees)
            if (save) store.maxAngle = degrees
        }
        // slider 0..10 is 0..5 degrees in half steps
        slider(R.id.deadzone, (store.deadzone * 2).toInt()) { progress, save ->
            val degrees = progress / 2f
            deadLabel.text = activity.getString(R.string.deadzone_format, degrees)
            if (save) store.deadzone = degrees
        }
    }

    private fun slider(id: Int, initial: Int, changed: (progress: Int, save: Boolean) -> Unit) {
        val bar: SeekBar = view.findViewById(id)
        bar.progress = initial
        changed(bar.progress, false)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) =
                changed(progress, fromUser)
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
    }

    private fun find() {
        result.setText(R.string.searching)
        thread {
            val consoles = try {
                Discovery.search()
            } catch (e: Exception) {
                emptyList()
            }
            activity.runOnUiThread {
                val first = consoles.firstOrNull()
                if (first == null) {
                    result.setText(R.string.none_found)
                } else {
                    host.setText(first.address)
                    val state = activity.getString(if (first.standby) R.string.resting else R.string.awake)
                    result.text = activity.getString(R.string.found_format, first.name, first.address, state)
                }
            }
        }
    }

    private fun pair(button: Button) {
        save()
        val id = AccountId.parse(store.accountId)
        val code = pin.text.toString().filter { it.isDigit() }
        when {
            store.host.isEmpty() -> result.setText(R.string.need_host)
            id == null -> result.setText(R.string.bad_account)
            code.length != 8 -> result.setText(R.string.bad_pin)
            else -> {
                button.isEnabled = false
                result.setText(R.string.pairing)
                RemotePlayClient.disconnect()
                RemotePlayClient.register(store.host, id, code.toInt()) { pairing ->
                    activity.runOnUiThread {
                        button.isEnabled = true
                        if (pairing == null) {
                            result.setText(R.string.pair_failed)
                        } else {
                            store.pairing = pairing
                            pin.setText("")
                            result.text = activity.getString(R.string.paired_with, pairing.nickname)
                        }
                    }
                }
            }
        }
    }

    private fun wake() {
        save()
        val pairing = store.pairing
        if (pairing == null || store.host.isEmpty()) {
            result.setText(R.string.pair_first)
        } else {
            RemotePlayClient.wake(store.host, pairing)
            result.setText(R.string.wake_sent)
        }
    }

    private fun showLog() {
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.log_title)
            .setMessage(RemotePlayClient.log().ifEmpty { activity.getString(R.string.log_empty) })
            .setPositiveButton(R.string.done, null)
            .show()
        dialog.findViewById<TextView>(android.R.id.message)?.apply {
            textSize = 11f
            setTextIsSelectable(true)
        }
    }
}
