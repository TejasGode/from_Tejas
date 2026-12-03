package com.pocketpad.app.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies the HOGP Report Map byte layout and advertised input-report size. */
class BleHidDescriptorTest {
    private data class Item(val type: Int, val tag: Int, val value: Int)

    private fun parse(data: ByteArray): List<Item> {
        val items = mutableListOf<Item>()
        var offset = 0
        while (offset < data.size) {
            val prefix = data[offset].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val size = if (sizeCode == 3) 4 else sizeCode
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
    fun reportMapUsesGamepadApplicationCollection() {
        val bytes = BleHidDescriptor.reportMap().map { it.toInt() and 0xFF }
        assertTrue(bytes.windowed(4).any { it == listOf(0x05, 0x01, 0x09, 0x05) })
        assertEquals(0xC0, bytes.last())
    }

    @Test
    fun reportMapOmitsReportIdAndUsesHogpReportReferenceZero() {
        val items = parse(BleHidDescriptor.reportMap())
        assertTrue(items.none { it.type == 1 && it.tag == 0x8 })
        assertEquals(0, BleHidDescriptor.REPORT_ID)
    }

    @Test
    fun inputFieldsTotalNineBytes() {
        val items = parse(BleHidDescriptor.reportMap())
        val global = mutableMapOf<Int, Int>()
        var totalInputBits = 0
        for (item in items) {
            if (item.type == 1) {
                global[item.tag] = item.value
            } else if (item.type == 0 && item.tag == 0x8) {
                totalInputBits += (global[0x7] ?: error("Missing Report Size")) *
                    (global[0x9] ?: error("Missing Report Count"))
            }
        }
        assertEquals(BleHidDescriptor.REPORT_LENGTH * 8, totalInputBits)
    }

    @Test
    fun reportMapDeclaresSixteenButtonsHatFourStickAxesAndTwoTriggerAxes() {
        val reportMap = BleHidDescriptor.reportMap()
        val items = parse(reportMap)
        assertTrue(items.any { it.type == 2 && it.tag == 1 && it.value == 1 }) // Button 1
        assertTrue(items.any { it.type == 2 && it.tag == 2 && it.value == 16 }) // Button 16
        assertTrue(items.any { it.type == 2 && it.value == 0x39 }) // Hat
        val bytes = reportMap.map { it.toInt() and 0xFF }
        listOf(0x30, 0x31, 0x33, 0x34, 0x32, 0x35).forEach { usage ->
            assertTrue(bytes.windowed(2).any { it == listOf(0x09, usage) })
        }
        assertTrue(items.any { it.type == 1 && it.tag == 0x9 && it.value == 16 })
        assertTrue(items.any { it.type == 1 && it.tag == 0x9 && it.value == 6 })
    }

    @Test
    fun descriptorIsReturnedAsAnIndependentCopy() {
        val first = BleHidDescriptor.reportMap()
        first[0] = 0
        val second = BleHidDescriptor.reportMap()
        assertFalse(second[0].toInt() == 0)
    }
}
