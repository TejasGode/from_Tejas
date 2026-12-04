package com.pocketpad.app.hid

import com.pocketpad.app.input.Buttons
import com.pocketpad.app.input.GamepadState

/**
 * Encodes the Xbox Series X BLE HID input report body (Report ID 0x01 is
 * supplied separately by the HOGP Report Reference descriptor).
 */
object XInputBleReport {
    const val LENGTH = XInputSeriesXDescriptor.INPUT_REPORT_LENGTH

    fun encode(state: GamepadState): ByteArray {
        val report = ByteArray(LENGTH)

        // The UI's screen Y increases downward. XInput defines positive Y as
        // up, so invert each Y value once here. X remains positive to the right.
        putU16(report, 0, axis16(state.leftX, invert = false))
        putU16(report, 2, axis16(state.leftY, invert = true))
        putU16(report, 4, axis16(state.rightX, invert = false))
        putU16(report, 6, axis16(state.rightY, invert = true))
        putU16(report, 8, trigger10(state.leftTrigger))
        putU16(report, 10, trigger10(state.rightTrigger))

        report[12] = when (state.hat) {
            in 0..7 -> (state.hat + 1).toByte()
            else -> 0 // Xbox BLE hat uses 0 for centered and 1..8 for directions.
        }

        var buttons = 0
        if (pressed(state, Buttons.A)) buttons = buttons or 0x0001
        if (pressed(state, Buttons.B)) buttons = buttons or 0x0002
        if (pressed(state, Buttons.X)) buttons = buttons or 0x0008
        if (pressed(state, Buttons.Y)) buttons = buttons or 0x0010
        if (pressed(state, Buttons.LB)) buttons = buttons or 0x0040
        if (pressed(state, Buttons.RB)) buttons = buttons or 0x0080
        if (pressed(state, Buttons.BACK)) buttons = buttons or 0x0400
        if (pressed(state, Buttons.START)) buttons = buttons or 0x0800
        if (pressed(state, Buttons.GUIDE)) buttons = buttons or 0x1000
        if (pressed(state, Buttons.L3)) buttons = buttons or 0x2000
        if (pressed(state, Buttons.R3)) buttons = buttons or 0x4000

        report[13] = (buttons and 0xFF).toByte()
        report[14] = ((buttons ushr 8) and 0xFF).toByte()
        // The current PocketPad UI has no dedicated Share button.
        report[15] = 0
        return report
    }

    private fun pressed(state: GamepadState, index: Int): Boolean =
        index in state.buttons.indices && state.buttons[index]

    private fun axis16(rawValue: Int, invert: Boolean): Int {
        var value = rawValue.coerceIn(0, 255)
        if (invert) {
            value = when (value) {
                0 -> 255
                255 -> 0
                else -> 256 - value
            }
        }
        return if (value <= 128) {
            value * 256
        } else {
            32768 + ((value - 128) * 32767 / 127)
        }
    }

    private fun trigger10(rawValue: Int): Int =
        (rawValue.coerceIn(0, 255) * 1023 + 127) / 255

    private fun putU16(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
