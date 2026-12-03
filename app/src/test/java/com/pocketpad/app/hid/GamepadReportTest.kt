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

        assertEquals(17, report.size)
        assertEquals(8, report[2].toInt() and 0x0F)
        listOf(3, 5, 7, 9, 11).forEach {
            assertEquals(0x8000, unsigned16(report, it))
        }
        assertEquals(0, unsigned16(report, 13))
        assertEquals(0, unsigned16(report, 15))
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
    fun triggersPreserveIndependentValuesAndCombinedZDirection() {
        val state = GamepadState().apply {
            leftTrigger = 255
            rightTrigger = 0
        }
        var report = GamepadReport.encode(state)
        assertEquals(0xFFFF, unsigned16(report, 11))
        assertEquals(0xFFFF, unsigned16(report, 13))
        assertEquals(0, unsigned16(report, 15))

        state.leftTrigger = 0
        state.rightTrigger = 255
        report = GamepadReport.encode(state)
        assertEquals(0, unsigned16(report, 11))
        assertEquals(0, unsigned16(report, 13))
        assertEquals(0xFFFF, unsigned16(report, 15))

        state.leftTrigger = 255
        state.rightTrigger = 255
        report = GamepadReport.encode(state)
        assertEquals(0x8000, unsigned16(report, 11))
        assertEquals(0xFFFF, unsigned16(report, 13))
        assertEquals(0xFFFF, unsigned16(report, 15))
    }

    @Test
    fun tooSmallOutputBufferIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.encode(GamepadState(), ByteArray(16))
        }
    }

    @Test
    fun descriptorContainsIndependentSimulationControlAxes() {
        val descriptor = HidDescriptor.GAMEPAD.map { it.toInt() and 0xFF }
        assertTrue(descriptor.size > 80)
        // Usage Page (Simulation Controls), Usage (Brake), Usage (Accelerator).
        assertTrue(descriptor.windowed(2).any { it == listOf(0x05, 0x02) })
        assertTrue(descriptor.windowed(2).any { it == listOf(0x09, 0xC5) })
        assertTrue(descriptor.windowed(2).any { it == listOf(0x09, 0xC4) })
    }

    private fun List<Int>.windowed(size: Int): List<List<Int>> =
        (0..this.size - size).map { subList(it, it + size) }
}
