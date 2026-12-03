package com.pocketpad.app.hid

import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadReportTest {
    private fun word(report: ByteArray, offset: Int): Int =
        (report[offset].toInt() and 0xFF) or
            ((report[offset + 1].toInt() and 0xFF) shl 8)

    @Test
    fun neutralStateUsesNineByteWindowsGamepadReport() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(BleHidDescriptor.REPORT_LENGTH, report.size)
        assertArrayEquals(
            byteArrayOf(0, 0, 8, 128.toByte(), 128.toByte(),
                128.toByte(), 128.toByte(), 0, 128.toByte()),
            report
        )
        assertEquals(0x8000, word(report, 7))
    }

    @Test
    fun standardButtonsUseWindowsGamepadButtonOrder() {
        val state = GamepadState()
        state.buttons[Buttons.A] = true
        state.buttons[Buttons.B] = true
        state.buttons[Buttons.X] = true
        state.buttons[Buttons.Y] = true
        state.buttons[Buttons.LB] = true
        state.buttons[Buttons.RB] = true
        state.buttons[Buttons.BACK] = true
        state.buttons[Buttons.START] = true
        state.buttons[Buttons.L3] = true
        state.buttons[Buttons.R3] = true

        val report = GamepadReport.encode(state)
        assertEquals(0xFF, report[0].toInt() and 0xFF)
        assertEquals(0x03, report[1].toInt() and 0xFF)
    }

    @Test
    fun stickAxesUseXyForLeftAndRxRyForRight() {
        val state = GamepadState().apply {
            leftX = 0
            leftY = 255
            rightX = 255
            rightY = 0
        }
        val report = GamepadReport.encode(state)
        assertEquals(0, report[3].toInt() and 0xFF)       // X
        assertEquals(0, report[4].toInt() and 0xFF)       // inverted Y
        assertEquals(255, report[5].toInt() and 0xFF)     // Rx
        assertEquals(255, report[6].toInt() and 0xFF)     // inverted Ry
    }

    @Test
    fun triggerValuesCombineOnCenteredSixteenBitZAxis() {
        val state = GamepadState()
        assertEquals(0x8000, word(GamepadReport.encode(state), 7))

        state.leftTrigger = 64
        state.rightTrigger = 0
        assertEquals(0xC000, word(GamepadReport.encode(state), 7))

        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0x4000, word(GamepadReport.encode(state), 7))

        state.leftTrigger = 255
        state.rightTrigger = 0
        assertEquals(0xFFFF, word(GamepadReport.encode(state), 7))

        state.leftTrigger = 0
        state.rightTrigger = 255
        assertEquals(0x0000, word(GamepadReport.encode(state), 7))

        state.leftTrigger = 255
        state.rightTrigger = 255
        assertEquals(0x8000, word(GamepadReport.encode(state), 7))
    }

    @Test
    fun dpadNeutralAndDirectionArePreservedInHatNibble() {
        val state = GamepadState()
        assertEquals(8, GamepadReport.encode(state)[2].toInt() and 0x0F)
        for (hat in 0..7) {
            state.hat = hat
            assertEquals(hat, GamepadReport.encode(state)[2].toInt() and 0x0F)
        }
    }

    @Test
    fun outOfRangeInputsAreClampedRatherThanWrapped() {
        val state = GamepadState().apply {
            leftX = -10
            leftY = 999
            rightX = 999
            rightY = -10
            leftTrigger = -10
            rightTrigger = 999
        }
        val report = GamepadReport.encode(state)
        assertEquals(0, report[3].toInt() and 0xFF)
        assertEquals(0, report[4].toInt() and 0xFF)
        assertEquals(255, report[5].toInt() and 0xFF)
        assertEquals(255, report[6].toInt() and 0xFF)
        assertEquals(0x8000, word(report, 7))
    }

    @Test
    fun getReportResponseIsPaddedButNeverTruncated() {
        val report = GamepadReport.encode(GamepadState().apply {
            buttons[Buttons.X] = true
        })
        val padded = GamepadReport.prepareGetReport(report, 32)
        assertEquals(32, padded.size)
        assertArrayEquals(report, padded.copyOfRange(0, report.size))
        assertEquals(0, padded[31].toInt())
        assertArrayEquals(report, GamepadReport.prepareGetReport(report, 4))
    }

    @Test
    fun invalidGetReportBufferIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.prepareGetReport(GamepadReport.encode(GamepadState()), 4097)
        }
    }

    @Test
    fun shortOutputBufferIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GamepadReport.encode(GamepadState(), ByteArray(8))
        }
    }

    @Test
    fun inputReportLengthMatchesHogpDescriptor() {
        assertTrue(GamepadReport.encode(GamepadState()).size == BleHidDescriptor.REPORT_LENGTH)
    }
}
