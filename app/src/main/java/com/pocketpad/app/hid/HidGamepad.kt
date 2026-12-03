package com.pocketpad.app.hid

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.pocketpad.app.input.GamepadState
import java.util.concurrent.Executor

/** Manages HID profile acquisition, app registration and the gamepad report stream. */
class HidGamepad(
    private val context: Context,
    private val executor: Executor,
    private val listener: Listener
) {
    interface Listener { fun onStatus(message: String) }

    private val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = manager?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private val connectionPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var pendingConnect: BluetoothDevice? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var registered = false
    private var connected = false
    private var starting = false
    private var profilePending = false
    private var registrationPending = false
    private var attemptId = 0

    private var profileTimeout: Runnable? = null
    private var registrationTimeout: Runnable? = null
    private var lastReport: ByteArray? = null
    private var latestReport = GamepadReport.encode(GamepadState())
    private var retryScheduled = false
    private var retries = 0
    private var reportFailureShown = false
    private var connectedAtElapsedMs = 0L
    private var virtualCableUnplugSeen = false

    fun start() {
        if (starting) return
        if (registered && hidDevice != null) return
        if (hidDevice != null) closeProxy(unregister = false)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            listener.onStatus("Bluetooth gamepad mode requires Android 9 or newer")
            return
        }
        val bt = adapter
        if (bt == null) {
            listener.onStatus("This phone does not expose a Bluetooth adapter")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            listener.onStatus("Allow Nearby devices / Bluetooth permission, then tap Pair / Retry")
            return
        }
        val enabled = try {
            bt.isEnabled
        } catch (e: SecurityException) {
            Log.e(TAG, "Bluetooth state check denied", e)
            listener.onStatus("Android denied Bluetooth access — grant Nearby devices permission")
            return
        }
        if (!enabled) {
            listener.onStatus("Bluetooth is off — turn it on, then tap Pair / Retry")
            return
        }

        val attempt = ++attemptId
        starting = true
        profilePending = true
        registrationPending = false
        listener.onStatus("Requesting Android Bluetooth HID profile…")
        Log.i(TAG, "attempt " + attempt + ": getProfileProxy(HID_DEVICE)")

        val serviceListener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (attempt != attemptId) {
                    try { bt.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                    return
                }
                cancelProfileTimeout()
                profilePending = false

                if (profile != BluetoothProfile.HID_DEVICE || proxy !is BluetoothHidDevice) {
                    Log.e(TAG, "Unexpected Bluetooth profile callback: profile=" + profile +
                        ", class=" + proxy.javaClass.name)
                    try { bt.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                    failAttempt(attempt, "Android returned an unexpected Bluetooth profile. HID Device mode is unavailable.")
                    return
                }

                hidDevice = proxy
                Log.i(TAG, "HID_DEVICE proxy acquired")
                listener.onStatus("Android HID profile is available — registering gamepad…")
                register(proxy, attempt)
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile != BluetoothProfile.HID_DEVICE || attempt != attemptId) return
                Log.w(TAG, "HID_DEVICE profile disconnected")
                attemptId++
                cancelStartupTimeouts()
                starting = false
                profilePending = false
                registrationPending = false
                registered = false
                connected = false
                host = null
                hidDevice = null
                lastReport = null
                handler.removeCallbacksAndMessages(null)
                retryScheduled = false
                listener.onStatus("Android Bluetooth HID service disconnected — toggle Bluetooth and retry")
            }
        }

        val accepted = try {
            bt.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
        } catch (e: SecurityException) {
            Log.e(TAG, "getProfileProxy permission failure", e)
            failAttempt(attempt, "Android blocked access to the HID profile. Grant Nearby devices permission.")
            return
        } catch (e: RuntimeException) {
            Log.e(TAG, "getProfileProxy failed", e)
            failAttempt(attempt, "Could not request Android's Bluetooth HID profile")
            return
        }

        Log.i(TAG, "getProfileProxy returned " + accepted)
        if (!accepted) {
            failAttempt(attempt, "Android Bluetooth refused the HID Device profile request. This phone may not support controller mode.")
            return
        }

        val timeout = Runnable {
            if (attempt == attemptId && starting && profilePending && hidDevice == null) {
                Log.e(TAG, "Timed out waiting for HID_DEVICE proxy")
                failAttempt(attempt, "No Android HID Device profile response. This phone's Bluetooth firmware may not support acting as a gamepad.")
            }
        }
        profileTimeout = timeout
        handler.postDelayed(timeout, PROFILE_TIMEOUT_MS)
    }

    private fun register(device: BluetoothHidDevice, attempt: Int) {
        if (attempt != attemptId) return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "PocketPad Controller",
            "Android wireless gamepad",
            "PocketPad",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD,
            HidDescriptor.GAMEPAD
        )

        registrationPending = true
        listener.onStatus("HID profile connected — asking Android to register the controller…")
        Log.i(TAG, "Calling registerApp; descriptor length=" + HidDescriptor.GAMEPAD.size)

        val accepted = try {
            device.registerApp(sdp, null, null, executor, createCallback(attempt))
        } catch (e: SecurityException) {
            Log.e(TAG, "registerApp permission failure", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "registerApp argument/descriptor failure", e)
            false
        } catch (e: RuntimeException) {
            Log.e(TAG, "registerApp runtime failure", e)
            false
        }

        Log.i(TAG, "registerApp returned " + accepted)
        if (!accepted) {
            registrationPending = false
            failAttempt(attempt, "Android rejected controller registration. Close other HID/gamepad apps and retry.")
            return
        }

        listener.onStatus("Android accepted the request — waiting for registration confirmation…")
        val timeout = Runnable {
            if (attempt == attemptId && registrationPending) {
                Log.e(TAG, "Timed out waiting for onAppStatusChanged(registered=true)")
                failAttempt(attempt, "Android did not confirm gamepad registration. Restart Bluetooth and retry; this may be a phone firmware limitation.")
            }
        }
        registrationTimeout = timeout
        handler.postDelayed(timeout, REGISTRATION_TIMEOUT_MS)
    }

    private fun createCallback(attempt: Int) = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            if (attempt != attemptId) return
            cancelRegistrationTimeout()
            registrationPending = false
            starting = false
            val wasRegistered = registered
            registered = isRegistered
            connected = false
            host = pluggedDevice
            lastReport = null
            Log.i(TAG, "onAppStatusChanged registered=" + isRegistered +
                ", hostPresent=" + (pluggedDevice != null))

            if (!isRegistered) {
                host = null
                listener.onStatus(
                    if (wasRegistered) "Android removed HID registration — keep PocketPad open and retry"
                    else "Android did not register the gamepad. Close other HID apps and retry."
                )
                return
            }

            val queuedHost = pendingConnect
            pendingConnect = null
            if (queuedHost != null) {
                connectTo(queuedHost)
                return
            }

            if (pluggedDevice == null) {
                if (reconnectLastDevice()) return
                listener.onStatus(
                    "Controller ready — pair with Windows once; PocketPad will then connect automatically"
                )
                return
            }

            val state = try {
                hidDevice?.getConnectionState(pluggedDevice) ?: BluetoothProfile.STATE_DISCONNECTED
            } catch (e: SecurityException) {
                Log.w(TAG, "getConnectionState denied", e)
                BluetoothProfile.STATE_DISCONNECTED
            }
            if (state == BluetoothProfile.STATE_CONNECTED) {
                markConnected(pluggedDevice)
            } else {
                listener.onStatus("Controller registered — connecting to " + safeName(pluggedDevice) + "…")
                val connectAccepted = try {
                    hidDevice?.connect(pluggedDevice) == true
                } catch (e: Exception) {
                    Log.e(TAG, "connect failed", e)
                    false
                }
                Log.i(TAG, "connect returned " + connectAccepted)
                if (!connectAccepted) {
                    listener.onStatus("Controller registered, but Windows connection request failed — remove old pairing and pair again")
                }
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (attempt != attemptId) return
            val peer = device?.let { safeName(it) } ?: "unknown host"
            Log.i(TAG, "onConnectionStateChanged peer=" + peer +
                " state=" + state + " registered=" + registered +
                " virtualCableUnplugSeen=" + virtualCableUnplugSeen)
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> if (registered) markConnected(device)
                BluetoothProfile.STATE_CONNECTING -> {
                    if (device != null) {
                        host = device
                        listener.onStatus("Connecting to " + safeName(device) + "…")
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (device == null || device == host) {
                        val duration = if (connectedAtElapsedMs > 0L) {
                            (SystemClock.elapsedRealtime() - connectedAtElapsedMs).coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        connectedAtElapsedMs = 0L
                        connected = false
                        lastReport = null
                        if (device != null) host = device
                        val reason = when {
                            virtualCableUnplugSeen ->
                                "Windows sent Virtual Cable Unplug"
                            duration > 0L ->
                                "HID link dropped after " + duration + " ms"
                            else ->
                                "HID link disconnected before the connected state was confirmed"
                        }
                        virtualCableUnplugSeen = false
                        Log.w(TAG, reason + "; androidRegistered=" + registered +
                            "; peer=" + peer)
                        listener.onStatus(
                            reason + "; Android registration is " +
                                (if (registered) "still active" else "no longer active") +
                                ". Tap Pair / Retry to reconnect."
                        )
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            if (attempt != attemptId) return
            val hid = hidDevice ?: return
            val requestedId = id.toInt() and 0xFF
            Log.i(TAG, "GET_REPORT peer=" + (device?.let { safeName(it) } ?: "unknown") +
                " type=" + (type.toInt() and 0xFF) +
                " id=" + requestedId +
                " requestedBufferSize=" + bufferSize +
                " descriptorDataLength=" + GamepadReport.LENGTH)
            try {
                if (type == BluetoothHidDevice.REPORT_TYPE_INPUT &&
                    (requestedId == 0 || requestedId == GamepadReport.REPORT_ID)
                ) {
                    // Android's API contract requires a response at least as large as
                    // the host-requested buffer. The report descriptor still defines
                    // the meaningful first GamepadReport.LENGTH bytes; pad any extra
                    // response bytes with zeroes for a larger control-transfer request.
                    val responseLength = maxOf(GamepadReport.LENGTH, bufferSize)
                    if (responseLength > MAX_GET_REPORT_BUFFER) {
                        Log.e(TAG, "GET_REPORT requested an unreasonable buffer size=" + responseLength)
                        return
                    }
                    val response = ByteArray(responseLength)
                    latestReport.copyInto(response, endIndex = minOf(latestReport.size, response.size))
                    val accepted = hid.replyReport(
                        device, type, GamepadReport.REPORT_ID.toByte(), response
                    )
                    Log.i(TAG, "GET_REPORT reply accepted=" + accepted +
                        " responseLength=" + response.size)
                    if (!accepted) {
                        listener.onStatus("Windows requested controller data, but Android rejected the HID report reply")
                    }
                } else {
                    Log.w(TAG, "Unsupported GET_REPORT type/id: type=" +
                        (type.toInt() and 0xFF) + " id=" + requestedId)
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "GET_REPORT reply denied", e)
            } catch (e: RuntimeException) {
                Log.e(TAG, "GET_REPORT reply failed", e)
            }
        }

        override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
            if (attempt != attemptId) return
            val mode = protocol.toInt() and 0xFF
            Log.i(TAG, "SET_PROTOCOL peer=" + (device?.let { safeName(it) } ?: "unknown") +
                " protocol=" + mode +
                " (0=boot, 1=report); gamepad descriptor uses report protocol")
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            if (attempt != attemptId) return
            Log.i(TAG, "SET_REPORT peer=" + (device?.let { safeName(it) } ?: "unknown") +
                " type=" + (type.toInt() and 0xFF) +
                " id=" + (id.toInt() and 0xFF) +
                " length=" + (data?.size ?: 0))
            try {
                hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
            } catch (e: SecurityException) {
                Log.w(TAG, "SET_REPORT reply denied", e)
            }
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            if (attempt != attemptId) return
            if (device == null || device == host) {
                virtualCableUnplugSeen = true
                connected = false
                connectedAtElapsedMs = 0L
                lastReport = null
                if (device != null) host = device
                Log.e(TAG, "Virtual Cable Unplug received from " +
                    (device?.let { safeName(it) } ?: "unknown Windows host"))
                listener.onStatus(
                    "Windows sent HID Virtual Cable Unplug. The PC removed the controller profile; " +
                        "remove its saved PocketPad pairing and pair it again."
                )
            }
        }
    }

    private fun markConnected(device: BluetoothDevice?) {
        host = device ?: host
        host?.let { connectionPrefs.edit().putString(KEY_LAST_HOST, it.address).apply() }
        pendingConnect = null
        connected = true
        connectedAtElapsedMs = SystemClock.elapsedRealtime()
        virtualCableUnplugSeen = false
        lastReport = null
        retries = 0
        reportFailureShown = false
        listener.onStatus("Connected to " + (host?.let { safeName(it) } ?: "PC"))
        if (!trySend(latestReport)) scheduleRetry() else lastReport = latestReport.copyOf()
    }

    private fun failAttempt(attempt: Int, message: String) {
        if (attempt != attemptId) return
        Log.e(TAG, "HID startup failed: " + message)
        attemptId++ // Reject late callbacks from this attempt.
        cancelStartupTimeouts()
        starting = false
        profilePending = false
        registrationPending = false
        registered = false
        connected = false
        host = null
        lastReport = null
        closeProxy(unregister = true)
        listener.onStatus(message)
    }

    private fun closeProxy(unregister: Boolean) {
        val proxy = hidDevice
        hidDevice = null
        if (proxy == null) return
        if (unregister) {
            try { proxy.unregisterApp() } catch (e: Exception) {
                Log.w(TAG, "unregisterApp cleanup failed", e)
            }
        }
        try { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy) } catch (e: Exception) {
            Log.w(TAG, "closeProfileProxy failed", e)
        }
    }

    private fun cancelProfileTimeout() {
        profileTimeout?.let(handler::removeCallbacks)
        profileTimeout = null
    }

    private fun cancelRegistrationTimeout() {
        registrationTimeout?.let(handler::removeCallbacks)
        registrationTimeout = null
    }

    private fun cancelStartupTimeouts() {
        cancelProfileTimeout()
        cancelRegistrationTimeout()
    }

    fun isRegistered(): Boolean = registered && hidDevice != null

    /** Return paired Bluetooth hosts so the user can select the Windows PC once. */
    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<BluetoothDevice> = try {
        adapter?.bondedDevices?.toList() ?: emptyList()
    } catch (e: SecurityException) {
        Log.w(TAG, "bondedDevices permission denied", e)
        emptyList()
    }

    /** Reconnect to the last selected / connected host after registration or app restart. */
    @SuppressLint("MissingPermission")
    fun reconnectLastDevice(): Boolean {
        val address = connectionPrefs.getString(KEY_LAST_HOST, null) ?: return false
        val device = pairedDevices().firstOrNull { it.address.equals(address, ignoreCase = true) }
        if (device == null) {
            connectionPrefs.edit().remove(KEY_LAST_HOST).apply()
            return false
        }
        return connectTo(device)
    }

    /**
     * Android HID is the peripheral side. After Windows bonds as a phone, the phone must
     * initiate the HID profile connection to that already-bonded host.
     */
    @SuppressLint("MissingPermission")
    fun connectTo(device: BluetoothDevice): Boolean {
        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            listener.onStatus("Pair this PC with the phone in Windows Bluetooth settings first")
            return false
        }
        connectionPrefs.edit().putString(KEY_LAST_HOST, device.address).apply()

        if (!isRegistered()) {
            pendingConnect = device
            if (!starting) start()
            listener.onStatus("PC paired — preparing controller connection to " + safeName(device) + "…")
            return true
        }

        val hid = hidDevice ?: run {
            pendingConnect = device
            start()
            return true
        }
        val state = try {
            hid.getConnectionState(device)
        } catch (e: SecurityException) {
            Log.e(TAG, "getConnectionState denied", e)
            listener.onStatus("Bluetooth permission was denied while checking the PC connection")
            return false
        }
        if (state == BluetoothProfile.STATE_CONNECTED) {
            markConnected(device)
            return true
        }
        if (state == BluetoothProfile.STATE_CONNECTING) {
            host = device
            listener.onStatus("Connecting to " + safeName(device) + "…")
            return true
        }

        host = device
        connected = false
        lastReport = null
        listener.onStatus("Connecting to " + safeName(device) + "…")
        val accepted = try {
            hid.connect(device)
        } catch (e: SecurityException) {
            Log.e(TAG, "HID connect permission failure", e)
            false
        } catch (e: RuntimeException) {
            Log.e(TAG, "HID connect failed", e)
            false
        }
        Log.i(TAG, "connect(" + safeName(device) + ") returned " + accepted)
        if (!accepted) {
            listener.onStatus(
                "Android could not start the PC connection. Remove the old Windows pairing and pair again."
            )
        }
        return accepted
    }

    fun send(state: GamepadState) {
        val report = GamepadReport.encode(state)
        latestReport = report
        if (!registered || !connected) return
        if (report.contentEquals(lastReport ?: EMPTY)) return

        if (trySend(report)) {
            lastReport = report.copyOf()
            retries = 0
            reportFailureShown = false
        } else {
            lastReport = null
            scheduleRetry()
        }
    }

    @SuppressLint("MissingPermission")
    private fun trySend(report: ByteArray): Boolean {
        val device = host ?: return false
        val hid = hidDevice ?: return false
        return try {
            val accepted = hid.sendReport(device, GamepadReport.REPORT_ID, report)
            if (!accepted) Log.w(TAG, "sendReport returned false")
            accepted
        } catch (e: SecurityException) {
            Log.e(TAG, "sendReport permission failure", e)
            false
        } catch (e: IllegalStateException) {
            Log.e(TAG, "sendReport failed", e)
            false
        }
    }

    private fun scheduleRetry() {
        if (retryScheduled) return
        if (retries >= MAX_RETRIES) {
            if (!reportFailureShown) {
                reportFailureShown = true
                listener.onStatus("PC connected, but Android is rejecting gamepad reports — check Bluetooth HID support")
                Log.e(TAG, "sendReport failed after " + MAX_RETRIES + " retries")
            }
            return
        }
        retryScheduled = true
        retries++
        handler.postDelayed({
            retryScheduled = false
            if (!registered || !connected) return@postDelayed
            val report = latestReport
            if (report.contentEquals(lastReport ?: EMPTY)) return@postDelayed
            if (trySend(report)) {
                lastReport = report.copyOf()
                retries = 0
                reportFailureShown = false
            } else {
                scheduleRetry()
            }
        }, RETRY_DELAY_MS)
    }

    fun stop() {
        attemptId++
        cancelStartupTimeouts()
        handler.removeCallbacksAndMessages(null)
        retryScheduled = false
        starting = false
        profilePending = false
        registrationPending = false
        registered = false
        connected = false
        host = null
        lastReport = null
        closeProxy(unregister = true)
    }

    @SuppressLint("MissingPermission")
    private fun safeName(device: BluetoothDevice): String = try {
        device.name ?: "PC"
    } catch (e: SecurityException) {
        "PC"
    }

    private companion object {
        const val TAG = "HidGamepad"
        const val PREFS_NAME = "pocketpad_hid_connection"
        const val KEY_LAST_HOST = "last_host_address"
        const val PROFILE_TIMEOUT_MS = 12_000L
        const val REGISTRATION_TIMEOUT_MS = 12_000L
        const val MAX_RETRIES = 5
        const val RETRY_DELAY_MS = 25L
        val EMPTY = ByteArray(0)
    }
}
