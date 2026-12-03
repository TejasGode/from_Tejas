package com.pocketpad.app.hid

import com.pocketpad.app.input.GamepadState

/** Encodes [GamepadState] into the 17-byte input report described by [HidDescriptor]. */
object GamepadReport {
    const val REPORT_ID = 1
    const val LENGTH = 17

    fun encode(state: GamepadState, out: ByteArray = ByteArray(LENGTH)): ByteArray {
        require(out.size >= LENGTH) { "Report buffer must be at least $LENGTH bytes" }

        var low = 0
        var high = 0
        val count = minOf(16, state.buttons.size)
        for (i in 0 until count) {
            if (!state.buttons[i]) continue
            if (i < 8) low = low or (1 shl i)
            else high = high or (1 shl (i - 8))
        }

        out[0] = low.toByte()
        out[1] = high.toByte()
        out[2] = (state.hat and 0x0F).toByte()
        writeWord(out, 3, stickAxis(state.leftX))
        writeWord(out, 5, invertedStickAxis(state.leftY))
        writeWord(out, 7, stickAxis(state.rightX))
        writeWord(out, 9, invertedStickAxis(state.rightY))
        writeWord(out, 11, combinedTriggerAxis(state.leftTrigger, state.rightTrigger))
        writeWord(out, 13, state.leftTrigger.coerceIn(0, 255) * 257)
        writeWord(out, 15, state.rightTrigger.coerceIn(0, 255) * 257)
        return out
    }

    /**
     * The UI stores stick values as 0..255 with 128 as center.
     * Convert piecewise so the endpoints map to 0/65535 and center maps exactly to 0x8000.
     */
    private fun stickAxis(value: Int): Int {
        val v = value.coerceIn(0, 255)
        return if (v <= 128) {
            v * 0x8000 / 128
        } else {
            0x8000 + (v - 128) * 0x7FFF / 127
        }
    }

    /** Invert screen Y without losing either 16-bit endpoint or the exact neutral centre. */
    private fun invertedStickAxis(value: Int): Int {
        val v = value.coerceIn(0, 255)
        return when (v) {
            0 -> 0xFFFF
            255 -> 0
            else -> stickAxis(256 - v)
        }
    }

    /**
     * Windows maps LT minus RT onto the signed Z axis: -32768..32767,
     * represented as an unsigned 16-bit value centred on 0x8000.
     */
    private fun combinedTriggerAxis(left: Int, right: Int): Int {
        val difference = left.coerceIn(0, 255) - right.coerceIn(0, 255)
        val signed = if (difference < 0) {
            difference * 0x8000 / 255
        } else {
            difference * 0x7FFF / 255
        }
        return (0x8000 + signed).coerceIn(0, 0xFFFF)
    }

    private fun writeWord(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
