package com.pocketpad.app.hid

import com.pocketpad.app.input.GamepadState

/** Encodes [GamepadState] into the 9-byte input report described by [HidDescriptor]. */
object GamepadReport {
    const val REPORT_ID = 1
    const val LENGTH = 9

    fun encode(state: GamepadState, out: ByteArray = ByteArray(LENGTH)): ByteArray {
        require(out.size >= LENGTH) { "Report buffer must be at least 9 bytes" }
        var low = 0
        var high = 0
        val count = minOf(16, state.buttons.size)
        for (i in 0 until count) {
            if (!state.buttons[i]) continue
            if (i < 8) low = low or (1 shl i)
            else high = high or (1 shl (i - 8))
        }

        val z = combinedTriggerAxis(state.leftTrigger, state.rightTrigger)
        out[0] = low.toByte()
        out[1] = high.toByte()
        out[2] = (state.hat and 0x0F).toByte()
        out[3] = clampByte(state.leftX)
        out[4] = clampByte(state.leftY)
        out[5] = clampByte(state.rightX)
        out[6] = clampByte(state.rightY)
        out[7] = (z and 0xFF).toByte()
        out[8] = ((z ushr 8) and 0xFF).toByte()
        return out
    }

    /** Positive Z = LT, negative Z = RT, neutral/equal triggers = 0x8000. */
    private fun combinedTriggerAxis(left: Int, right: Int): Int {
        val difference = left.coerceIn(0, 255) - right.coerceIn(0, 255)
        return if (difference < 0) {
            0x8000 + (difference * 0x8000 / 255)
        } else {
            0x8000 + (difference * 0x7FFF / 255)
        }
    }

    private fun clampByte(value: Int): Byte = value.coerceIn(0, 255).toByte()
}
