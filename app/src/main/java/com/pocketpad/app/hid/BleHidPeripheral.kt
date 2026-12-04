package com.pocketpad.app.hid

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import com.pocketpad.app.input.GamepadState
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * BLE HID-over-GATT gamepad peripheral.
 *
 * This transport deliberately does not use BluetoothHidDevice.registerApp().
 * Android exposes the standard HOGP GATT service itself, and Windows connects
 * as the GATT central using its in-box Bluetooth LE HID driver.
 */
@SuppressLint("MissingPermission")
class BleHidPeripheral(
    context: Context,
    private val xinputExperimental: Boolean = false,
    private val statusListener: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter

    private var advertiser: BluetoothLeAdvertiser? = null
    private var gattServer: BluetoothGattServer? = null
    private var inputReportCharacteristic: BluetoothGattCharacteristic? = null
    private var outputReportCharacteristic: BluetoothGattCharacteristic? = null
    private var originalAdapterName: String? = null
    @Volatile private var started = false
    @Volatile private var advertising = false
    private var serviceBeingAdded: BluetoothGattService? = null
    private var addServiceAttempts = 0
    private val pendingServices = ArrayDeque<BluetoothGattService>()

    private val connectedDevices = ConcurrentHashMap<String, BluetoothDevice>()
    private val inputNotificationsEnabled = ConcurrentHashMap.newKeySet<String>()
    private val batteryNotificationsEnabled = ConcurrentHashMap.newKeySet<String>()
    private val bondRequests = ConcurrentHashMap.newKeySet<String>()
    private val negotiatedMtus = ConcurrentHashMap<String, Int>()

    @Volatile
    private var latestReport: ByteArray = encodeReport(GamepadState())

    private val notificationQueue = HidReportNotificationQueue()
    @Volatile private var successfulNotificationCount = 0L
    @Volatile private var notificationSubmissionCount = 0L
    @Volatile private var notificationFailureCount = 0L
    @Volatile private var lastNotificationState = "not subscribed"

    val isAdvertising: Boolean
        get() = advertising

    val isConnected: Boolean
        get() = connectedDevices.keys.any { inputNotificationsEnabled.contains(it) }

    /** Human-readable, read-only transport telemetry for the experimental diagnostics panel. */
    fun diagnosticSnapshot(): String {
        val reportHex = latestReport.joinToString(" ") { "%02X".format(it) }
        return "BLE peers=${connectedDevices.size} subscribed=${inputNotificationsEnabled.size} " +
            "notifyOK=$successfulNotificationCount submitted=$notificationSubmissionCount " +
            "failed=$notificationFailureCount inFlight=${notificationQueue.hasInFlightReport()} " +
            "state=$lastNotificationState\nTX report=$reportHex"
    }

    fun start() {
        if (started) {
            if (!advertising && serviceBeingAdded == null && pendingServices.isEmpty()) {
                startAdvertising()
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val connectAllowed =
                appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            val advertiseAllowed =
                appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) ==
                    PackageManager.PERMISSION_GRANTED
            if (!connectAllowed || !advertiseAllowed) {
                postStatus("Allow Nearby devices permission so PocketPad can advertise its BLE gamepad")
                return
            }
        }

        val bt = adapter
        if (bt == null) {
            postStatus("This phone does not expose a Bluetooth adapter")
            return
        }

        try {
            if (!bt.isEnabled) {
                postStatus("Bluetooth is off — turn it on and tap Pair / Retry")
                return
            }

            val bleAdvertiser = bt.bluetoothLeAdvertiser
            if (bleAdvertiser == null) {
                postStatus("This phone does not support Bluetooth LE peripheral advertising")
                return
            }

            originalAdapterName = bt.name
            try {
                bt.name = if (xinputExperimental) XINPUT_EXPERIMENTAL_DEVICE_NAME else DEVICE_NAME
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not change the Bluetooth local name", e)
            }

            advertiser = bleAdvertiser
            val server = bluetoothManager.openGattServer(appContext, gattCallback)
            if (server == null) {
                restoreAdapterName()
                postStatus("Android could not open a Bluetooth LE GATT server")
                return
            }

            gattServer = server
            started = true
            postStatus("Preparing the Bluetooth LE gamepad service…")

            pendingServices.clear()
            pendingServices.add(createHidService())
            pendingServices.add(createDeviceInformationService())
            pendingServices.add(createBatteryService())
            addNextService()
        } catch (e: SecurityException) {
            Log.e(TAG, "BLE HID startup permission failure", e)
            stop()
            postStatus("Android denied Bluetooth LE access. Check Nearby devices permission.")
        } catch (e: RuntimeException) {
            Log.e(TAG, "BLE HID startup failed", e)
            stop()
            postStatus("Could not start the Bluetooth LE gamepad: " + (e.message ?: "Bluetooth error"))
        }
    }

    fun send(state: GamepadState) {
        // Encode before returning from the touch callback; never retain the mutable
        // GamepadState object for a later handler turn.
        latestReport = encodeReport(state)
        if (Looper.myLooper() == handler.looper) {
            // MainActivity and this peripheral share the main Looper. Submit a button
            // edge immediately so a following ACTION_UP cannot overwrite the press
            // before the BLE notification has even been queued by Android.
            sendNextReport()
        } else {
            handler.post { sendNextReport() }
        }
    }

    /** Called by the foreground service when Windows completes BLE bonding. */
    fun onBondStateChanged(device: BluetoothDevice, bondState: Int) {
        val address = safeAddress(device)
        if (bondState == BluetoothDevice.BOND_BONDED) {
            bondRequests.remove(address)
            handler.postDelayed({
                try {
                    if (started && connectedDevices.containsKey(address)) {
                        val accepted = gattServer?.connect(device, true) == true
                        Log.i(TAG, "Re-armed bonded BLE HID peer $address: $accepted")
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "Could not re-arm bonded BLE HID peer", e)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Could not re-arm bonded BLE HID peer", e)
                }
            }, 250L)
        } else if (bondState == BluetoothDevice.BOND_NONE) {
            bondRequests.remove(address)
        }
    }

    private fun createHidService(): BluetoothGattService {
        val service = BluetoothGattService(HID_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        service.addCharacteristic(
            characteristic(
                HID_INFORMATION,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                byteArrayOf(0x11, 0x01, 0x00, 0x02) // HID 1.11, normally connectable
            )
        )
        service.addCharacteristic(
            characteristic(
                REPORT_MAP,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                activeReportMap()
            )
        )
        service.addCharacteristic(
            characteristic(
                HID_CONTROL_POINT,
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED,
                byteArrayOf(0x00)
            )
        )

        val inputReport = characteristic(
            REPORT,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
            latestReport
        )
        inputReport.addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIGURATION,
                BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED or
                    BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED
            ).apply {
                value = BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
        )
        inputReport.addDescriptor(
            BluetoothGattDescriptor(
                REPORT_REFERENCE,
                HidGattSecurityPolicy.REPORT_REFERENCE_DESCRIPTOR_PERMISSIONS
            ).apply {
                // Report Reference is enumeration metadata and must be readable before pairing.
                value = if (xinputExperimental) byteArrayOf(0x01, 0x01) else byteArrayOf(0x00, 0x01)
            }
        )
        inputReportCharacteristic = inputReport
        service.addCharacteristic(inputReport)

        if (xinputExperimental) {
            // XInput BLE profile declares Report ID 0x03 as an Output report for rumble.
            val outputReport = characteristic(
                REPORT,
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED,
                ByteArray(XInputSeriesXDescriptor.OUTPUT_REPORT_LENGTH)
            )
            outputReport.addDescriptor(
                BluetoothGattDescriptor(
                    REPORT_REFERENCE,
                    HidGattSecurityPolicy.REPORT_REFERENCE_DESCRIPTOR_PERMISSIONS
                ).apply {
                    value = byteArrayOf(0x03, 0x02) // Report ID 3, Output report
                }
            )
            outputReportCharacteristic = outputReport
            service.addCharacteristic(outputReport)
        }

        return service
    }

    private fun createDeviceInformationService(): BluetoothGattService {
        val service = BluetoothGattService(
            DEVICE_INFORMATION_SERVICE,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        service.addCharacteristic(
            characteristic(
                MANUFACTURER_NAME,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                (if (xinputExperimental) "Microsoft" else "PocketPad").toByteArray(Charsets.UTF_8)
            )
        )
        service.addCharacteristic(
            characteristic(
                MODEL_NUMBER,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                (if (xinputExperimental) "Xbox Wireless Controller" else "BLE Gamepad")
                    .toByteArray(Charsets.UTF_8)
            )
        )
        service.addCharacteristic(
            characteristic(
                SERIAL_NUMBER,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                deviceSerialNumber().toByteArray(Charsets.UTF_8)
            )
        )
        service.addCharacteristic(
            characteristic(
                PNP_ID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
                devicePnpId()
            )
        )
        return service
    }

    private fun createBatteryService(): BluetoothGattService {
        val service = BluetoothGattService(BATTERY_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val battery = characteristic(
            BATTERY_LEVEL,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED,
            byteArrayOf(100)
        )
        battery.addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIGURATION,
                BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED or
                    BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED
            ).apply {
                value = BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
        )
        service.addCharacteristic(battery)
        return service
    }

    private fun characteristic(
        uuid: UUID,
        properties: Int,
        permissions: Int,
        initialValue: ByteArray
    ): BluetoothGattCharacteristic =
        BluetoothGattCharacteristic(uuid, properties, permissions).apply {
            value = initialValue
        }

    private fun addNextService() {
        val server = gattServer ?: return
        if (serviceBeingAdded != null) return

        val next = pendingServices.pollFirst()
        if (next == null) {
            startAdvertising()
            return
        }

        serviceBeingAdded = next
        addServiceAttempts = 0
        tryAddService(next)
    }

    private fun tryAddService(service: BluetoothGattService) {
        val server = gattServer ?: return
        if (serviceBeingAdded !== service) return
        addServiceAttempts++
        val accepted = try {
            server.addService(service)
        } catch (e: RuntimeException) {
            Log.e(TAG, "addService threw for ${service.uuid}", e)
            false
        }
        if (!accepted) {
            if (addServiceAttempts >= MAX_SERVICE_ADD_ATTEMPTS) {
                Log.e(TAG, "Could not add GATT service ${service.uuid}")
                stop()
                postStatus("Android could not publish the standard BLE HID service")
            } else {
                handler.postDelayed({ tryAddService(service) }, SERVICE_RETRY_MS)
            }
        }
    }

    private fun startAdvertising() {
        val btAdvertiser = advertiser ?: return
        if (!started || advertising) return

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .setTimeout(0)
            .build()

        // The HID UUID must be in the primary advertising packet; the friendly name
        // is in the scan response to keep the primary packet below 31 bytes.
        val advertisingData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(HID_SERVICE))
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()

        try {
            btAdvertiser.startAdvertising(settings, advertisingData, scanResponse, advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "BLE advertising permission failure", e)
            postStatus("Android denied Bluetooth advertising permission")
        } catch (e: RuntimeException) {
            Log.e(TAG, "BLE advertising could not start", e)
            postStatus("Could not start BLE advertising: " + (e.message ?: "Bluetooth error"))
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            advertising = true
            Log.i(TAG, "BLE HID advertising started")
            postStatus(
                (if (xinputExperimental) "Xbox Wireless Controller" else "PocketPad BLE Gamepad") +
                    " is discoverable — add it from Windows Bluetooth settings"
            )
        }

        override fun onStartFailure(errorCode: Int) {
            advertising = false
            val reason = when (errorCode) {
                ADVERTISE_FAILED_DATA_TOO_LARGE -> "advertising data is too large"
                ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Bluetooth advertising capacity is busy"
                ADVERTISE_FAILED_ALREADY_STARTED -> "advertising is already active"
                ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "BLE peripheral advertising is unsupported"
                ADVERTISE_FAILED_INTERNAL_ERROR -> "Android Bluetooth reported an internal error"
                else -> "advertising error $errorCode"
            }
            Log.e(TAG, "BLE advertising failed: $reason")
            postStatus("Could not advertise the BLE gamepad: $reason")
        }
    }

    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            super.onConnectionStateChange(device, status, newState)
            val address = safeAddress(device)
            Log.i(TAG, "GATT peer=$address status=$status state=$newState")

            if (status != BluetoothGatt.GATT_SUCCESS) {
                if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    connectedDevices.remove(address)
                    inputNotificationsEnabled.remove(address)
                    batteryNotificationsEnabled.remove(address)
                    negotiatedMtus.remove(address)
                    negotiatedMtus.remove(address)
                    handler.post {
                        notificationQueue.reset()
                        sendNextReport()
                    }
                    postStatus("Windows BLE connection ended (GATT status $status). PocketPad remains available for pairing.")
                }
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevices[address] = device
                    handler.post {
                        notificationQueue.reset()
                        sendNextReport()
                    }
                    postStatus("Windows opened the BLE HID link — securing and configuring the controller…")
                    requestBondIfNeeded(device)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedDevices.remove(address)
                    inputNotificationsEnabled.remove(address)
                    batteryNotificationsEnabled.remove(address)
                    handler.post {
                        notificationQueue.reset()
                        sendNextReport()
                    }
                    postStatus("Windows disconnected. PocketPad BLE Gamepad is available for reconnection.")
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    postStatus("Windows is connecting to the BLE gamepad…")
                }
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            val payload = when (characteristic.uuid) {
                HID_INFORMATION -> HID_INFORMATION_VALUE
                REPORT_MAP -> activeReportMap()
                REPORT -> latestReport
                MANUFACTURER_NAME -> (if (xinputExperimental) "Microsoft" else "PocketPad").toByteArray(Charsets.UTF_8)
                MODEL_NUMBER -> (if (xinputExperimental) "Xbox Wireless Controller" else "BLE Gamepad")
                    .toByteArray(Charsets.UTF_8)
                SERIAL_NUMBER -> deviceSerialNumber().toByteArray(Charsets.UTF_8)
                PNP_ID -> devicePnpId()
                BATTERY_LEVEL -> byteArrayOf(100)
                else -> null
            }
            if (payload == null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, EMPTY)
            } else {
                sendReadResponse(device, requestId, offset, payload)
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor
        ) {
            val value = when (descriptor.uuid) {
                REPORT_REFERENCE -> descriptor.value ?: EMPTY
                CLIENT_CONFIGURATION -> {
                    val address = safeAddress(device)
                    if (descriptor.characteristic.uuid == REPORT && inputNotificationsEnabled.contains(address)) {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    } else if (descriptor.characteristic.uuid == BATTERY_LEVEL &&
                        batteryNotificationsEnabled.contains(address)
                    ) {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    } else {
                        BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                    }
                }
                else -> descriptor.value ?: EMPTY
            }
            sendReadResponse(device, requestId, offset, value)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            val status = when {
                characteristic.uuid == HID_CONTROL_POINT -> {
                    characteristic.value = value
                    // 0 = Suspend, 1 = Exit Suspend. We retain the GATT link in either mode.
                    BluetoothGatt.GATT_SUCCESS
                }
                xinputExperimental && characteristic === outputReportCharacteristic -> {
                    if (preparedWrite || offset != 0 ||
                        value.size != XInputSeriesXDescriptor.OUTPUT_REPORT_LENGTH
                    ) {
                        BluetoothGatt.GATT_INVALID_ATTRIBUTE_LENGTH
                    } else {
                        characteristic.value = value.copyOf()
                        // Accept host rumble output. Phone vibration mapping can be added later.
                        Log.d(TAG, "Received XInput rumble Output report: ${value.size} bytes")
                        BluetoothGatt.GATT_SUCCESS
                    }
                }
                else -> BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, status, offset, EMPTY)
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            val address = safeAddress(device)
            val isCccd = descriptor.uuid == CLIENT_CONFIGURATION
            val validCccd = value.size == 2 && offset == 0 &&
                ((value[0].toInt() and 0xFF) == 0x00 ||
                    (value[0].toInt() and 0xFF) == 0x01 ||
                    (value[0].toInt() and 0xFF) == 0x02) &&
                value[1].toInt() == 0

            val status = when {
                preparedWrite -> BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED
                !isCccd -> BluetoothGatt.GATT_SUCCESS
                !validCccd -> BluetoothGatt.GATT_FAILURE
                else -> {
                    descriptor.value = value
                    val enabled = (value[0].toInt() and 0x01) == 1
                    when (descriptor.characteristic.uuid) {
                        REPORT -> {
                            if (enabled) {
                                inputNotificationsEnabled.add(address)
                                lastNotificationState = "input notifications enabled"
                                Log.i(TAG, "Input report notifications enabled by $address")
                            } else {
                                inputNotificationsEnabled.remove(address)
                                lastNotificationState = "input notifications disabled"
                                Log.i(TAG, "Input report notifications disabled by $address")
                            }
                            handler.post {
                                // Reset the queue when Windows changes its subscription.
                                notificationQueue.reset()
                                sendNextReport()
                            }
                            if (enabled) {
                                postStatus("Connected to Windows — BLE HID controller is ready")
                            }
                        }
                        BATTERY_LEVEL -> {
                            if (enabled) batteryNotificationsEnabled.add(address)
                            else batteryNotificationsEnabled.remove(address)
                        }
                    }
                    BluetoothGatt.GATT_SUCCESS
                }
            }

            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, status, offset, EMPTY)
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            // Serialize completion through the same peer-aware queue used for submissions.
            handler.post {
                val peer = safeAddress(device)
                val sent = notificationQueue.complete(
                    peer,
                    status == BluetoothGatt.GATT_SUCCESS
                )
                if (status == BluetoothGatt.GATT_SUCCESS && sent != null) {
                    successfulNotificationCount++
                    lastNotificationState = "last notification delivered"
                    if (successfulNotificationCount == 1L ||
                        successfulNotificationCount % 120L == 0L
                    ) {
                        Log.i(
                            TAG,
                            "HID input notifications delivered=" + successfulNotificationCount +
                                " lastReport=" + sent.joinToString("") { "%02X".format(it) }
                        )
                    }
                } else if (status != BluetoothGatt.GATT_SUCCESS) {
                    notificationFailureCount++
                    lastNotificationState = "notification callback error $status"
                    Log.w(TAG, "BLE HID notification failed: peer=$peer status=$status")
                } else {
                    Log.w(TAG, "Ignoring stale notification callback from peer=$peer")
                }
                handler.postDelayed({ sendNextReport() }, REPORT_PACING_MS)
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            negotiatedMtus[safeAddress(device)] = mtu.coerceAtLeast(DEFAULT_ATT_MTU)
            Log.i(TAG, "BLE GATT MTU changed to $mtu")
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            super.onServiceAdded(status, service)
            val current = serviceBeingAdded
            if (current == null || current.uuid != service.uuid) return

            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.i(TAG, "Added GATT service ${service.uuid}")
                serviceBeingAdded = null
                addServiceAttempts = 0
                handler.post { addNextService() }
            } else if (addServiceAttempts < MAX_SERVICE_ADD_ATTEMPTS) {
                Log.w(TAG, "Adding ${service.uuid} failed with GATT status $status; retrying")
                handler.postDelayed({ tryAddService(current) }, SERVICE_RETRY_MS)
            } else {
                Log.e(TAG, "Could not add GATT service ${service.uuid}: $status")
                stop()
                postStatus("Android could not register a required BLE HID service (GATT $status)")
            }
        }
    }

    private fun sendReadResponse(
        device: BluetoothDevice,
        requestId: Int,
        offset: Int,
        value: ByteArray
    ) {
        val server = gattServer ?: return
        if (offset < 0 || offset > value.size) {
            server.sendResponse(
                device,
                requestId,
                BluetoothGatt.GATT_INVALID_OFFSET,
                offset.coerceAtLeast(0),
                EMPTY
            )
            return
        }
        val mtu = negotiatedMtus[safeAddress(device)] ?: DEFAULT_ATT_MTU
        val remaining = GattReadResponseChunker.chunk(value, offset, mtu)
        server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, remaining)
    }

    private fun sendNextReport() {
        // Keep report selection and submission serialized on the handler thread.
        if (Looper.myLooper() != handler.looper) {
            handler.post { sendNextReport() }
            return
        }
        if (!started) return
        val device = connectedDevices.entries
            .firstOrNull { inputNotificationsEnabled.contains(it.key) }
            ?.value ?: return
        val server = gattServer ?: return
        val characteristic = inputReportCharacteristic ?: return
        val peer = safeAddress(device)

        // reserve() marks the report in-flight before calling Android, so a fast
        // onNotificationSent callback cannot race an unreserved report.
        val report = notificationQueue.reserve(latestReport, peer) ?: return
        val accepted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, characteristic, false, report) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.setValue(report)
                @Suppress("DEPRECATION")
                server.notifyCharacteristicChanged(device, characteristic, false)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "HID notification was blocked by Bluetooth security", e)
            false
        } catch (e: RuntimeException) {
            Log.e(TAG, "HID notification failed", e)
            false
        }

        if (!accepted) {
            notificationFailureCount++
            lastNotificationState = "notifyCharacteristicChanged rejected"
            // Rejected submissions have no onNotificationSent completion callback.
            notificationQueue.reject(peer, report)
            handler.postDelayed({ sendNextReport() }, FAILED_REPORT_RETRY_MS)
        } else {
            notificationSubmissionCount++
            lastNotificationState = "notification submitted"
            Log.v(TAG, "Submitted HID input report " +
                report.joinToString("") { "%02X".format(it) })
        }
    }

    private fun encodeReport(state: GamepadState): ByteArray =
        if (xinputExperimental) XInputBleReport.encode(state) else GamepadReport.encode(state)

    private fun activeReportMap(): ByteArray =
        if (xinputExperimental) XInputSeriesXDescriptor.reportMap() else BleHidDescriptor.reportMap()

    private fun deviceSerialNumber(): String =
        // The Series X reference profile uses this captured serial for Windows driver matching.
        // It is retained only in this explicitly non-distributable interoperability experiment.
        if (xinputExperimental) "3039373130303637313034303231" else "POCKETPAD-BLE-01"

    private fun devicePnpId(): ByteArray =
        if (xinputExperimental) {
            // Experimental Windows Xbox driver interoperability test identity.
            XInputSeriesXDescriptor.pnpId()
        } else {
            byteArrayOf(0x01, 0xFF.toByte(), 0xFF.toByte(), 0x01, 0x00, 0x01, 0x00)
        }

    private fun requestBondIfNeeded(device: BluetoothDevice) {
        try {
            when (device.bondState) {
                BluetoothDevice.BOND_NONE -> {
                    val address = safeAddress(device)
                    if (bondRequests.add(address)) {
                        Log.i(TAG, "Requesting BLE bond with Windows host $address")
                        val accepted = device.createBond()
                        if (!accepted) {
                            Log.w(TAG, "createBond returned false for $address; waiting for host pairing")
                            bondRequests.remove(address)
                        }
                    }
                }
                BluetoothDevice.BOND_BONDING, BluetoothDevice.BOND_BONDED -> Unit
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not request BLE bonding", e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not request BLE bonding", e)
        }
    }

    private fun postStatus(message: String) {
        handler.post { statusListener(message) }
    }

    private fun safeAddress(device: BluetoothDevice): String = try {
        device.address
    } catch (_: SecurityException) {
        "unknown"
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val currentAdvertiser = advertiser
        if (advertising && currentAdvertiser != null) {
            try {
                currentAdvertiser.stopAdvertising(advertiseCallback)
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop BLE advertising", e)
            }
        }
        advertising = false
        try {
            gattServer?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Could not close BLE GATT server", e)
        }
        gattServer = null
        advertiser = null
        inputReportCharacteristic = null
        outputReportCharacteristic = null
        serviceBeingAdded = null
        pendingServices.clear()
        connectedDevices.clear()
        inputNotificationsEnabled.clear()
        batteryNotificationsEnabled.clear()
        bondRequests.clear()
        negotiatedMtus.clear()
        notificationQueue.reset()
        successfulNotificationCount = 0L
        notificationSubmissionCount = 0L
        notificationFailureCount = 0L
        lastNotificationState = "not subscribed"
        started = false
        restoreAdapterName()
    }

    private fun restoreAdapterName() {
        val oldName = originalAdapterName ?: return
        try {
            adapter?.name = oldName
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore original Bluetooth name", e)
        }
        originalAdapterName = null
    }

    private companion object {
        const val TAG = "PocketPad-BLE-HID"
        const val DEVICE_NAME = "PocketPad BLE Gamepad"
        const val XINPUT_EXPERIMENTAL_DEVICE_NAME = "Xbox Wireless Controller"

        const val MAX_SERVICE_ADD_ATTEMPTS = 4
        const val SERVICE_RETRY_MS = 250L
        const val REPORT_PACING_MS = 7L
        const val FAILED_REPORT_RETRY_MS = 50L
        const val DEFAULT_ATT_MTU = 23

        val EMPTY = byteArrayOf()
        val HID_INFORMATION_VALUE = byteArrayOf(0x11, 0x01, 0x00, 0x02)

        val HID_SERVICE: UUID = UUID.fromString("00001812-0000-1000-8000-00805F9B34FB")
        val DEVICE_INFORMATION_SERVICE: UUID = UUID.fromString("0000180A-0000-1000-8000-00805F9B34FB")
        val BATTERY_SERVICE: UUID = UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")

        val HID_INFORMATION: UUID = UUID.fromString("00002A4A-0000-1000-8000-00805F9B34FB")
        val REPORT_MAP: UUID = UUID.fromString("00002A4B-0000-1000-8000-00805F9B34FB")
        val HID_CONTROL_POINT: UUID = UUID.fromString("00002A4C-0000-1000-8000-00805F9B34FB")
        val REPORT: UUID = UUID.fromString("00002A4D-0000-1000-8000-00805F9B34FB")
        val MANUFACTURER_NAME: UUID = UUID.fromString("00002A29-0000-1000-8000-00805F9B34FB")
        val MODEL_NUMBER: UUID = UUID.fromString("00002A24-0000-1000-8000-00805F9B34FB")
        val SERIAL_NUMBER: UUID = UUID.fromString("00002A25-0000-1000-8000-00805F9B34FB")
        val PNP_ID: UUID = UUID.fromString("00002A50-0000-1000-8000-00805F9B34FB")
        val BATTERY_LEVEL: UUID = UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")

        val REPORT_REFERENCE: UUID = UUID.fromString("00002908-0000-1000-8000-00805F9B34FB")
        val CLIENT_CONFIGURATION: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
    }
}
