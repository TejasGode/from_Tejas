package com.pocketpad.app.input

/**
 * Maps the visual positions of the on-screen controls to standard XInput
 * logical buttons. Face positions follow controller geometry, not label order:
 * bottom, right, left, top.
 *
 * This lets the Xbox and PlayStation skins share one stable gamepad mapping:
 * Xbox A/B/X/Y and PlayStation Cross/Circle/Square/Triangle occupy the
 * corresponding bottom/right/left/top positions respectively.
 */
object ControllerButtonMap {
    private val faceButtons = intArrayOf(
        Buttons.A, // Bottom: Xbox A / PlayStation Cross
        Buttons.B, // Right:  Xbox B / PlayStation Circle
        Buttons.X, // Left:   Xbox X / PlayStation Square
        Buttons.Y  // Top:    Xbox Y / PlayStation Triangle
    )

    private val shoulderButtons = intArrayOf(Buttons.LB, Buttons.RB)
    private val centerButtons = intArrayOf(Buttons.BACK, Buttons.START, Buttons.GUIDE)

    fun faceButton(position: Int): Int = faceButtons[position]

    fun shoulderButton(side: Int): Int = shoulderButtons[side]

    fun centerButton(position: Int): Int = centerButtons[position]
}
