# PocketPad

Turn an Android phone into a wireless PC gamepad over Bluetooth LE HID-over-GATT (HOGP).

The Android app exposes a standard generic HID gamepad. The optional Windows Companion reads this physical gamepad and exposes a virtual XInput-compatible gamepad for titles that do not consume generic HID/DirectInput devices. This keeps the Bluetooth transport separate from game compatibility.

> Test build: Android application ID `com.tejas.pocketpadtest`. Bluetooth LE device name: **PocketPad BLE Gamepad**.

## Current architecture

- Android: HOGP peripheral using the phone's BLE GATT server.
- Windows without the Companion: standard generic HID gamepad, tested with `joy.cpl`.
- Windows with the Companion: DirectInput input is translated to a virtual XInput gamepad. The Companion detects PocketPad by its HID product name and maps the standard controls automatically.
- The Companion requires a one-time elevated driver installation to create the virtual gamepad. After setup, it can reconnect automatically when PocketPad pairs.

## Connect to Windows

1. Install the PocketPad APK and grant Nearby devices permission.
2. Open PocketPad and wait for **PocketPad BLE Gamepad is discoverable**.
3. In Windows, open **Settings → Bluetooth & devices → Add device → Bluetooth**.
4. Select **PocketPad BLE Gamepad** and complete pairing.
5. For raw HID testing, open `joy.cpl` and test buttons, sticks, D-pad and both triggers.

## Controls

| Phone control | Gamepad |
| --- | --- |
| Left stick / right stick | X/Y and Rx/Ry analog axes |
| D-pad | 8-way hat switch |
| A/B/X/Y | Face buttons |
| LB/RB | Shoulder buttons |
| LT/RT | Independent Z and Rz analog axes |
| View/Share, Menu/Options | Back / Start |
| Stick taps | L3 / R3 |

The 9-byte input report carries 16 button bits, one hat plus padding, four 8-bit stick axes, and two independent 8-bit trigger axes. LT and RT can be pressed at the same time without losing one another.

## Standard controller button mapping

The on-screen layout follows controller geometry and maps to one consistent XInput logical layout in both skins:

| Physical position | Xbox skin | PlayStation skin | XInput output |
| --- | --- | --- | --- |
| Face bottom | A | Cross (✕) | A |
| Face right | B | Circle (○) | B |
| Face left | X | Square (□) | X |
| Face top | Y | Triangle (△) | Y |
| Left shoulder / trigger | LB / LT | L1 / L2 | Left shoulder / left trigger |
| Right shoulder / trigger | RB / RT | R1 / R2 | Right shoulder / right trigger |
| Center left | View | Share | Back |
| Center right | Menu | Options | Start |
| Center home | Xbox | PS | Guide |
| Left/right stick press | L3 / R3 | L3 / R3 | Left/right thumb click |
| D-pad | 8 directions | 8 directions | 8-way hat |

The PlayStation skin changes the labels and the left-side D-pad/stick positions. It does not switch the Bluetooth device into a native PlayStation protocol: the XInput experimental build still sends Xbox-compatible logical controls, which is the compatibility path for Windows XInput games.

The Xbox skin follows the EvoFox Elite X / Xbox-style left-side geometry: left stick upper-left but nearer the centre (33% width, 38% height), D-pad lower-left and farther outward (14% width, 73% height). The right stick is lower-right and the ABXY cluster is upper-right. The PlayStation skin keeps the D-pad upper-left and left stick lower-left.

Stick direction convention: screen X increases to the right and screen Y increases downward. Before encoding, Y is inverted once so the Windows XInput API receives positive X to the right and positive Y upward. Both sticks use the same convention. Triggers remain independent analog axes.

## Windows Companion

Source: `windows/PocketPad.WindowsCompanion`

The companion polls the paired generic HID gamepad through DirectInput and submits a normalized state to a virtual XInput gamepad. It is intended to run in the background and reconnect when the physical PocketPad device reappears.

The first Windows test build is a development build. It requires administrator rights for the one-time virtual-controller driver setup. A completed CI build proves that the companion compiles; actual Bluetooth hot-plug, Windows driver binding and gameplay must still be checked on a physical PC.

## Android-only XInput experiment (lab build)

