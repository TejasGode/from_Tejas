package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadReportTest {
    @Test
    fun neutralReportHasCenteredSticksAndReleasedIndependentTriggers() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        for (index in 3..6) assertEquals(128, report[index].toInt() and 0xFF)
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)
    }

    @Test
    fun leftAndRightTriggersAreIndependentAndCanBePressedTogether() {
        val state = GamepadState()
        state.leftTrigger = 64
        assertEquals(64, GamepadReport.encode(state)[7].toInt() and 0xFF)
        assertEquals(0, GamepadReport.encode(state)[8].toInt() and 0xFF)

        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0, GamepadReport.encode(state)[7].toInt() and 0xFF)
        assertEquals(64, GamepadReport.encode(state)[8].toInt() and 0xFF)

        state.leftTrigger = 255
        state.rightTrigger = 255
        val both = GamepadReport.encode(state)
        assertEquals(255, both[7].toInt() and 0xFF)
        assertEquals(255, both[8].toInt() and 0xFF)
    }

    @Test
    fun resetReturnsEveryControllerControlToNeutral() {
        val state = GamepadState()
        state.buttons[Buttons.B] = true
        state.hat = 5
        state.leftX = 3
        state.rightY = 240
        state.leftTrigger = 64
        state.rightTrigger = 255
        state.reset()
        val report = GamepadReport.encode(state)
        assertEquals(0, report[0].toInt() and 0xFF)
        assertEquals(0, report[1].toInt() and 0xFF)
        assertEquals(GamepadState.HAT_NEUTRAL, state.hat)
        for (index in 3..6) assertEquals(128, report[index].toInt() and 0xFF)
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)
    }
}
