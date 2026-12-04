package com.pocketpad.app.hid

import com.pocketpad.app.input.GamepadState

/**
 * Encodes a 9-byte generic gamepad HID input report.
 *
 * Layout: 16 buttons, 4-bit hat + padding, LX, LY, RX, RY,
 * then independent 8-bit LT (Z) and RT (Rz) axes.
 */
object GamepadReport {
    // Retained only for the unused Classic HID transport; HOGP Report Reference ID is 0.
    const val REPORT_ID = 1
    const val LENGTH = 9
    const val MAX_GET_REPORT_BUFFER = 4096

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
        // UI coordinates grow downward; keep gamepad Y positive toward up.
        out[3] = clampByte(state.leftX)
        out[4] = invertedByte(state.leftY)
        out[5] = clampByte(state.rightX)
        out[6] = invertedByte(state.rightY)
        out[7] = clampByte(state.leftTrigger)
        out[8] = clampByte(state.rightTrigger)
        return out
    }

    /** HOGP Report values contain only report data; the Report Reference identifies ID 0. */
    fun prepareGetReport(report: ByteArray, requestedBufferSize: Int): ByteArray {
        require(report.size >= LENGTH) { "Input report is shorter than the descriptor report" }
        require(requestedBufferSize in 0..MAX_GET_REPORT_BUFFER) {
            "Invalid GET_REPORT buffer size: $requestedBufferSize"
        }
        return report.copyOf(maxOf(report.size, requestedBufferSize))
    }

    private fun clampByte(value: Int): Byte = value.coerceIn(0, 255).toByte()

    /** Invert screen Y while preserving the exact 128 neutral center. */
    private fun invertedByte(value: Int): Byte {
        val v = value.coerceIn(0, 255)
        return when (v) {
            0 -> 255.toByte()
            255 -> 0
            else -> (256 - v).toByte()
        }
    }
}
