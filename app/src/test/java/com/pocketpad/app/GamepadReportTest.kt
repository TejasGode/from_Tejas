package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadReportTest {
    private fun word(report: ByteArray, offset: Int): Int =
        (report[offset].toInt() and 0xFF) or ((report[offset + 1].toInt() and 0xFF) shl 8)

    @Test
    fun neutralStateEncodesOriginalNineByteWireReport() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        assertEquals(0, report[0].toInt() and 0xFF)
        assertEquals(0, report[1].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, report[2].toInt() and 0x0F)
        for (offset in listOf(3, 4, 5, 6)) {
            assertEquals(128, report[offset].toInt() and 0xFF)
        }
        assertEquals(0x8000, word(report, 7))
    }

    @Test
    fun stickAxesAreEightBitAndKeepWindowsUsageOrder() {
        val state = GamepadState()
        state.leftX = 255
        state.leftY = 0
        state.rightX = 64
        state.rightY = 192
        val report = GamepadReport.encode(state)
        assertEquals(255, report[3].toInt() and 0xFF)
        assertEquals(255, report[4].toInt() and 0xFF)
        assertEquals(64, report[5].toInt() and 0xFF)
        assertEquals(64, report[6].toInt() and 0xFF)
    }

    @Test
    fun triggerCombinationUsesCenteredSixteenBitZAxis() {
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
    fun windowsStandardFaceAndStickClickButtonsUseExpectedBits() {
        val state = GamepadState()
        state.buttons[Buttons.A] = true
        state.buttons[Buttons.L3] = true
        state.buttons[Buttons.R3] = true
        state.buttons[Buttons.GUIDE] = true
        val report = GamepadReport.encode(state)
        assertEquals(0x01, report[0].toInt() and 0xFF)
        assertEquals(0x07, report[1].toInt() and 0xFF)
    }

    @Test
    fun valuesAreClampedAndMapToAxisEndpoints() {
        val state = GamepadState()
        state.leftX = -40
        state.leftY = 900
        state.leftTrigger = 999
        state.rightTrigger = -30
        val report = GamepadReport.encode(state)
        assertEquals(0x00, report[3].toInt() and 0xFF)
        assertEquals(0x00, report[4].toInt() and 0xFF)
        assertEquals(0xFFFF, word(report, 7))
    }

    @Test
    fun resetReturnsEveryControlToNeutral() {
        val state = GamepadState()
        state.buttons[Buttons.B] = true
        state.hat = 5
        state.leftX = 3
        state.rightY = 240
        state.rightTrigger = 255
        state.reset()
        val report = GamepadReport.encode(state)
        assertEquals(0, report[0].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, state.hat)
        for (offset in listOf(3, 4, 5, 6)) {
            assertEquals(128, report[offset].toInt() and 0xFF)
        }
        assertEquals(0x8000, word(report, 7))
    }
}
