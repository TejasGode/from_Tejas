package com.pocketpad.app.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks both the HID parser structure and the independent gamepad trigger axes. */
class BleHidDescriptorTest {
    private data class Item(val type: Int, val tag: Int, val value: Int)

    private fun parse(data: ByteArray): List<Item> {
        val items = mutableListOf<Item>()
        var offset = 0
        while (offset < data.size) {
            val prefix = data[offset].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val size = if (sizeCode == 3) 4 else sizeCode
            require(offset + size < data.size) { "Truncated HID short item at $offset" }
            var value = 0
            for (index in 0 until size) {
                value = value or ((data[offset + 1 + index].toInt() and 0xFF) shl (8 * index))
            }
            items += Item((prefix shr 2) and 0x03, prefix shr 4, value)
            offset += size + 1
        }
        return items
    }

    @Test
    fun descriptorIsAGamepadApplicationCollection() {
        val bytes = BleHidDescriptor.reportMap().map { it.toInt() and 0xFF }
        assertTrue(bytes.windowed(4).any { it == listOf(0x05, 0x01, 0x09, 0x05) })
        assertEquals(0xC0, bytes.last())
    }

    @Test
    fun hogpReportReferenceIsIdZeroAndMapContainsNoReportIdItem() {
        val items = parse(BleHidDescriptor.reportMap())
        assertTrue(items.none { it.type == 1 && it.tag == 0x8 })
        assertEquals(0, BleHidDescriptor.REPORT_ID)
    }

    @Test
    fun descriptorDefinesSixteenButtonsAndNullNeutralHat() {
        val items = parse(BleHidDescriptor.reportMap())
        assertTrue(items.any { it.type == 2 && it.value == 0x39 })
        assertTrue(items.any { it.type == 1 && it.tag == 0x9 && it.value == 16 })
        assertTrue(items.any { it.type == 0 && it.tag == 0x8 && it.value == 0x42 })
    }

    @Test
    fun axesDeclareFourSticksAndTwoIndependentTriggers() {
        val bytes = BleHidDescriptor.reportMap().map { it.toInt() and 0xFF }
        val usages = listOf(0x30, 0x31, 0x33, 0x34, 0x32, 0x35)
        for (usage in usages) {
            assertTrue("Missing Generic Desktop usage 0x%02X".format(usage),
                bytes.windowed(2).any { it == listOf(0x09, usage) })
        }
        assertTrue(bytes.windowed(6).any {
            it == listOf(0x75, 0x08, 0x95, 0x04, 0x81, 0x02)
        })
        assertTrue(bytes.windowed(6).any {
            it == listOf(0x75, 0x08, 0x95, 0x02, 0x81, 0x02)
        })
        assertFalse(bytes.windowed(6).any {
            it == listOf(0x75, 0x10, 0x95, 0x01, 0x81, 0x02)
        })
    }

    @Test
    fun inputFieldsOccupyExactlyNineBytes() {
        val items = parse(BleHidDescriptor.reportMap())
        val global = mutableMapOf<Int, Int>()
        var inputBits = 0
        for (item in items) {
            if (item.type == 1) global[item.tag] = item.value
            if (item.type == 0 && item.tag == 0x8) {
                inputBits += (global[0x7] ?: error("Missing report size")) *
                    (global[0x9] ?: error("Missing report count"))
            }
        }
        assertEquals(BleHidDescriptor.REPORT_LENGTH * 8, inputBits)
        assertEquals(GamepadReport.LENGTH, inputBits / 8)
    }

    @Test
    fun reportMapIsReturnedAsAnIndependentCopy() {
        val first = BleHidDescriptor.reportMap()
        first[0] = 0
        assertFalse(BleHidDescriptor.reportMap()[0].toInt() == 0)
    }
}
