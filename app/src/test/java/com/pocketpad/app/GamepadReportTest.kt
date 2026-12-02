package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadReportTest {
    private fun zAxis(report: ByteArray): Int =
        (report[7].toInt() and 0xFF) or ((report[8].toInt() and 0xFF) shl 8)

    @Test
    fun neutralStateEncodesCenteredReport() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        assertEquals(0, report[0].toInt() and 0xFF)
        assertEquals(0, report[1].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, report[2].toInt() and 0x0F)
        for (i in 3..6) assertEquals(128, report[i].toInt() and 0xFF)
        assertEquals(0x8000, zAxis(report))
    }

    @Test
    fun buttonsAndSticksLandInTheCorrectBytes() {
        val state = GamepadState()
        state.buttons[Buttons.A] = true
        state.buttons[Buttons.GUIDE] = true
        state.hat = 2
        state.leftX = 255
        state.leftY = 0
        state.rightX = 0
        state.rightY = 255
        state.leftTrigger = 200
        state.rightTrigger = 50
        val report = GamepadReport.encode(state)
        assertEquals(1, report[0].toInt() and 0xFF)
        assertEquals(4, report[1].toInt() and 0xFF)
        assertEquals(2, report[2].toInt() and 0x0F)
        assertEquals(255, report[3].toInt() and 0xFF)
        assertEquals(0, report[4].toInt() and 0xFF)
        assertEquals(0, report[5].toInt() and 0xFF)
        assertEquals(255, report[6].toInt() and 0xFF)
        assertEquals(0x8000 + (150 * 0x7FFF / 255), zAxis(report))
    }

    @Test
    fun leftAndRightStickClicksUseStandardButtonsNineAndTen() {
        val state = GamepadState()
        state.buttons[Buttons.L3] = true
        state.buttons[Buttons.R3] = true
        val report = GamepadReport.encode(state)
        assertEquals(0x03, report[1].toInt() and 0xFF)
    }

    @Test
    fun triggerDirectionsUseTheCenteredCombinedZAxis() {
        val state = GamepadState()
        state.leftTrigger = 255
        state.rightTrigger = 0
        assertEquals(0xFFFF, zAxis(GamepadReport.encode(state)))
        state.leftTrigger = 0
        state.rightTrigger = 255
        assertEquals(0x0000, zAxis(GamepadReport.encode(state)))
        state.leftTrigger = 255
        state.rightTrigger = 255
        assertEquals(0x8000, zAxis(GamepadReport.encode(state)))
        state.leftTrigger = 112
        state.rightTrigger = 112
        assertEquals(0x8000, zAxis(GamepadReport.encode(state)))
    }

    @Test
    fun valuesAreClampedToTheirWireRanges() {
        val state = GamepadState()
        state.leftX = -40
        state.rightX = 900
        state.leftTrigger = 999
        state.rightTrigger = -30
        val report = GamepadReport.encode(state)
        assertEquals(0, report[3].toInt() and 0xFF)
        assertEquals(255, report[5].toInt() and 0xFF)
        assertEquals(0xFFFF, zAxis(report))
    }

    @Test
    fun resetReturnsStateToNeutral() {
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
        assertEquals(128, state.leftX)
        assertEquals(128, state.rightY)
        assertEquals(0, state.rightTrigger)
        assertEquals(0x8000, zAxis(report))
    }
}
