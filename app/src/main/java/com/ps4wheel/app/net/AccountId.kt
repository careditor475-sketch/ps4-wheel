package com.ps4wheel.app.net

import java.util.Base64

/** The PSN Account ID is 8 bytes. It is shared as Base64, or as the decimal number. */
object AccountId {
    const val SIZE = 8

    fun parse(text: String): ByteArray? {
        val input = text.trim()
        if (input.isEmpty()) return null
        if (input.length > 12 && input.all { it in '0'..'9' }) {
            val number = input.toULongOrNull() ?: return null
            return ByteArray(SIZE) { i -> (number shr (8 * i)).toByte() } // little endian
        }
        return try {
            Base64.getDecoder().decode(input).takeIf { it.size == SIZE }
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
