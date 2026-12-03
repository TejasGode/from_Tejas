package com.pocketpad.app.hid

/**
 * Bluetooth HID over GATT Report Map using Microsoft's documented default
 * DirectInput Gamepad usage mapping.
 *
 * Wire payload: 16 buttons + hat/padding + X, Y, Rx, Ry (8-bit each)
 * + Z (16-bit centered trigger axis) = 9 bytes.
 *
 * HOGP Report Reference is Report ID 0 / Input Report because the Report Map
 * intentionally contains no Report ID item.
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
        0x09, 0x30,             //   Usage (X) - Left Stick X
        0x09, 0x31,             //   Usage (Y) - Left Stick Y
        0x09, 0x33,             //   Usage (Rx) - Right Stick X
        0x09, 0x34,             //   Usage (Ry) - Right Stick Y
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0xFF.toByte(),    //   Logical Maximum (255)
        0x75, 0x08,             //   Report Size (8)
        0x95.toByte(), 0x04,    //   Report Count (4)
        0x81.toByte(), 0x02,    //   Input (Data, Variable, Absolute)

        0x09, 0x32,             //   Usage (Z) - combined LT/RT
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
