package com.pocketpad.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ControllerLayoutSpecTest {
    @Test
    fun xboxSkinMatchesEvofoxEliteXLeftSideGeometry() {
        val layout = ControllerLayoutSpec.forSkin(Skin.XBOX)

        // The analogue stick is above and inward; the D-pad is below and outward.
        assertEquals(0.33f, layout.leftStickX, 0.0001f)
        assertEquals(0.38f, layout.leftStickY, 0.0001f)
        assertEquals(0.14f, layout.dpadX, 0.0001f)
        assertEquals(0.73f, layout.dpadY, 0.0001f)
        assertEquals(true, layout.leftStickX > layout.dpadX)
        assertEquals(true, layout.leftStickY < layout.dpadY)
    }

    @Test
    fun playStationSkinKeepsDpadAboveAndStickBelow() {
        val layout = ControllerLayoutSpec.forSkin(Skin.PLAYSTATION)

        assertEquals(0.33f, layout.leftStickX, 0.0001f)
        assertEquals(0.73f, layout.leftStickY, 0.0001f)
        assertEquals(0.14f, layout.dpadX, 0.0001f)
        assertEquals(0.38f, layout.dpadY, 0.0001f)
        assertEquals(true, layout.leftStickX > layout.dpadX)
        assertEquals(true, layout.leftStickY > layout.dpadY)
    }
}
