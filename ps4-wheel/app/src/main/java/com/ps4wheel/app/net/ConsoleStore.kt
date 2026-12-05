package com.ps4wheel.app.net

import android.content.Context
import android.util.Base64

/** Keys returned by the PS4 during pairing. */
class Pairing(val registKey: ByteArray, val rpKey: ByteArray, val nickname: String)

/** Settings and pairing keys, kept in app-private storage (backup is disabled in the manifest). */
class ConsoleStore(context: Context) {
    private val prefs = context.getSharedPreferences("wheel", Context.MODE_PRIVATE)

    var host: String
        get() = prefs.getString("host", "").orEmpty()
        set(value) = prefs.edit().putString("host", value).apply()

    var accountId: String
        get() = prefs.getString("accountId", "").orEmpty()
        set(value) = prefs.edit().putString("accountId", value).apply()

    var maxAngle: Int
        get() = prefs.getInt("maxAngle", 45)
        set(value) = prefs.edit().putInt("maxAngle", value).apply()

    var deadzone: Float
        get() = prefs.getFloat("deadzone", 1f)
        set(value) = prefs.edit().putFloat("deadzone", value).apply()

    var center: Float?
        get() = if (prefs.contains("center")) prefs.getFloat("center", 0f) else null
        set(value) {
            if (value != null) prefs.edit().putFloat("center", value).apply()
        }

    var pairing: Pairing?
        get() {
            val registKey = bytes("registKey") ?: return null
            val rpKey = bytes("rpKey") ?: return null
            return Pairing(registKey, rpKey, prefs.getString("nickname", "PS4").orEmpty())
        }
        set(value) {
            val editor = prefs.edit()
            if (value == null) {
                editor.remove("registKey").remove("rpKey").remove("nickname")
            } else {
                editor.putString("registKey", Base64.encodeToString(value.registKey, Base64.NO_WRAP))
                    .putString("rpKey", Base64.encodeToString(value.rpKey, Base64.NO_WRAP))
                    .putString("nickname", value.nickname)
            }
            editor.apply()
        }

    private fun bytes(key: String): ByteArray? =
        prefs.getString(key, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
}
