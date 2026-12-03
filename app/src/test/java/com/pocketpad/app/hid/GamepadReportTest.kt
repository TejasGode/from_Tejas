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

        assertEquals(9, report.size)
        assertEquals(8, report[2].toInt() and 0x0F)
        assertEquals(128, report[3].toInt() and 0xFF)
        assertEquals(128, report[4].toInt() and 0xFF)
        assertEquals(128, report[5].toInt() and 0xFF)
        assertEquals(128, report[6].toInt() and 0xFF)
        assertEquals(0x8000, unsigned16(report, 7))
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
    fun stickAxesReachBothEndpointsAndNeutralCenter() {
        val state = GamepadState().apply {
            leftX = 0
            leftY = 0
            rightX = 255
            rightY = 255
        }

        val extremes = GamepadReport.encode(state)
        assertEquals(0, extremes[3].toInt() and 0xFF)
        assertEquals(255, extremes[4].toInt() and 0xFF)
        assertEquals(255, extremes[5].toInt() and 0xFF)
        assertEquals(0, extremes[6].toInt() and 0xFF)

        state.leftX = 128
        state.leftY = 128
        state.rightX = 128
        state.rightY = 128
        val centered = GamepadReport.encode(state)
        listOf(3, 4, 5, 6).forEach {
            assertEquals(128, centered[it].toInt() and 0xFF)
        }
    }

    @Test
    fun triggersUseCenteredCombinedZAxis() {
        val state = GamepadState()
        assertEquals(0x8000, unsigned16(GamepadReport.encode(state), 7))

        state.leftTrigger = 64
        state.rightTrigger = 0
        assertEquals(0xC000, unsigned16(GamepadReport.encode(state), 7))

        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0x4000, unsigned16(GamepadReport.encode(state), 7))

        state.leftTrigger = 255
        state.rightTrigger = 0
        assertEquals(0xFFFF, unsigned16(GamepadReport.encode(state), 7))

        state.leftTrigger = 0
        state.rightTrigger = 255
        assertEquals(0, unsigned16(GamepadReport.encode(state), 7))

        state.leftTrigger = 255
        state.rightTrigger = 255
        assertEquals(0x8000, unsigned16(GamepadReport.encode(state), 7))
    }

    @Test
    fun getReportPayloadHonorsWindowsRequestedBufferSize() {
        val encoded = GamepadReport.encode(GamepadState().apply {
            buttons[0] = true
            leftX = 0
        })

        val normal = GamepadReport.prepareGetReport(encoded, 0)
        assertEquals(9, normal.size)
        assertTrue(normal.contentEquals(encoded))

        val padded = GamepadReport.prepareGetReport(encoded, 32)
        assertEquals(32, padded.size)
        for (index in encoded.indices) {
            assertEquals(encoded[index], padded[index])
        }
        for (index in encoded.size until padded.size) {
            assertEquals(0, padded[index].toInt())
        }
    }

    @Test
    fun getReportRejectsOversizedHostBufferRequests() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.prepareGetReport(GamepadReport.encode(GamepadState()), 4097)
        }
    }

    @Test
    fun tooSmallOutputBufferIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.encode(GamepadState(), ByteArray(8))
        }
    }

    @Test
    fun descriptorContainsWindowsGamepadAxisUsages() {
        val descriptor = HidDescriptor.GAMEPAD.map { it.toInt() and 0xFF }
        val pairs = descriptor.windowed(2)
        assertTrue(descriptor.size > 80)
        listOf(0x30, 0x31, 0x33, 0x34, 0x32).forEach { usage ->
            assertTrue(pairs.any { it == listOf(0x09, usage) })
        }
    }

    private fun List<Int>.windowed(size: Int): List<List<Int>> =
        (0..this.size - size).map { subList(it, it + size) }
}
