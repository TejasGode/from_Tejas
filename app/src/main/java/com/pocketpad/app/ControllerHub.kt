package com.pocketpad.app

import com.pocketpad.app.hid.BleHidPeripheral

/** Process-wide bridge between the foreground BLE HID service and the gamepad UI. */
object ControllerHub {
    @Volatile
    var gamepad: BleHidPeripheral? = null

    @Volatile
    var lastStatus: String = "Starting Bluetooth LE gamepad…"

    private var statusListener: ((String) -> Unit)? = null

    fun setStatusListener(listener: ((String) -> Unit)?) {
        statusListener = listener
        listener?.invoke(lastStatus)
    }

    fun updateStatus(message: String) {
        lastStatus = message
        statusListener?.invoke(message)
    }
}
