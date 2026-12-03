package com.pocketpad.app.hid

/**
 * Windows-standard generic gamepad descriptor.
 *
 * Report ID 1, 13 data bytes:
 *   0..1  : 16 buttons
 *   2     : 4-bit hat + 4-bit padding
 *   3..10 : X, Y, Rx, Ry (four 16-bit axes)
 *   11..12: Z (16-bit combined trigger axis, LT - RT)
 *   13..14: Brake (16-bit independent left trigger)
 *   15..16: Accelerator (16-bit independent right trigger)
 *
 * All axes use 0x0000..0xFFFF; stick centers are 0x8000.
 */
object HidDescriptor {
    val GAMEPAD: ByteArray = bytes(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x05,             // Usage (Game Pad)
        0xA1, 0x01,             // Collection (Application)
        0x85, 0x01,             //   Report ID (1)
        0x05, 0x09,             //   Usage Page (Button)
        0x19, 0x01,             //   Usage Minimum (1)
        0x29, 0x10,             //   Usage Maximum (16)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x01,             //   Logical Maximum (1)
        0x75, 0x01,             //   Report Size (1)
        0x95, 0x10,             //   Report Count (16)
        0x81, 0x02,             //   Input (Data, Var, Abs)
        0x05, 0x01,             //   Usage Page (Generic Desktop)
        0x09, 0x39,             //   Usage (Hat switch)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x07,             //   Logical Maximum (7)
        0x35, 0x00,             //   Physical Minimum (0)
        0x46, 0x3B, 0x01,       //   Physical Maximum (315)
        0x65, 0x14,             //   Unit (English Rotation: Degrees)
        0x75, 0x04,             //   Report Size (4)
        0x95, 0x01,             //   Report Count (1)
        0x81, 0x42,             //   Input (Data, Var, Abs, Null State)
        0x65, 0x00,             //   Unit (None)
        0x35, 0x00,             //   Physical Minimum (0)
        0x45, 0x00,             //   Physical Maximum (0), reset after hat
        0x75, 0x04,             //   Report Size (4)
        0x95, 0x01,             //   Report Count (1)
        0x81, 0x03,             //   Input (Const, Var, Abs) padding
        0x05, 0x01,             //   Usage Page (Generic Desktop)
        0x09, 0x30,             //   Usage (X) - Left Stick X
        0x09, 0x31,             //   Usage (Y) - Left Stick Y
        0x09, 0x33,             //   Usage (Rx) - Right Stick X
        0x09, 0x34,             //   Usage (Ry) - Right Stick Y
        0x15, 0x00, 0x00,       //   Logical Minimum (0), 16-bit
        0x26, 0xFF, 0xFF,       //   Logical Maximum (65535), 16-bit
        0x35, 0x00, 0x00,       //   Physical Minimum (0), 16-bit
        0x46, 0xFF, 0xFF,       //   Physical Maximum (65535), 16-bit
        0x75, 0x10,             //   Report Size (16)
        0x95, 0x04,             //   Report Count (4)
        0x81, 0x02,             //   Input (Data, Var, Abs)
        0x09, 0x32,             //   Usage (Z) - Left Trigger minus Right Trigger
        0x75, 0x10,             //   Report Size (16)
        0x95, 0x01,             //   Report Count (1)
        0x81, 0x02,             //   Input (Data, Var, Abs)
        0x05, 0x02,             //   Usage Page (Simulation Controls)
        0x09, 0xC5,             //   Usage (Brake) - independent left trigger
        0x09, 0xC4,             //   Usage (Accelerator) - independent right trigger
        0x15, 0x00,             //   Logical Minimum (0)
        0x26, 0xFF, 0xFF,       //   Logical Maximum (65535), 16-bit
        0x75, 0x10,             //   Report Size (16)
        0x95, 0x02,             //   Report Count (2)
        0x81, 0x02,             //   Input (Data, Var, Abs)
        0xC0                    // End Collection
    )

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }
}
