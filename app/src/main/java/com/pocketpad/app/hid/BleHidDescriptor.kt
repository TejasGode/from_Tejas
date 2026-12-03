package com.pocketpad.app.hid

/**
 * Bluetooth HID over GATT gamepad Report Map.
 *
 * The Report characteristic uses Report ID 0 (no Report ID item), so the
 * Report Reference descriptor is [0, 1] (ID 0, Input Report).
 *
 * Wire payload: 2 button bytes + 1 hat byte + four 8-bit axes + one 16-bit Z axis = 9 bytes.
 */
object BleHidDescriptor {
    const val REPORT_LENGTH = 9
    const val REPORT_ID = 0

    private val reportMapBytes = byteArrayOf(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x05,             // Usage (Game Pad)
        0xA1.toByte(), 0x01,    // Collection (Application)

        0x05, 0x09,             //   Usage Page (Button)
        0x19, 0x01,             //   Usage Minimum (Button 1)
        0x29, 0x10,             //   Usage Maximum (Button 16)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x01,             //   Logical Maximum (1)
        0x75, 0x01,             //   Report Size (1)
        0x95.toByte(), 0x10,    //   Report Count (16)
        0x81.toByte(), 0x02,    //   Input (Data, Variable, Absolute)

        0x05, 0x01,             //   Usage Page (Generic Desktop)
        0x09, 0x39,             //   Usage (Hat switch)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x07,             //   Logical Maximum (7)
        0x35, 0x00,             //   Physical Minimum (0)
        0x46, 0x3B, 0x01,       //   Physical Maximum (315 degrees)
        0x65, 0x14,             //   Unit (English Rotation: Degrees)
        0x75, 0x04,             //   Report Size (4)
        0x95.toByte(), 0x01,    //   Report Count (1)
        0x81.toByte(), 0x42,    //   Input (Data, Variable, Absolute, Null State)
        0x65, 0x00,             //   Unit (None)
        0x35, 0x00,             //   Physical Minimum (0)
        0x45, 0x00,             //   Physical Maximum (0)
        0x75, 0x04,             //   Report Size (4)
        0x95.toByte(), 0x01,    //   Report Count (1)
        0x81.toByte(), 0x03,    //   Input (Constant padding)

        0x05, 0x01,             //   Usage Page (Generic Desktop)
        0x09, 0x30,             //   Usage (X)
        0x09, 0x31,             //   Usage (Y)
        0x09, 0x33,             //   Usage (Rx)
        0x09, 0x34,             //   Usage (Ry)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0xFF.toByte(),    //   Logical Maximum (255)
        0x75, 0x08,             //   Report Size (8)
        0x95.toByte(), 0x04,    //   Report Count (4)
        0x81.toByte(), 0x02,    //   Input (Data, Variable, Absolute)

        0x09, 0x32,             //   Usage (Z) - centered combined LT/RT axis
        0x16, 0x00, 0x00,       //   Logical Minimum (0), 16-bit
        0x26, 0xFF.toByte(), 0xFF.toByte(), // Logical Maximum (65535)
        0x36, 0x00, 0x00,       //   Physical Minimum (0)
        0x46, 0xFF.toByte(), 0xFF.toByte(), // Physical Maximum (65535)
        0x65, 0x00,             //   Unit (None)
        0x75, 0x10,             //   Report Size (16)
        0x95.toByte(), 0x01,    //   Report Count (1)
        0x81.toByte(), 0x02,    //   Input (Data, Variable, Absolute)

        0xC0.toByte()           // End Collection
    )

    fun reportMap(): ByteArray = reportMapBytes.copyOf()
}
