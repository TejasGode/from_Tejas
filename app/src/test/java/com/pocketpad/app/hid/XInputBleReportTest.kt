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
    fun eachFaceButtonMapsToItsOwnXboxInputBit() {
        val expected = listOf(
            Buttons.A to 0x0001,
            Buttons.B to 0x0002,
            Buttons.X to 0x0008,
            Buttons.Y to 0x0010
        )
        for ((button, mask) in expected) {
            val state = GamepadState().apply { buttons[button] = true }
            assertEquals("button index $button", mask, u16(XInputBleReport.encode(state), 13))
        }
    }

    @Test
    fun shouldersBackStartStickClicksAndGuideMapToTheirOwnXboxInputBits() {
        val expected = listOf(
            Buttons.LB to 0x0040,
            Buttons.RB to 0x0080,
            Buttons.BACK to 0x0400,
            Buttons.START to 0x0800,
            Buttons.GUIDE to 0x1000,
            Buttons.L3 to 0x2000,
            Buttons.R3 to 0x4000
        )
        for ((button, mask) in expected) {
            val state = GamepadState().apply { buttons[button] = true }
            assertEquals("button index $button", mask, u16(XInputBleReport.encode(state), 13))
        }
    }

    @Test
    fun screenStickDirectionsConvertToStandardXInputAxesForBothSticks() {
        val radius = 100f
        val state = GamepadState()

        // Screen Y grows downwards. XInput positive Y means up, so report Y
        // is inverted exactly once at the XInput wire boundary.
        state.leftX = com.pocketpad.app.input.GamepadInputMapper.stickAxis(-radius, radius)
        state.leftY = com.pocketpad.app.input.GamepadInputMapper.stickAxis(-radius, radius)
        state.rightX = com.pocketpad.app.input.GamepadInputMapper.stickAxis(radius, radius)
        state.rightY = com.pocketpad.app.input.GamepadInputMapper.stickAxis(radius, radius)
        val report = XInputBleReport.encode(state)
        assertEquals("left stick left", 0, u16(report, 0))
        assertEquals("left stick up", 0xFFFF, u16(report, 2))
        assertEquals("right stick right", 0xFFFF, u16(report, 4))
        assertEquals("right stick down", 0, u16(report, 6))
    }

    @Test
    fun neutralAndOppositeStickDirectionsRemainCenteredAndSymmetric() {
        val radius = 100f
        val state = GamepadState()
        assertEquals(0x8000, u16(XInputBleReport.encode(state), 2))
        assertEquals(0x8000, u16(XInputBleReport.encode(state), 6))

        state.leftX = com.pocketpad.app.input.GamepadInputMapper.stickAxis(radius, radius)
        state.leftY = com.pocketpad.app.input.GamepadInputMapper.stickAxis(radius, radius)
        state.rightX = com.pocketpad.app.input.GamepadInputMapper.stickAxis(-radius, radius)
        state.rightY = com.pocketpad.app.input.GamepadInputMapper.stickAxis(-radius, radius)
        val report = XInputBleReport.encode(state)
        assertEquals("left stick right", 0xFFFF, u16(report, 0))
        assertEquals("left stick down", 0, u16(report, 2))
        assertEquals("right stick left", 0, u16(report, 4))
        assertEquals("right stick up", 0xFFFF, u16(report, 6))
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
    fun reportMapDeclaresSixteenByteInputAndEightByteOutputReports() {
        val bytes = XInputSeriesXDescriptor.reportMap()
        var reportId = 0
        var reportSize = 0
        var reportCount = 0
        var inputBits = 0
        var outputBits = 0
        var offset = 0
        while (offset < bytes.size) {
            val prefix = bytes[offset].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val size = if (sizeCode == 3) 4 else sizeCode
            assertTrue("Truncated descriptor item at $offset", offset + size < bytes.size)
            var value = 0
            for (i in 0 until size) {
                value = value or ((bytes[offset + 1 + i].toInt() and 0xFF) shl (8 * i))
            }
            val type = (prefix ushr 2) and 0x03
            val tag = prefix ushr 4
            if (type == 1) {
                when (tag) {
                    0x07 -> reportSize = value
                    0x08 -> reportId = value
                    0x09 -> reportCount = value
                }
            } else if (type == 0) {
                val bits = reportSize * reportCount
                if (tag == 0x08 && reportId == XInputSeriesXDescriptor.INPUT_REPORT_ID) inputBits += bits
                if (tag == 0x09 && reportId == XInputSeriesXDescriptor.OUTPUT_REPORT_ID) outputBits += bits
            }
            offset += size + 1
        }
        assertEquals(XInputBleReport.LENGTH * 8, inputBits)
        assertEquals(XInputSeriesXDescriptor.OUTPUT_REPORT_LENGTH * 8, outputBits)
    }

    @Test
    fun experimentalPnPIdUsesExplicitLittleEndianVendorAndProductFields() {
        assertEquals(
            listOf(0x02, 0x5E, 0x04, 0x13, 0x0B, 0x09, 0x05),
            XInputSeriesXDescriptor.pnpId().map { it.toInt() and 0xFF }
        )
    }

    @Test
    fun reportMapIsReturnedAsACopy() {
        val first = XInputSeriesXDescriptor.reportMap()
        first[0] = 0
        assertEquals(0x05, XInputSeriesXDescriptor.reportMap()[0].toInt() and 0xFF)
    }
}
