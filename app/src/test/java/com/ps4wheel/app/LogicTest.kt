package com.ps4wheel.app

import com.ps4wheel.app.input.ControllerInput
import com.ps4wheel.app.input.Pad
import com.ps4wheel.app.input.SteeringMath
import com.ps4wheel.app.net.AccountId
import com.ps4wheel.app.net.Discovery
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class LogicTest {
    /**
     * Device-to-world matrix for a landscape phone (top edge to the driver's left), turned
     * clockwise by [turn] degrees and leaned back by [lean] degrees. World: x right, y forward, z up.
     */
    private fun matrix(turn: Double, lean: Double): FloatArray {
        val t = Math.toRadians(turn)
        val l = Math.toRadians(lean)
        // screen axes in world coordinates before turning: right, up, towards the driver
        val right = doubleArrayOf(1.0, 0.0, 0.0)
        val up = doubleArrayOf(0.0, sin(l), cos(l))
        val out = doubleArrayOf(0.0, -cos(l), sin(l))
        // device +x is the screen's up and +y the screen's left, then rotate clockwise
        val x = DoubleArray(3) { up[it] * cos(t) + right[it] * sin(t) }
        val y = DoubleArray(3) { -right[it] * cos(t) + up[it] * sin(t) }
        return FloatArray(9) { i -> listOf(x, y, out)[i % 3][i / 3].toFloat() }
    }

    @Test
    fun angleFollowsTheWheelAtAnyLean() {
        for (lean in listOf(0.0, 20.0, 45.0, -30.0)) {
            for (turn in listOf(-90.0, -45.0, -3.0, 0.0, 3.0, 45.0, 90.0)) {
                val raw = SteeringMath.rawAngle(matrix(turn, lean))
                assertEquals("turn $turn lean $lean", turn.toFloat(), raw!!, 0.01f)
            }
        }
    }

    @Test
    fun flatPhoneHasNoAngle() {
        assertNull(SteeringMath.rawAngle(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)))
    }

    @Test
    fun wrapAndCenter() {
        assertEquals(-20f, SteeringMath.wrap(340f), 0.001f)
        assertEquals(20f, SteeringMath.wrap(-340f), 0.001f)
        assertEquals(0f, SteeringMath.defaultCenter(12f), 0f)
        assertEquals(180f, SteeringMath.defaultCenter(-170f), 0f)
    }

    @Test
    fun stickMapping() {
        assertEquals(0, SteeringMath.toStick(0.9f, 45f, 1f))
        assertEquals(32767, SteeringMath.toStick(45f, 45f, 1f))
        assertEquals(-32768, SteeringMath.toStick(-80f, 45f, 1f))
        assertEquals(16384, SteeringMath.toStick(23f, 45f, 1f))
    }

    @Test
    fun touchAndKeyDoNotCancelEachOther() {
        val input = ControllerInput()
        input.setKey(Pad.R1, true)
        input.setTouch(Pad.R1, true)
        input.setTouch(Pad.R1, false)
        assertEquals(Pad.R1, input.frame().buttons)
        input.setTouch(Pad.L2, true)
        input.setTouch(Pad.R2, true)
        input.setTouch(Pad.WALK, true)
        val frame = input.frame()
        assertEquals(255, frame.l2)
        assertEquals(255, frame.r2)
        assertEquals(-32768, frame.leftY)
        assertEquals(Pad.R1, frame.buttons)
        input.releaseButtons()
        assertEquals(0, input.frame().buttons)
    }

    @Test
    fun accountIdForms() {
        val bytes = byteArrayOf(0x08, 0x07, 0x06, 0x05, 0x04, 0x03, 0x02, 0x01)
        assertArrayEquals(bytes, AccountId.parse("CAcGBQQDAgE="))
        assertArrayEquals(bytes, AccountId.parse("72623859790382856")) // 0x0102030405060708
        assertNull(AccountId.parse("my_online_id"))
        assertNull(AccountId.parse("AAAA"))
    }

    @Test
    fun discoveryResponse() {
        val console = Discovery.parse(
            "192.168.1.9",
            "HTTP/1.1 620 Server Standby\nhost-id:AABB\nhost-type:PS4\nhost-name:Living Room\n\u0000",
        )
        assertNotNull(console)
        assertEquals("Living Room", console!!.name)
        assertEquals(true, console.standby)
        assertNull(Discovery.parse("1.2.3.4", "HTTP/1.1 200 Ok\nhost-type:PS5\n"))
        assertNull(Discovery.parse("1.2.3.4", "garbage"))
    }
}
