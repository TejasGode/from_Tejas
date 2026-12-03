package com.pocketpad.app.input

import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadInputMapperTest {
    @Test
    fun stickDisplacementMapsToCenteredEightBitAxes() {
        assertEquals(128, GamepadInputMapper.stickAxis(0f, 100f))
        assertEquals(0, GamepadInputMapper.stickAxis(-100f, 100f))
        assertEquals(255, GamepadInputMapper.stickAxis(100f, 100f))
        assertEquals(0, GamepadInputMapper.stickAxis(-500f, 100f))
        assertEquals(255, GamepadInputMapper.stickAxis(500f, 100f))
    }

    @Test
    fun stickMappingHandlesInvalidRadiusWithoutProducingBadValues() {
        assertEquals(GamepadState.CENTER, GamepadInputMapper.stickAxis(30f, 0f))
        assertEquals(GamepadState.CENTER, GamepadInputMapper.stickAxis(30f, Float.NaN))
    }

    @Test
    fun dpadMapsAllEightDirectionsClockwiseFromUp() {
        val deadZone = 1f
        assertEquals(0, GamepadInputMapper.hatDirection(0f, -10f, deadZone))
        assertEquals(1, GamepadInputMapper.hatDirection(10f, -10f, deadZone))
        assertEquals(2, GamepadInputMapper.hatDirection(10f, 0f, deadZone))
        assertEquals(3, GamepadInputMapper.hatDirection(10f, 10f, deadZone))
        assertEquals(4, GamepadInputMapper.hatDirection(0f, 10f, deadZone))
        assertEquals(5, GamepadInputMapper.hatDirection(-10f, 10f, deadZone))
        assertEquals(6, GamepadInputMapper.hatDirection(-10f, 0f, deadZone))
        assertEquals(7, GamepadInputMapper.hatDirection(-10f, -10f, deadZone))
    }

    @Test
    fun dpadDeadZoneReturnsNeutralHat() {
        assertEquals(
            GamepadState.HAT_NEUTRAL,
            GamepadInputMapper.hatDirection(0.4f, 0.4f, 1f)
        )
    }

    @Test
    fun triggerTouchMapsFromZeroToFullTravel() {
        assertEquals(0, GamepadInputMapper.triggerAxis(20f, 20f, 100f))
        assertEquals(128, GamepadInputMapper.triggerAxis(55f, 20f, 100f))
        assertEquals(255, GamepadInputMapper.triggerAxis(90f, 20f, 100f))
        assertEquals(255, GamepadInputMapper.triggerAxis(200f, 20f, 100f))
    }

    @Test
    fun invalidTriggerGeometryIsReleased() {
        assertEquals(0, GamepadInputMapper.triggerAxis(10f, 10f, 0f))
    }
}
