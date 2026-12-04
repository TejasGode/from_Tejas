package com.pocketpad.app.hid

import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XInputBleReportTest {
    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    @Test
    fun neutralStateHasCenteredSticksReleasedTriggersAndNeutralHat() {
        val report = XInputBleReport.encode(GamepadState())
        assertEquals(16, report.size)
        for (offset in listOf(0, 2, 4, 6)) assertEquals(0x8000, u16(report, offset))
        assertEquals(0, u16(report, 8))
        assertEquals(0, u16(report, 10))
        assertEquals(0, report[12].toInt() and 0x0F)
        assertEquals(0, u16(report, 13))
        assertEquals(0, report[15].toInt() and 0xFF)
    }

    @Test
    fun stickEndpointsAndCenterAreEncodedAsUnsignedSixteenBitAxes() {
        val state = GamepadState().apply {
            leftX = 0
            leftY = 128
            rightX = 255
            rightY = 0
        }
        val report = XInputBleReport.encode(state)
        assertEquals(0, u16(report, 0))
        assertEquals(0x8000, u16(report, 2))
        assertEquals(0xFFFF, u16(report, 4))
        assertEquals(0xFFFF, u16(report, 6))
    }

    @Test
    fun triggersScaleToTenBitAndCanBePressedSimultaneously() {
        val state = GamepadState().apply {
            leftTrigger = 255
            rightTrigger = 128
        }
        val report = XInputBleReport.encode(state)
        assertEquals(1023, u16(report, 8))
        assertEquals((128 * 1023 + 127) / 255, u16(report, 10))
    }

    @Test
    fun hatIsOneBasedAndZeroMeansNeutral() {
        val state = GamepadState()
        assertEquals(0, XInputBleReport.encode(state)[12].toInt() and 0x0F)
        for (direction in 0..7) {
            state.hat = direction
            assertEquals(direction + 1, XInputBleReport.encode(state)[12].toInt() and 0x0F)
        }
    }

    @Test
    fun buttonsUseXboxReportBitPositions() {
        val state = GamepadState()
        val indices = listOf(
            Buttons.A, Buttons.B, Buttons.X, Buttons.Y, Buttons.LB, Buttons.RB,
            Buttons.BACK, Buttons.START, Buttons.GUIDE, Buttons.L3, Buttons.R3
        )
        indices.forEach { state.buttons[it] = true }
        val report = XInputBleReport.encode(state)
        assertEquals(0x7CDB, u16(report, 13))
    }

    @Test
    fun descriptorContainsOnlyInputOneAndOutputThreeReportIds() {
        val descriptor = XInputSeriesXDescriptor.reportMap().map { it.toInt() and 0xFF }
        assertTrue(descriptor.windowed(2).any { it == listOf(0x85, 0x01) })
        assertTrue(descriptor.windowed(2).any { it == listOf(0x85, 0x03) })
        assertFalse(descriptor.windowed(2).any { it == listOf(0x85, 0x02) })
        assertFalse(descriptor.windowed(2).any { it == listOf(0x85, 0x04) })
    }

    @Test
    fun reportMapIsReturnedAsACopy() {
        val first = XInputSeriesXDescriptor.reportMap()
        first[0] = 0
        assertEquals(0x05, XInputSeriesXDescriptor.reportMap()[0].toInt() and 0xFF)
    }
}
