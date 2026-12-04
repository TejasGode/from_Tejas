package com.pocketpad.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.pocketpad.app.input.GamepadState
import com.pocketpad.app.hid.GamepadReport
import com.pocketpad.app.hid.XInputBleReport
import com.pocketpad.app.service.HidService
import com.pocketpad.app.ui.GamepadView
import com.pocketpad.app.ui.Skin

class MainActivity : Activity() {

    private lateinit var gamepadView: GamepadView
    private lateinit var statusText: TextView
    private lateinit var skinButton: Button
    private lateinit var customizeButton: Button
    private lateinit var inputDebugText: TextView

    private var skin = Skin.XBOX

    private val handler = Handler(Looper.getMainLooper())
    private var lastSendAt = 0L
    private var sendScheduled = false
    private var latestState: GamepadState? = null
    private var inputEventCount = 0L
    private var inputStateSummary = "UI events=0 live: waiting for input"
    private var lastActiveInputSummary = "Last active report: none"

    private val refreshInputDiagnostics = Runnable {
        if (!::inputDebugText.isInitialized || !BuildConfig.XINPUT_EXPERIMENTAL) return@Runnable
        val transport = ControllerHub.gamepad?.diagnosticSnapshot() ?: "BLE service: starting"
        inputDebugText.text = "$inputStateSummary\n$lastActiveInputSummary\n$transport"
    }

    private val bluetoothPermissions: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            emptyArray()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        setContentView(R.layout.activity_main)

