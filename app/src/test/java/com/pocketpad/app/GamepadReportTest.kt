package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadReportTest {
    @Test
    fun neutralStateEncodesNineByteHogpInputReport() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        assertEquals(0, report[0].toInt() and 0xFF)
        assertEquals(0, report[1].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, report[2].toInt() and 0x0F)
        for (offset in listOf(3, 4, 5, 6)) {
            assertEquals(128, report[offset].toInt() and 0xFF)
        }
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)
    }

    @Test
    fun sixAxesMapToTheirDeclaredUsageOrder() {
        val state = GamepadState()
        state.leftX = 255
        state.leftY = 0
        state.rightX = 64
        state.rightY = 192
        state.leftTrigger = 23
        state.rightTrigger = 231
        val report = GamepadReport.encode(state)
        assertEquals(255, report[3].toInt() and 0xFF)
        assertEquals(255, report[4].toInt() and 0xFF)
        assertEquals(64, report[5].toInt() and 0xFF)
        assertEquals(64, report[6].toInt() and 0xFF)
        assertEquals(23, report[7].toInt() and 0xFF)
        assertEquals(231, report[8].toInt() and 0xFF)
    }

    @Test
    fun leftAndRightTriggersAreIndependentAxes() {
        val state = GamepadState()
        state.leftTrigger = 64
        assertEquals(64, GamepadReport.encode(state)[7].toInt() and 0xFF)
        assertEquals(0, GamepadReport.encode(state)[8].toInt() and 0xFF)
        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0, GamepadReport.encode(state)[7].toInt() and 0xFF)
        assertEquals(64, GamepadReport.encode(state)[8].toInt() and 0xFF)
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
    fun valuesAreClampedToAxisEndpoints() {
        val state = GamepadState()
        state.leftX = -40
        state.leftY = 900
        state.leftTrigger = 999
        state.rightTrigger = -30
        val report = GamepadReport.encode(state)
        assertEquals(0x00, report[3].toInt() and 0xFF)
        assertEquals(0x00, report[4].toInt() and 0xFF)
        assertEquals(0xFF, report[7].toInt() and 0xFF)
        assertEquals(0x00, report[8].toInt() and 0xFF)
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
        assertEquals(0, report[1].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, state.hat)
        for (offset in listOf(3, 4, 5, 6)) {
            assertEquals(128, report[offset].toInt() and 0xFF)
        }
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)
    }
}
