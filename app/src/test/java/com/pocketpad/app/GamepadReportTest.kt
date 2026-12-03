package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadReportTest {
    private fun word(report: ByteArray, offset: Int): Int =
        (report[offset].toInt() and 0xFF) or
            ((report[offset + 1].toInt() and 0xFF) shl 8)

    @Test
    fun neutralReportHasCenteredSticksAndCenteredCombinedTriggers() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        for (index in 3..6) assertEquals(128, report[index].toInt() and 0xFF)
        assertEquals(0x8000, word(report, 7))
    }

    @Test
    fun leftAndRightTriggersMoveCombinedZInOppositeDirections() {
        val state = GamepadState()
        state.leftTrigger = 64
        assertEquals(0xC000, word(GamepadReport.encode(state), 7))
        state.leftTrigger = 0
        state.rightTrigger = 64
        assertEquals(0x4000, word(GamepadReport.encode(state), 7))
    }

    @Test
    fun resetReturnsEveryControllerControlToNeutral() {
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
        for (index in 3..6) assertEquals(128, report[index].toInt() and 0xFF)
        assertEquals(0x8000, word(report, 7))
    }
}
