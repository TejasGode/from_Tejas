using HIDMaestro;
using SharpDX;
using SharpDX.DirectInput;

namespace PocketPad.WindowsCompanion;

/// <summary>
/// Reads PocketPad's generic DirectInput HID device and publishes its state
/// through a virtual XInput-compatible controller. The physical Bluetooth
/// device remains brand-neutral; XInput is only the Windows game-facing path.
/// </summary>
internal sealed class ControllerBridge
{
    private readonly Action<string> _status;
    private readonly Action<string> _log;

    public ControllerBridge(Action<string> status, Action<string> log)
    {
        _status = status;
        _log = log;
    }

    public async Task RunAsync(IntPtr ownerWindow, CancellationToken cancellationToken)
    {
        try
        {
            _status("Preparing the virtual gamepad driver…");
            using var context = new HMContext();
            context.LoadDefaultProfiles();
            context.InstallDriver();

            var profile = context.GetProfile("xbox-360-wired")
                ?? throw new InvalidOperationException("HIDMaestro profile 'xbox-360-wired' was not found.");

            using var virtualController = context.CreateController(profile);
            _log("Virtual gamepad is installed and registered.");
            _status("Virtual gamepad ready — waiting for PocketPad Bluetooth connection.");

            using var directInput = new DirectInput();
            var lastStatus = string.Empty;

            while (!cancellationToken.IsCancellationRequested)
            {
                cancellationToken.ThrowIfCancellationRequested();

                var device = FindPocketPad(directInput);
                if (device is null)
                {
                    SubmitNeutral(virtualController, profile);
                    SetStatusOnce("Waiting for PocketPad BLE Gamepad…", ref lastStatus);
                    await Task.Delay(650, cancellationToken);
                    continue;
                }

                using var joystick = new Joystick(directInput, device.InstanceGuid);
                try
                {
                    joystick.SetCooperativeLevel(
                        ownerWindow,
                        CooperativeLevel.Background | CooperativeLevel.NonExclusive);
                    joystick.Properties.BufferSize = 32;
                    ConfigureAxisRanges(joystick);
                    joystick.Acquire();

                    _log($"Connected to HID input: {device.ProductName}");
                    _status("PocketPad connected — sending input to Windows games.");
                    lastStatus = "connected";

                    while (!cancellationToken.IsCancellationRequested)
                    {
                        try
                        {
                            joystick.Poll();
                            var state = joystick.GetCurrentState();
                            var pov = state.PointOfViewControllers.Length > 0
                                ? state.PointOfViewControllers[0]
                                : -1;
                            var frame = new DirectInputFrame(
                                state.X,
                                state.Y,
                                state.RotationX,
                                state.RotationY,
                                state.Z,
                                state.RotationZ,
                                state.Buttons,
                                pov);

                            Submit(virtualController, profile, StateMapper.Map(frame));
                        }
                        catch (SharpDXException ex)
                        {
                            _log($"PocketPad input was interrupted ({ex.ResultCode}); reconnecting.");
                            break;
                        }

                        await Task.Delay(8, cancellationToken);
                    }
                }
                catch (SharpDXException ex)
                {
                    _log($"Could not acquire PocketPad input ({ex.ResultCode}); retrying.");
                }
                finally
                {
                    try { joystick.Unacquire(); } catch { }
                    SubmitNeutral(virtualController, profile);
                }

                if (!cancellationToken.IsCancellationRequested)
                    await Task.Delay(500, cancellationToken);
            }
        }
        catch (OperationCanceledException)
        {
            _status("PocketPad Companion stopped.");
        }
        catch (Exception ex)
        {
            _log(ex.ToString());
            _status("Companion error — see the log for details.");
        }
    }

    private static DeviceInstance? FindPocketPad(DirectInput directInput)
    {
        var devices = directInput.GetDevices(
            DeviceClass.GameControl,
            DeviceEnumerationFlags.AttachedOnly);

        var candidates = devices.Where(IsPocketPad).ToList();
        if (candidates.Count > 0)
            return candidates[0];

        // A single attached game controller is unambiguous on a clean PC.
        // Do not guess when several unrelated controllers are present.
        var nonXInput = devices.Where(d =>
        {
            var name = $"{d.ProductName} {d.InstanceName}";
            return !name.Contains("xbox", StringComparison.OrdinalIgnoreCase)
                && !name.Contains("xinput", StringComparison.OrdinalIgnoreCase);
        }).ToList();

        return nonXInput.Count == 1 ? nonXInput[0] : null;
    }

    private static bool IsPocketPad(DeviceInstance device)
    {
        var name = $"{device.ProductName} {device.InstanceName}";
        return name.Contains("pocketpad", StringComparison.OrdinalIgnoreCase)
            || name.Contains("ble gamepad", StringComparison.OrdinalIgnoreCase)
            || name.Contains("16 button gamepad", StringComparison.OrdinalIgnoreCase);
    }

    private static void ConfigureAxisRanges(Joystick joystick)
    {
        foreach (var axis in joystick.GetObjects(DeviceObjectTypeFlags.Axis))
        {
            try
            {
                joystick.GetObjectPropertiesById(axis.ObjectId).Range =
                    new InputRange(StateMapper.AxisMinimum, StateMapper.AxisMaximum);
            }
            catch (SharpDXException)
            {
                // Some HID minidrivers expose read-only axis properties.
                // Their default values are normalized by the same mapper.
            }
        }
    }

    private static void Submit(
        HMController controller,
        HMProfile profile,
        MappedGamepadState mapped)
    {
        var state = new HMGamepadState
        {
            Axes = HMGamepadStateHelpers.StandardAxes(
                profile,
                leftStickX: mapped.LeftX,
                leftStickY: mapped.LeftY,
                rightStickX: mapped.RightX,
                rightStickY: mapped.RightY,
                leftTrigger: mapped.LeftTrigger,
                rightTrigger: mapped.RightTrigger),
            Buttons = (HMButton)mapped.Buttons,
            Hat = (HMHat)mapped.Hat
        };
        controller.SubmitState(in state);
    }

    private static void SubmitNeutral(HMController controller, HMProfile profile)
    {
        var state = new HMGamepadState
        {
            Axes = HMGamepadStateHelpers.StandardAxes(profile)
        };
        controller.SubmitState(in state);
    }

    private void SetStatusOnce(string message, ref string previous)
    {
        if (previous == message) return;
        _status(message);
        previous = message;
    }
}
