namespace PocketPad.WindowsCompanion;

/// <summary>
/// A snapshot from the generic DirectInput device. The axes are in the
/// DirectInput range 0..65535 after the reader applies DIPROP_RANGE.
/// </summary>
public readonly record struct DirectInputFrame(
    int X,
    int Y,
    int RotationX,
    int RotationY,
    int LeftTrigger,
    int RightTrigger,
    bool[] Buttons,
    int Pov);

/// <summary>Normalized, brand-neutral gamepad state consumed by the XInput backend.</summary>
public readonly record struct MappedGamepadState(
    float LeftX,
    float LeftY,
    float RightX,
    float RightY,
    float LeftTrigger,
    float RightTrigger,
    uint Buttons,
    byte Hat);

[Flags]
public enum StandardGamepadButtons : uint
{
    None = 0,
    A = 1u << 0,
    B = 1u << 1,
    X = 1u << 2,
    Y = 1u << 3,
    LeftBumper = 1u << 4,
    RightBumper = 1u << 5,
    Back = 1u << 6,
    Start = 1u << 7,
    LeftStick = 1u << 8,
    RightStick = 1u << 9,
    Guide = 1u << 10,
    Share = 1u << 12
}

public static class StateMapper
{
    public const int AxisMinimum = 0;
    public const int AxisMaximum = 65535;

    public static MappedGamepadState Map(in DirectInputFrame input)
    {
        var buttons = StandardGamepadButtons.None;
        AddButton(input.Buttons, 0, StandardGamepadButtons.A, ref buttons);
        AddButton(input.Buttons, 1, StandardGamepadButtons.B, ref buttons);
        AddButton(input.Buttons, 2, StandardGamepadButtons.X, ref buttons);
        AddButton(input.Buttons, 3, StandardGamepadButtons.Y, ref buttons);
        AddButton(input.Buttons, 4, StandardGamepadButtons.LeftBumper, ref buttons);
        AddButton(input.Buttons, 5, StandardGamepadButtons.RightBumper, ref buttons);
        AddButton(input.Buttons, 6, StandardGamepadButtons.Back, ref buttons);
        AddButton(input.Buttons, 7, StandardGamepadButtons.Start, ref buttons);
        AddButton(input.Buttons, 8, StandardGamepadButtons.LeftStick, ref buttons);
        AddButton(input.Buttons, 9, StandardGamepadButtons.RightStick, ref buttons);
        AddButton(input.Buttons, 10, StandardGamepadButtons.Guide, ref buttons);
        AddButton(input.Buttons, 11, StandardGamepadButtons.Share, ref buttons);

        return new MappedGamepadState(
            NormalizeCentered(input.X),
            Invert(NormalizeCentered(input.Y)),
            NormalizeCentered(input.RotationX),
            Invert(NormalizeCentered(input.RotationY)),
            NormalizeTrigger(input.LeftTrigger),
            NormalizeTrigger(input.RightTrigger),
            (uint)buttons,
            MapPov(input.Pov));
    }

    public static float NormalizeCentered(int value) =>
        Math.Clamp((value - AxisMinimum) / (float)(AxisMaximum - AxisMinimum), 0f, 1f);

    public static float NormalizeTrigger(int value) =>
        Math.Clamp((value - AxisMinimum) / (float)(AxisMaximum - AxisMinimum), 0f, 1f);

    public static byte MapPov(int pov)
    {
        if (pov < 0 || pov >= 36000)
            return 0; // HMHat.None

        var octant = (int)Math.Floor((pov + 2250) / 4500.0) % 8;
        return (byte)(octant + 1); // HMHat.North = 1 through NorthWest = 8
    }

    private static float Invert(float value) => 1f - value;

    private static void AddButton(
        bool[] buttons,
        int index,
        StandardGamepadButtons button,
        ref StandardGamepadButtons result)
    {
        if (index < buttons.Length && buttons[index])
            result |= button;
    }
}
