package com.pocketpad.app.hid

import android.bluetooth.BluetoothGattDescriptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HidGattSecurityPolicyTest {
    @Test
    fun reportReferenceMetadataIsReadableBeforeLinkEncryption() {
        assertEquals(
            BluetoothGattDescriptor.PERMISSION_READ,
            HidGattSecurityPolicy.REPORT_REFERENCE_DESCRIPTOR_PERMISSIONS
        )
        assertNotEquals(
            BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED,
            HidGattSecurityPolicy.REPORT_REFERENCE_DESCRIPTOR_PERMISSIONS
        )
    }
}