This branch adds a separate `xinputExperimental` Android flavor. It advertises the Series X BLE HID report descriptor and reference device metadata (Bluetooth name/model **Xbox Wireless Controller**, manufacturer **Microsoft**, VID `0x045E`, PID `0x0B13`, Series X device revision `0x0509`). This is a deliberately identity-mimicking lab profile to test Windows' native XInput driver on supported Windows 11 versions.

**Important identity and distribution warning:** this is an interoperability experiment for local testing only. The Microsoft VID/PID is not a PocketPad-assigned vendor identity; this project is not an authorized or Microsoft-endorsed Xbox accessory. The APK displays this warning in-app. Do not publish, sell, or represent the experimental build as a Microsoft/Xbox product. A proper commercial release needs an approved vendor identity and applicable Microsoft accessory-program permissions.

The generic `genericDebug` flavor remains a normal PocketPad HID device and does not use Microsoft's identity. The XInput experimental flavor has a distinct Android package name (`com.tejas.pocketpadtest.xinputtest`) so it can be installed side-by-side. Its local-only profile also uses a reference Series X serial string described by the upstream interoperability implementation as part of Windows driver matching. This identity clone is strictly for private compatibility testing; do not distribute or sell it.

Build/test both variants:

```bash
gradle testGenericDebugUnitTest testXinputExperimentalDebugUnitTest
gradle assembleGenericDebug assembleXinputExperimentalDebug
```

After changing to this profile, remove the previous PocketPad pairing from Windows Bluetooth settings, remove any stale PocketPad/Xbox HID instance in Device Manager if present, then pair the advertised **Xbox Wireless Controller** entry again. Windows may cache the old BLE GATT descriptor and identity until the old device instance is removed.

The experimental app displays live diagnostics: touch-event count and exact 16-byte XInput input report, plus BLE peers, notification subscription state, and submitted/delivered/failed notification counts. Use this to locate the failing layer.

HOGP discovery detail: Report Reference descriptors (UUID `0x2908`) expose only report ID/type metadata and are readable without link encryption so Windows can enumerate the HID report table before pairing completes. The actual HID Report characteristics remain encrypted. This avoids an enumeration failure caused by an encrypted-only Report Reference descriptor.

Windows driver binding, `XInputGetState`, controller hot-reconnect and game input still require validation on a physical Windows PC. The reference project documents Series X PID `0x0B13` for native XInput on supported Windows 11 22H2+ builds; older Windows versions or host configurations may expose generic HID instead. A passing unit test or APK build does **not** prove that Windows selected the XInput driver or that a particular game will accept it. The experimental profile accepts the host's rumble output report but does not yet translate rumble to phone vibration.

## Build Android APK

Run through GitHub Actions or with Gradle installed:

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

## Build Windows Companion

The companion uses .NET 10, SharpDX DirectInput for the physical HID source, and the MIT-licensed HIDMaestro SDK for the virtual controller backend. The CI workflow downloads the official HIDMaestro release DLL and builds a self-contained Windows x64 executable.

```powershell
cd windows/PocketPad.WindowsCompanion
.\download-hidmaestro.ps1
dotnet publish -c Release -r win-x64
```

## Compatibility notes

- Generic HID/DirectInput is suitable for games that consume generic controllers.
- XInput translation provides a broad compatibility path for games designed around XInput controllers. It does not guarantee support in games that do not accept controllers, games with strict anti-cheat policies, or games that block virtual devices.
- The Android HOGP link remains useful on its own and does not require the Windows Companion for raw HID applications.
- First Windows setup requires an administrator approval for the virtual-controller driver. No per-game mappings are intended.

## Project layout

```
app/src/main/java/com/pocketpad/app/
  hid/                      BLE HOGP GATT server + report descriptor/encoder
  input/                    Input state and touch-to-axis mapping
  service/                  Foreground BLE peripheral service
  ui/                       Multi-touch controller surface
windows/PocketPad.WindowsCompanion/
  Program.cs                Windows Companion entry point
  ControllerBridge.cs       DirectInput -> virtual XInput bridge
  StateMapper.cs            HID axes/buttons/hat to XInput state mapping
app/src/test/               JVM report/descriptor and mapping tests
.github/workflows/          Android CI and Windows Companion CI
```

## License

MIT — see [LICENSE](LICENSE).
