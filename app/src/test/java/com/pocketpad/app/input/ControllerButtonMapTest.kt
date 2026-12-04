package com.pocketpad.app.input

import com.pocketpad.app.ui.Skin
import org.junit.Assert.assertEquals
import org.junit.Test

class ControllerButtonMapTest {
    @Test
    fun facePositionsMapToXboxABXYAndPlayStationShapesByPosition() {
        assertEquals(Buttons.A, ControllerButtonMap.faceButton(0)) // bottom
        assertEquals(Buttons.B, ControllerButtonMap.faceButton(1)) // right
        assertEquals(Buttons.X, ControllerButtonMap.faceButton(2)) // left
        assertEquals(Buttons.Y, ControllerButtonMap.faceButton(3)) // top

        assertEquals(listOf("A", "B", "X", "Y"), Skin.XBOX.faceLabels.toList())
        assertEquals(listOf("✕", "○", "□", "△"), Skin.PLAYSTATION.faceLabels.toList())
    }

    @Test
    fun shoulderAndCenterPositionsMapToStandardControllerButtons() {
        assertEquals(Buttons.LB, ControllerButtonMap.shoulderButton(0))
        assertEquals(Buttons.RB, ControllerButtonMap.shoulderButton(1))
        assertEquals(Buttons.BACK, ControllerButtonMap.centerButton(0))
        assertEquals(Buttons.START, ControllerButtonMap.centerButton(1))
        assertEquals(Buttons.GUIDE, ControllerButtonMap.centerButton(2))
    }

    @Test
    fun xboxAndPlayStationSkinsUseEquivalentPhysicalShoulderAndCenterLabels() {
        assertEquals(listOf("LB", "RB"), Skin.XBOX.shoulderLabels.toList())
        assertEquals(listOf("L1", "R1"), Skin.PLAYSTATION.shoulderLabels.toList())
        assertEquals(listOf("LT", "RT"), Skin.XBOX.triggerLabels.toList())
        assertEquals(listOf("L2", "R2"), Skin.PLAYSTATION.triggerLabels.toList())
        assertEquals(listOf("VIEW", "MENU", "XBOX"), Skin.XBOX.centerLabels.toList())
        assertEquals(listOf("SHARE", "OPTIONS", "PS"), Skin.PLAYSTATION.centerLabels.toList())
    }
}
