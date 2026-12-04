using PocketPad.WindowsCompanion;
using Xunit;

namespace PocketPad.WindowsCompanion.Tests;

public class StateMapperTests
{
    [Fact]
    public void NeutralAxesMapToCenteredSticksAndReleasedTriggers()
    {
        var mapped = StateMapper.Map(new DirectInputFrame(
            32768, 32768, 32768, 32768, 0, 0, new bool[16], -1));

        Assert.InRange(mapped.LeftX, 0.49f, 0.51f);
        Assert.InRange(mapped.LeftY, 0.49f, 0.51f);
        Assert.InRange(mapped.RightX, 0.49f, 0.51f);
        Assert.InRange(mapped.RightY, 0.49f, 0.51f);
        Assert.Equal(0f, mapped.LeftTrigger);
        Assert.Equal(0f, mapped.RightTrigger);
        Assert.Equal((byte)0, mapped.Hat);
    }

    [Fact]
    public void TriggerAxesRemainIndependentWhenBothArePressed()
    {
        var mapped = StateMapper.Map(new DirectInputFrame(
            32768, 32768, 32768, 32768, 65535, 32768, new bool[16], -1));

        Assert.Equal(1f, mapped.LeftTrigger);
        Assert.InRange(mapped.RightTrigger, 0.49f, 0.51f);
    }

    [Fact]
    public void AllFourStickAxesUseTheirOwnDirectInputFields()
    {
        var mapped = StateMapper.Map(new DirectInputFrame(
            0, 65535, 65535, 0, 0, 0, new bool[16], -1));

        Assert.Equal(0f, mapped.LeftX);
        Assert.Equal(0f, mapped.LeftY);
        Assert.Equal(1f, mapped.RightX);
        Assert.Equal(1f, mapped.RightY);
    }

    [Fact]
    public void StandardButtonsMapInControllerOrder()
    {
        var buttons = new bool[16];
        for (var i = 0; i <= 10; i++) buttons[i] = true;
        var mapped = StateMapper.Map(new DirectInputFrame(
            32768, 32768, 32768, 32768, 0, 0, buttons, -1));

        Assert.Equal((1u << 11) - 1u, mapped.Buttons);
    }

    [Theory]
    [InlineData(-1, 0)]
    [InlineData(0, 1)]
    [InlineData(4500, 2)]
    [InlineData(9000, 3)]
    [InlineData(13500, 4)]
    [InlineData(18000, 5)]
    [InlineData(22500, 6)]
    [InlineData(27000, 7)]
    [InlineData(31500, 8)]
    [InlineData(35999, 1)]
    public void PovMapsToEightWayHat(int pov, byte expected)
    {
        Assert.Equal(expected, StateMapper.MapPov(pov));
    }

    [Fact]
    public void AxisNormalizationClampsOutOfRangeData()
    {
        Assert.Equal(0f, StateMapper.NormalizeCentered(-100));
        Assert.Equal(1f, StateMapper.NormalizeCentered(70000));
        Assert.Equal(0f, StateMapper.NormalizeTrigger(-100));
        Assert.Equal(1f, StateMapper.NormalizeTrigger(70000));
    }
}
