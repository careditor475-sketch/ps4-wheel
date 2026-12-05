package com.ps4wheel.app.net

import com.ps4wheel.app.input.ControllerFrame
import java.util.concurrent.Executors

/** Values match the enum in wheel_jni.c. */
enum class SessionState { IDLE, CONNECTING, CONNECTED, NEEDS_PIN, QUIT }

data class SessionStatus(val state: SessionState, val message: String)

/**
 * Owns the native session. Blocking calls run on one background thread; a handle is always
 * removed under [lock] before it is freed, so no other call can use it afterwards.
 */
object RemotePlayClient {
    private val worker = Executors.newSingleThreadExecutor()
    private val lock = Any()
    private var handle = 0L
    private var generation = 0
    private var pending = false
    private var failure = ""

    init {
        ChiakiNative.nativeInit()
    }

    fun connect(host: String, accountId: ByteArray, pairing: Pairing) {
        val mine: Int
        synchronized(lock) {
            releaseLocked()
            mine = generation
            pending = true
        }
        worker.execute {
            // resolves the host name, so it stays off the main thread
            val created = ChiakiNative.nativeCreateSession(host, pairing.registKey, pairing.rpKey, accountId)
            synchronized(lock) {
                if (mine != generation) {
                    if (created != 0L) ChiakiNative.nativeStopAndFree(created)
                } else {
                    pending = false
                    if (created == 0L) {
                        failure = "Could not create session. Check the IP address."
                    } else {
                        handle = created
                        ChiakiNative.nativeStart(created)
                    }
                }
            }
        }
    }

    fun disconnect() {
        synchronized(lock) { releaseLocked() }
    }

    private fun releaseLocked() {
        generation++
        pending = false
        failure = ""
        val old = handle
        handle = 0L
        if (old != 0L) worker.execute { ChiakiNative.nativeStopAndFree(old) }
    }

    fun status(): SessionStatus = synchronized(lock) {
        when {
            handle != 0L -> SessionStatus(
                SessionState.values()[ChiakiNative.nativeState(handle)],
                ChiakiNative.nativeMessage(handle),
            )
            pending -> SessionStatus(SessionState.CONNECTING, "Connecting")
            failure.isNotEmpty() -> SessionStatus(SessionState.QUIT, failure)
            else -> SessionStatus(SessionState.IDLE, "Not connected")
        }
    }

    fun send(frame: ControllerFrame) {
        synchronized(lock) {
            if (handle != 0L) {
                ChiakiNative.nativeSetController(handle, frame.buttons, frame.l2, frame.r2, frame.leftX, frame.leftY)
            }
        }
    }

    fun setLoginPin(pin: String) {
        synchronized(lock) {
            if (handle != 0L) ChiakiNative.nativeSetLoginPin(handle, pin)
        }
    }

    /** [done] is called on the background thread, with null if pairing failed. */
    fun register(host: String, accountId: ByteArray, pin: Int, done: (Pairing?) -> Unit) {
        worker.execute {
            val data = ChiakiNative.nativeRegister(host, accountId, pin)
            done(data?.let {
                val name = it.copyOfRange(38, 70).takeWhile { b -> b != 0.toByte() }.toByteArray()
                Pairing(it.copyOfRange(0, 16), it.copyOfRange(16, 32), String(name))
            })
        }
    }

    fun wake(host: String, pairing: Pairing) {
        worker.execute { ChiakiNative.nativeWakeup(host, pairing.registKey) }
    }

    fun log(): String = ChiakiNative.nativeLog()
}
