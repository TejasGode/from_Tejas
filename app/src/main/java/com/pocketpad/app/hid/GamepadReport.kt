package com.pocketpad.app.hid

import com.pocketpad.app.input.GamepadState

/**
 * Encodes the controller into the Windows-compatible 9-byte HID input report.
 *
 * Wire layout: 16 buttons, 4-bit hat + 4-bit padding, LX, LY, RX, RY,
 * followed by one centered 16-bit Z axis combining LT and RT.
 *
 * Windows' documented default DirectInput gamepad layout uses X/Y for the
 * left stick, Rx/Ry for the right stick, and a centered Z axis for both triggers.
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

        val z = combinedTriggerAxis(state.leftTrigger, state.rightTrigger)
        out[0] = low.toByte()
        out[1] = high.toByte()
        out[2] = (state.hat and 0x0F).toByte()
        out[3] = clampByte(state.leftX)
        out[4] = invertedByte(state.leftY)
        out[5] = clampByte(state.rightX)
        out[6] = invertedByte(state.rightY)
        out[7] = (z and 0xFF).toByte()
        out[8] = ((z ushr 8) and 0xFF).toByte()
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

    /**
     * Z is centered at 0x8000: LT moves positive, RT moves negative.
     * Each trigger contributes its full 8-bit range to the signed delta.
     */
    private fun combinedTriggerAxis(left: Int, right: Int): Int {
        val difference = left.coerceIn(0, 255) - right.coerceIn(0, 255)
        return (0x8000 + (difference shl 8)).coerceIn(0, 0xFFFF)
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
