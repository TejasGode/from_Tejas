package com.pocketpad.app

import com.pocketpad.app.hid.BleHidDescriptor
import com.pocketpad.app.hid.GamepadReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parses HID short items and validates the active BLE HOGP report descriptor. */
class HidDescriptorTest {
    private data class Item(val type: Int, val tag: Int, val value: Int)

    private fun parse(d: ByteArray): List<Item> {
        val items = mutableListOf<Item>()
        var i = 0
        while (i < d.size) {
            val prefix = d[i].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val size = if (sizeCode == 3) 4 else sizeCode
            require(i + size < d.size) { "Truncated HID item at $i" }
            var value = 0
            for (k in 0 until size) {
                value = value or ((d[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            }
            items += Item((prefix shr 2) and 0x03, prefix shr 4, value)
            i += 1 + size
        }
        return items
    }

    @Test
    fun allInputFieldsAddUpToTheNineByteBleReport() {
        val items = parse(BleHidDescriptor.reportMap())
        val globals = mutableMapOf<Int, Int>()
        var totalBits = 0
        for (item in items) {
            if (item.type == 1) globals[item.tag] = item.value
            if (item.type == 0 && item.tag == 0x8) {
                totalBits += globals.getValue(0x7) * globals.getValue(0x9)
            }
        }
        assertEquals(GamepadReport.LENGTH * 8, totalBits)
    }

    @Test
    fun reportMapUsesReportIdZeroAndNoExplicitReportIdItem() {
        val items = parse(BleHidDescriptor.reportMap())
        assertEquals(0, BleHidDescriptor.REPORT_ID)
        assertFalse(items.any { it.type == 1 && it.tag == 0x8 })
    }

    @Test
    fun descriptorContainsSixteenButtonsAndHatSwitch() {
        val items = parse(BleHidDescriptor.reportMap())
        assertTrue(items.any { it.type == 2 && it.value == 0x39 })
        assertTrue(items.any { it.type == 1 && it.tag == 0x9 && it.value == 16 })
    }

    @Test
    fun fourStickAxesAndTwoTriggerAxesAreDeclaredIndependently() {
        val bytes = BleHidDescriptor.reportMap().map { it.toInt() and 0xFF }
        val usages = listOf(0x30, 0x31, 0x33, 0x34, 0x32, 0x35)
        usages.forEach { usage ->
            assertTrue(bytes.windowed(2).any { it == listOf(0x09, usage) })
        }
        assertTrue(bytes.windowed(6).any { it == listOf(0x75, 0x08, 0x95, 0x04, 0x81, 0x02) })
        assertTrue(bytes.windowed(6).any { it == listOf(0x75, 0x08, 0x95, 0x02, 0x81, 0x02) })
        assertFalse(bytes.windowed(6).any { it == listOf(0x75, 0x10, 0x95, 0x01, 0x81, 0x02) })
    }
}
