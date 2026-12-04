package com.pocketpad.app.hid

import android.bluetooth.BluetoothGattDescriptor

/**
 * GATT security for HID metadata.
 *
 * The Report Reference descriptor (0x2908) identifies the report ID and type.
 * Hosts need to read this metadata while enumerating the HID service, before
 * bonding/encryption may have completed. The Report characteristics themselves
 * remain encrypted as required by HOGP.
 */
internal object HidGattSecurityPolicy {
    const val REPORT_REFERENCE_DESCRIPTOR_PERMISSIONS =
        BluetoothGattDescriptor.PERMISSION_READ
}
