package com.pocketpad.app

import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.hid.HidDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parses HID short items and checks the descriptor matches the encoded wire layout. */
class HidDescriptorTest {
    private data class Item(val type: Int, val tag: Int, val value: Int)

    private companion object {
        const val TYPE_MAIN = 0
        const val TYPE_GLOBAL = 1
        const val MAIN_INPUT = 0x8
        const val GLOBAL_LOGICAL_MAX = 0x2
        const val GLOBAL_PHYSICAL_MIN = 0x3
        const val GLOBAL_PHYSICAL_MAX = 0x4
        const val GLOBAL_REPORT_SIZE = 0x7
        const val GLOBAL_REPORT_ID = 0x8
        const val GLOBAL_REPORT_COUNT = 0x9
    }

    private fun parse(d: ByteArray): List<Item> {
        val items = mutableListOf<Item>()
        var i = 0
        while (i < d.size) {
            val prefix = d[i].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val size = if (sizeCode == 3) 4 else sizeCode
            var value = 0
            for (k in 0 until size) {
                value = value or ((d[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            }
            items += Item((prefix shr 2) and 0x03, prefix shr 4, value)
            i += 1 + size
        }
        return items
    }

    private data class InputField(
        val bits: Int,
        val reportId: Int,
        val logicalMax: Int,
        val physicalMin: Int,
        val physicalMax: Int
    )

    private fun inputFields(): List<InputField> {
        val globals = mutableMapOf<Int, Int>()
        val fields = mutableListOf<InputField>()
        for (item in parse(HidDescriptor.GAMEPAD)) {
            when (item.type) {
                TYPE_GLOBAL -> globals[item.tag] = item.value
                TYPE_MAIN -> if (item.tag == MAIN_INPUT) {
                    fields += InputField(
                        globals.getValue(GLOBAL_REPORT_SIZE) * globals.getValue(GLOBAL_REPORT_COUNT),
                        globals.getValue(GLOBAL_REPORT_ID),
                        globals[GLOBAL_LOGICAL_MAX] ?: 0,
                        globals[GLOBAL_PHYSICAL_MIN] ?: 0,
                        globals[GLOBAL_PHYSICAL_MAX] ?: 0
                    )
                }
            }
        }
        return fields
    }

    private fun containsSequence(source: ByteArray, sequence: IntArray): Boolean {
        if (sequence.size > source.size) return false
        for (start in 0..(source.size - sequence.size)) {
            var matches = true
            for (i in sequence.indices) {
                if ((source[start + i].toInt() and 0xFF) != sequence[i]) {
                    matches = false
                    break
                }
            }
            if (matches) return true
        }
        return false
    }

    @Test
    fun allInputFieldsAddUpToTheNineByteReport() {
        assertEquals(GamepadReport.LENGTH * 8, inputFields().sumOf { it.bits })
    }

    @Test
    fun everyInputFieldUsesTheEncodersReportId() {
        assertTrue(inputFields().all { it.reportId == GamepadReport.REPORT_ID })
    }

    @Test
    fun windowsGamepadAxesKeepFourEightBitSticksAndOneSixteenBitTrigger() {
        val axes = inputFields().filter {
            it.logicalMax == 255 || it.logicalMax == 65535
        }
        assertEquals(2, axes.size)
        assertEquals(32, axes[0].bits)
        assertEquals(255, axes[0].logicalMax)
        assertEquals(16, axes[1].bits)
        assertEquals(65535, axes[1].logicalMax)
        assertEquals(0, axes[1].physicalMin)
        assertEquals(65535, axes[1].physicalMax)
    }

    @Test
    fun axisUsagesAndWidthsMatchTheCompatibilityReport() {
        val expected = intArrayOf(
            0x05, 0x01,
            0x09, 0x30, 0x09, 0x31, 0x09, 0x33, 0x09, 0x34,
            0x15, 0x00, 0x25, 0xFF, 0x75, 0x08, 0x95, 0x04, 0x81, 0x02,
            0x09, 0x32,
            0x16, 0x00, 0x00, 0x26, 0xFF, 0xFF,
            0x36, 0x00, 0x00, 0x46, 0xFF, 0xFF,
            0x65, 0x00, 0x75, 0x10, 0x95, 0x01, 0x81, 0x02
        )
        assertTrue(containsSequence(HidDescriptor.GAMEPAD, expected))
    }

    @Test
    fun hatPhysicalRangeDoesNotLeakOntoStickOrTriggerAxes() {
        val axes = inputFields().filter {
            it.logicalMax == 255 || it.logicalMax == 65535
        }
        axes.forEach {
            assertEquals(0, it.physicalMin)
            assertTrue(it.physicalMax == 0 || it.physicalMax == it.logicalMax)
        }
    }

    @Test
    fun neutralHatValueIsOutsideItsLogicalRange() {
        val hat = inputFields().first { it.logicalMax == 7 && it.bits == 4 }
        assertTrue(com.pocketpad.app.input.GamepadState.HAT_NEUTRAL > hat.logicalMax)
    }
}
