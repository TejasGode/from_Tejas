package com.pocketpad.app.hid

import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadReportTest {
    @Test
    fun neutralStateUsesNineByteGamepadReportWithIndependentTriggers() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(BleHidDescriptor.REPORT_LENGTH, report.size)
        assertArrayEquals(
            byteArrayOf(0, 0, 8, 128.toByte(), 128.toByte(),
                128.toByte(), 128.toByte(), 0, 0),
            report
        )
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
    fun everyStandardButtonHasItsOwnGenericHidBit() {
        val buttonIndexes = listOf(
            Buttons.A, Buttons.B, Buttons.X, Buttons.Y,
            Buttons.LB, Buttons.RB, Buttons.BACK, Buttons.START,
            Buttons.L3, Buttons.R3, Buttons.GUIDE
        )
        for (index in buttonIndexes) {
            val state = GamepadState().apply { buttons[index] = true }
            val report = GamepadReport.encode(state)
            val byteIndex = index / 8
            val bitMask = 1 shl (index % 8)
            for (i in buttonIndexes) {
                val expected = if (i == index) 1 else 0
                val actual = (report[i / 8].toInt() ushr (i % 8)) and 1
                assertEquals("button index $index independent from $i", expected, actual)
            }
            assertEquals(bitMask, (report[byteIndex].toInt() and 0xFF) and bitMask)
        }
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
        assertEquals(0, report[3].toInt() and 0xFF)
        assertEquals(0, report[4].toInt() and 0xFF)
        assertEquals(255, report[5].toInt() and 0xFF)
        assertEquals(255, report[6].toInt() and 0xFF)
    }

    @Test
    fun triggersAreIndependentAndCanBePressedTogether() {
        val state = GamepadState()
        var report = GamepadReport.encode(state)
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)

        state.leftTrigger = 64
        report = GamepadReport.encode(state)
        assertEquals(64, report[7].toInt() and 0xFF)
        assertEquals(0, report[8].toInt() and 0xFF)

        state.leftTrigger = 0
        state.rightTrigger = 127
        report = GamepadReport.encode(state)
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(127, report[8].toInt() and 0xFF)

        state.leftTrigger = 255
        state.rightTrigger = 255
        report = GamepadReport.encode(state)
        assertEquals(255, report[7].toInt() and 0xFF)
        assertEquals(255, report[8].toInt() and 0xFF)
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
        assertEquals(0, report[7].toInt() and 0xFF)
        assertEquals(255, report[8].toInt() and 0xFF)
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
