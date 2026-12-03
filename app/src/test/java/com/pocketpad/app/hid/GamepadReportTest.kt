package com.pocketpad.app.hid

import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadReportTest {

    private fun unsigned16(report: ByteArray, offset: Int): Int =
        (report[offset].toInt() and 0xFF) or
            ((report[offset + 1].toInt() and 0xFF) shl 8)

    @Test
    fun neutralReportHasExpectedLengthAndCenteredAxes() {
        val report = GamepadReport.encode(GamepadState())

        assertEquals(13, report.size)
        assertEquals(8, report[2].toInt() and 0x0F)
        listOf(3, 5, 7, 9, 11).forEach {
            assertEquals(0x8000, unsigned16(report, it))
        }
    }

    @Test
    fun buttonsAndHatUseExpectedReportBytes() {
        val state = GamepadState().apply {
            buttons[0] = true
            buttons[7] = true
            buttons[8] = true
            buttons[10] = true
            hat = 3
        }

        val report = GamepadReport.encode(state)

        assertEquals(0x81, report[0].toInt() and 0xFF)
        assertEquals(0x05, report[1].toInt() and 0xFF)
        assertEquals(3, report[2].toInt() and 0x0F)
    }

    @Test
    fun stickAxesReachBothEndpointsAndNeutralCentre() {
        val state = GamepadState().apply {
            leftX = 0
            leftY = 0
            rightX = 255
            rightY = 255
        }

        val extremes = GamepadReport.encode(state)
        assertEquals(0, unsigned16(extremes, 3))
        assertEquals(0xFFFF, unsigned16(extremes, 5))
        assertEquals(0xFFFF, unsigned16(extremes, 7))
        assertEquals(0, unsigned16(extremes, 9))

        state.leftX = 128
        state.leftY = 128
        state.rightX = 128
        state.rightY = 128
        val centered = GamepadReport.encode(state)
        listOf(3, 5, 7, 9).forEach {
            assertEquals(0x8000, unsigned16(centered, it))
        }
    }

    @Test
    fun triggersUseMicrosoftCenteredCombinedZAxis() {
        val state = GamepadState()
        assertEquals(0x8000, unsigned16(GamepadReport.encode(state), 11))

        state.leftTrigger = 64
        state.rightTrigger = 0
        assertEquals(0xC000, unsigned16(GamepadReport.encode(state), 11))

        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0x4000, unsigned16(GamepadReport.encode(state), 11))

        state.leftTrigger = 255
        state.rightTrigger = 0
        assertEquals(0xFFFF, unsigned16(GamepadReport.encode(state), 11))

        state.leftTrigger = 0
        state.rightTrigger = 255
        assertEquals(0, unsigned16(GamepadReport.encode(state), 11))

        state.leftTrigger = 255
        state.rightTrigger = 255
        assertEquals(0x8000, unsigned16(GamepadReport.encode(state), 11))
    }

    @Test
    fun tooSmallOutputBufferIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.encode(GamepadState(), ByteArray(16))
        }
    }

    @Test
    fun descriptorContainsCanonicalWindowsGamepadAxisOrder() {
        val expected = listOf(
            0x05, 0x01,
            0x09, 0x30, 0x09, 0x31, 0x09, 0x33, 0x09, 0x34,
            0x09, 0x32
        )
        val descriptor = HidDescriptor.GAMEPAD.map { it.toInt() and 0xFF }
        assertTrue(descriptor.size > 80)
        assertTrue(descriptor.windowed(expected.size).any { it == expected })
    }

    private fun List<Int>.windowed(size: Int): List<List<Int>> =
        (0..this.size - size).map { subList(it, it + size) }
}
