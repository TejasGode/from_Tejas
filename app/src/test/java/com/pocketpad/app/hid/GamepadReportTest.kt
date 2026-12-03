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
    fun neutralStateHasCenteredSticksReleasedTriggersAndNeutralHat() {
        val report = GamepadReport.encode(GamepadState())
        assertEquals(9, report.size)
        assertArrayEquals(
            byteArrayOf(0, 0, 8, 128.toByte(), 128.toByte(), 128.toByte(),
                128.toByte(), 0, 0),
            report
        )
    }

    @Test
    fun buttonBitsUseLittleEndianButtonOrderAcrossBothBytes() {
        val state = GamepadState()
        state.buttons[Buttons.A] = true
        state.buttons[Buttons.RB] = true
        state.buttons[Buttons.GUIDE] = true

        val report = GamepadReport.encode(state)
        assertEquals(0x21, report[0].toInt() and 0xFF)
        assertEquals(0x04, report[1].toInt() and 0xFF)
    }

    @Test
    fun allSixAxesAndBothTriggersAreEncodedIndependently() {
        val state = GamepadState().apply {
            leftX = 0
            leftY = 255
            rightX = 255
            rightY = 0
            leftTrigger = 73
            rightTrigger = 219
        }

        val report = GamepadReport.encode(state)
        assertEquals(0, report[3].toInt() and 0xFF)
        assertEquals(0, report[4].toInt() and 0xFF)
        assertEquals(255, report[5].toInt() and 0xFF)
        assertEquals(255, report[6].toInt() and 0xFF)
        assertEquals(73, report[7].toInt() and 0xFF)
        assertEquals(219, report[8].toInt() and 0xFF)
    }

    @Test
    fun dpadDirectionsAndNeutralNullStateStayWithinTheDeclaredHatRange() {
        for (hat in 0..7) {
            val report = GamepadReport.encode(GamepadState().apply { this.hat = hat })
            assertEquals(hat, report[2].toInt() and 0x0F)
        }
        assertEquals(8, GamepadReport.encode(GamepadState())[2].toInt() and 0x0F)
    }

    @Test
    fun valuesAreClampedInsteadOfWrapping() {
        val state = GamepadState().apply {
            leftX = -100
            leftY = 900
            rightX = 900
            rightY = -100
            leftTrigger = -1
            rightTrigger = 1000
        }
        val report = GamepadReport.encode(state)
        assertArrayEquals(byteArrayOf(0, 0, 8, 0, 0, -1, -1, 0, -1), report)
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
    fun getReportRejectsInvalidHostBufferRequests() {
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
    fun descriptorContainsAllSixExpectedAxisUsages() {
        val bytes = BleHidDescriptor.reportMap().map { it.toInt() and 0xFF }
        for (usage in listOf(0x30, 0x31, 0x33, 0x34, 0x32, 0x35)) {
            assertTrue(bytes.windowed(2).any { it == listOf(0x09, usage) })
        }
    }
}