        gamepadView = findViewById(R.id.gamepadView)
        statusText = findViewById(R.id.statusText)
        inputDebugText = findViewById(R.id.inputDebugText)
        inputDebugText.visibility = if (BuildConfig.XINPUT_EXPERIMENTAL) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.xinputExperimentalWarning).visibility =
            if (BuildConfig.XINPUT_EXPERIMENTAL) View.VISIBLE else View.GONE
        skinButton = findViewById(R.id.skinButton)
        customizeButton = findViewById(R.id.customizeButton)
        val pairButton = findViewById<Button>(R.id.pairButton)

        skin = if (getPreferences(MODE_PRIVATE).getBoolean(SKIN_PS_PREF, false)) {
            Skin.PLAYSTATION
        } else {
            Skin.XBOX
        }
        skinButton.setText(
            if (skin == Skin.XBOX) R.string.skin_xbox else R.string.skin_playstation
        )
        gamepadView.skin = skin
        gamepadView.restoreLayout(getPreferences(MODE_PRIVATE).getString(LAYOUT_PREF, null))
        gamepadView.onStateChanged = { state ->
            inputEventCount++
            val report = if (BuildConfig.XINPUT_EXPERIMENTAL) {
                XInputBleReport.encode(state)
            } else {
                GamepadReport.encode(state)
            }
            val hex = report.joinToString(" ") { "%02X".format(it) }
            inputStateSummary = "UI events=$inputEventCount live=${report.size}B: $hex"
            val isActive = state.buttons.any { it } ||
                state.hat != GamepadState.HAT_NEUTRAL ||
                state.leftX != GamepadState.CENTER ||
                state.leftY != GamepadState.CENTER ||
                state.rightX != GamepadState.CENTER ||
                state.rightY != GamepadState.CENTER ||
                state.leftTrigger > 0 || state.rightTrigger > 0
            if (isActive) {
                lastActiveInputSummary = "Last active=${report.size}B: $hex"
            }
            handler.removeCallbacks(refreshInputDiagnostics)
            handler.post(refreshInputDiagnostics)
            handler.postDelayed(refreshInputDiagnostics, 160L)
            queueSend(state)
        }
        gamepadView.onLayoutChanged = { layout ->
            getPreferences(MODE_PRIVATE).edit().putString(LAYOUT_PREF, layout).apply()
        }

        skinButton.setOnClickListener {
            skin = if (skin == Skin.XBOX) Skin.PLAYSTATION else Skin.XBOX
            gamepadView.skin = skin
            skinButton.setText(
                if (skin == Skin.XBOX) R.string.skin_xbox else R.string.skin_playstation
            )
            getPreferences(MODE_PRIVATE).edit()
                .putBoolean(SKIN_PS_PREF, skin == Skin.PLAYSTATION)
                .apply()
        }

        customizeButton.setOnClickListener {
            gamepadView.customizeMode = !gamepadView.customizeMode
            customizeButton.setText(
                if (gamepadView.customizeMode) R.string.done else R.string.customize
            )
        }

        findViewById<Button>(R.id.resetButton).setOnClickListener {
            gamepadView.resetLayout()
        }

        pairButton.setOnClickListener { pair() }

        if (hasBluetoothPermissions()) {
            startController()
        } else {
            statusText.setText(R.string.status_permissions)
            requestPermissions(bluetoothPermissions, REQUEST_PERMISSIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        ControllerHub.setStatusListener { message -> showStatus(message) }
        if (hasBluetoothPermissions()) {
            ensureService()
        }
    }

    override fun onPause() {
        // Never leave a button or stick held on the PC while we are not on screen.
        gamepadView.releaseAll()
        ControllerHub.setStatusListener(null)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (isFinishing) {
            stopService(Intent(this, HidService::class.java))
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_PERMISSIONS) return
        if (hasBluetoothPermissions()) {
            startController()
        } else {
            statusText.setText(R.string.status_permissions)
            Toast.makeText(this, R.string.status_permissions, Toast.LENGTH_LONG).show()
            // After "Don't allow" twice Android stops showing the dialog; send them to Settings.
            val blocked = bluetoothPermissions.any {
                checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED &&
                    !shouldShowRequestPermissionRationale(it)
            }
            if (blocked) openAppSettings()
        }
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null))
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not open app settings", e)
        }
    }

    private fun startController() {
        statusText.setText(R.string.status_starting)
        ensureService()
        maybeRequestNotifications()
    }

    private fun ensureService() {
        try {
            HidService.ensureStarted(this)
        } catch (e: Exception) {
            Log.e(TAG, "Could not start controller service", e)
            statusText.text = "Could not start the controller service"
        }
    }

    private fun pair() {
        if (!hasBluetoothPermissions()) {
            requestPermissions(bluetoothPermissions, REQUEST_PERMISSIONS)
            return
        }
        ensureService()
        val controller = ControllerHub.gamepad
        if (controller == null) {
            statusText.text = "Starting the BLE controller service…"
            return
        }

        // BLE HID peripherals advertise their GATT HID service. Windows initiates
        // the secure connection and performs bonding from its Bluetooth settings.
        controller.start()
        val advertisedName = if (BuildConfig.XINPUT_EXPERIMENTAL) {
            "Xbox Wireless Controller"
        } else {
            "PocketPad BLE Gamepad"
        }
        statusText.text =
            "$advertisedName is being advertised. On Windows: Settings → Bluetooth & devices → Add device → Bluetooth → $advertisedName."
    }

    private fun maybeRequestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        }
    }

    private fun hasBluetoothPermissions(): Boolean = bluetoothPermissions.all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun queueSend(state: GamepadState) {
        latestState = state
        val now = SystemClock.uptimeMillis()
        val wait = MIN_SEND_INTERVAL_MS - (now - lastSendAt)
        if (wait <= 0) {
            lastSendAt = now
            ControllerHub.gamepad?.send(state)
        } else if (!sendScheduled) {
            sendScheduled = true
            handler.postDelayed({
                sendScheduled = false
                val pending = latestState ?: return@postDelayed
                lastSendAt = SystemClock.uptimeMillis()
                ControllerHub.gamepad?.send(pending)
            }, wait)
        }
    }

    private fun showStatus(message: String) {
        statusText.text = message
        if (BuildConfig.XINPUT_EXPERIMENTAL) {
            handler.removeCallbacks(refreshInputDiagnostics)
            handler.post(refreshInputDiagnostics)
        }
        statusText.setTextColor(
            if (message.startsWith("Connected") || message.contains("BLE HID controller is ready")) {
                0xFF7CE38B.toInt()
            } else {
                0xFFE8F0F8.toInt()
            }
        )
    }

    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
    }

    private companion object {
        const val TAG = "MainActivity"
        const val REQUEST_PERMISSIONS = 100
        const val REQUEST_NOTIFICATIONS = 101
        const val SKIN_PS_PREF = "skin_playstation"
        const val MIN_SEND_INTERVAL_MS = 8L
        const val LAYOUT_PREF = "custom_gamepad_layout"
    }
}
