package com.ps4wheel.app.net

/** Declarations for cpp/wheel_jni.c. Use [RemotePlayClient] instead of calling these directly. */
object ChiakiNative {
    init {
        System.loadLibrary("ps4wheel")
    }

    external fun nativeInit(): Int
    external fun nativeLog(): String
    external fun nativeRegister(host: String, accountId: ByteArray, pin: Int): ByteArray?
    external fun nativeWakeup(host: String, registKey: ByteArray): Int
    external fun nativeCreateSession(host: String, registKey: ByteArray, rpKey: ByteArray, accountId: ByteArray): Long
    external fun nativeStart(handle: Long): Int
    external fun nativeState(handle: Long): Int
    external fun nativeMessage(handle: Long): String
    external fun nativeSetController(handle: Long, buttons: Int, l2: Int, r2: Int, leftX: Int, leftY: Int)
    external fun nativeSetLoginPin(handle: Long, pin: String)
    external fun nativeStopAndFree(handle: Long)
}
