package com.pocketpad.app.ui

/**
 * Physical left-side layout ratios, measured from the left edge and top edge.
 *
 * Xbox/EvoFox controllers place the left stick above and closer to the centre,
 * with the D-pad below it and farther left. PlayStation controllers place the
 * D-pad above/farther left and the left stick below/closer to the centre.
 */
data class SideControlPositions(
    val leftStickX: Float,
    val leftStickY: Float,
    val dpadX: Float,
    val dpadY: Float
)

object ControllerLayoutSpec {
    fun forSkin(skin: Skin): SideControlPositions =
        when (skin) {
            Skin.XBOX -> SideControlPositions(
                leftStickX = 0.33f,
                leftStickY = 0.38f,
                dpadX = 0.14f,
                dpadY = 0.73f
            )
            Skin.PLAYSTATION -> SideControlPositions(
                leftStickX = 0.33f,
                leftStickY = 0.73f,
                dpadX = 0.14f,
                dpadY = 0.38f
            )
        }
}
