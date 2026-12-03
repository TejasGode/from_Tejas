# PocketPad

Turn an Android phone into a Bluetooth LE gamepad for Windows using the standard
**HID over GATT Profile (HOGP)**. The phone advertises a HID service; Windows pairs
with it and uses its built-in Bluetooth LE HID driver. No Windows receiver application
or third-party driver is required for generic HID input.

This BLE transport does not call Android's Classic Bluetooth
`BluetoothHidDevice.registerApp()`, which can fail to complete registration on some
Android firmware.

> Test build: Android application ID `com.tejas.pocketpadtest`. Bluetooth LE device
> name: **PocketPad BLE Gamepad**.

## Requirements

- Android 9+ (API 28+) with Bluetooth LE peripheral advertising and GATT server support.
- Windows 8 or later with Bluetooth LE; Windows 11 includes HOGP support.
- Grant **Nearby devices** permission when asked.
- Keep PocketPad open while pairing and playing. The foreground service keeps the
  GATT HID service and BLE advertising alive.

## Connect to Windows

1. Uninstall older PocketPad test builds and remove the old **PocketPad Controller**
   or phone pairing from Windows Bluetooth settings. This build uses BLE HOGP instead
   of the previous Classic Bluetooth HID profile.
2. Install the latest v8 APK and open PocketPad. Grant Nearby devices permission.
3. The status should say **PocketPad BLE Gamepad is discoverable**.
4. On Windows, open **Settings → Bluetooth & devices → Add device → Bluetooth**.
5. Select **PocketPad BLE Gamepad**. Accept the pairing prompt on the phone/PC if shown.
6. Wait for PocketPad to show **Connected to Windows — BLE HID controller is ready**.
7. Press `Win + R`, enter `joy.cpl`, select the gamepad, and open **Properties → Test**.

The phone is the BLE peripheral and Windows is the central. Windows initiates the
connection and bonding; PocketPad does not open the old Classic Bluetooth discoverable
dialog.

## Controls

| Phone control | Gamepad |
| --- | --- |
| Left stick / right stick | Analog sticks (tap a stick for L3/R3) |
| D-pad | Hat switch |
| A/B/X/Y or ✕/○/□/△ | Face buttons |
| LB/RB or L1/R1 | Shoulders |
| LT/RT or L2/R2 | Combined centered Z trigger axis |
| View/Share, Menu/Options | Back / Start |
| Guide/PS | Guide / PS |
| Xbox / PS button (top bar) | Switch skin |

The BLE HID Report Map follows Microsoft's documented default gamepad usage order: 16 buttons, a hat switch, X/Y for the left stick, Rx/Ry for the right stick, and one 16-bit combined LT/RT Z axis. Touch-to-axis, D-pad, trigger, report-layout and notification-queue logic are covered by JVM unit tests. The report is sent through the HOGP Input Report
characteristic after Windows enables its notification descriptor.

## Build

Nothing needs to be installed locally: the Android SDK lives in GitHub Actions.

### GitHub Codespaces

Open the repository in a Codespace, then:

```bash
gradle testDebugUnitTest
gradle assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

### GitHub Actions

The PocketPad BLE HOGP validation branch runs touch-mapping, report-encoding, HID-descriptor and BLE notification-queue unit tests before assembling the APK.

## Compatibility notes

- **Generic HID, not native XInput.** Windows receives a standard Bluetooth LE HID
  gamepad. Steam Input, SDL-based games and emulators commonly support generic HID.
  Some games that accept only XInput may need Steam Input or another compatible
  translation layer.
- **Trigger trade-off.** The gamepad uses one centered Z axis for LT minus RT, matching
  the selected Windows-compatible generic gamepad mapping. Pressing both equally
  returns the axis to center.
- **Hardware support matters.** Android must expose BLE peripheral advertising and
  GATT server support. PocketPad reports a capability error instead of pretending to
  connect if the phone Bluetooth chipset/firmware does not provide these features.
- **No Wi-Fi receiver.** This build uses Bluetooth LE directly; it does not need a
  Windows companion application.

## Troubleshooting

- **PocketPad BLE Gamepad does not appear on Windows:** confirm Bluetooth is on,
  Nearby devices permission is granted, and PocketPad says it is advertising. Remove
  stale Classic PocketPad pairings from Windows before scanning again.
- **Windows pairs but the controller is not ready:** keep PocketPad in the foreground
  and wait for Windows to complete HID service discovery and enable input notifications.
- **Connected but games ignore it:** verify it in `joy.cpl`; then try Steam Input.
- **Connection drops:** keep the ongoing PocketPad notification present and disable
  battery optimization for PocketPad while testing.

## Project layout

```
app/src/main/java/com/pocketpad/app/
  MainActivity.kt          Gamepad UI, permissions, pairing guidance
  ControllerHub.kt         Service <-> UI bridge
  hid/BleHidDescriptor.kt  BLE HID Report Map
  hid/BleHidPeripheral.kt  HOGP GATT server, bonding, advertising, reports
  hid/GamepadReport.kt     Gamepad-state encoder
  hid/HidReportNotificationQueue.kt  Peer-aware BLE notification queue
  input/                  Pure state, buttons + touch-to-axis mapper
  service/HidService.kt    Foreground BLE peripheral service
  ui/                      Multitouch pad view + skins
app/src/test/              JVM report/descriptor tests
.github/workflows/         CI test and APK build
```

## License

MIT — see [LICENSE](LICENSE).
