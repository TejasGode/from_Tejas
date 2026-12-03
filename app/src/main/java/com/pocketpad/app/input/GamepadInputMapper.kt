package com.pocketpad.app.input

import kotlin.math.atan2
import kotlin.math.floorMod
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Converts the same touch coordinates used by GamepadView into wire-unit
 * controller state values. Kept Android-free so the input path is unit-testable.
 */
object GamepadInputMapper {
    /** Maps a stick displacement to 0..255, with 128 as the neutral center. */
    fun stickAxis(offset: Float, radius: Float): Int {
        if (!radius.isFinite() || radius <= 0f || !offset.isFinite()) {
            return GamepadState.CENTER
        }
        val normalized = (offset / radius).coerceIn(-1f, 1f)
        return (GamepadState.CENTER +
            if (normalized < 0f) normalized * 128f else normalized * 127f)
            .roundToInt()
            .coerceIn(0, 255)
    }

    /** Returns 0..7 clockwise from up, or HAT_NEUTRAL inside the dead zone. */
    fun hatDirection(dx: Float, dy: Float, deadZone: Float): Int {
        if (!dx.isFinite() || !dy.isFinite() || hypot(dx, dy) < deadZone) {
            return GamepadState.HAT_NEUTRAL
        }
        val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
        return floorMod(round((angle + 90.0) / 45.0).toInt(), 8)
    }

    /** Maps vertical trigger travel from its top edge to 70% of its height. */
    fun triggerAxis(y: Float, top: Float, height: Float): Int {
        if (!y.isFinite() || !top.isFinite() || !height.isFinite() || height <= 0f) {
            return 0
        }
        val travel = ((y - top) / (height * 0.7f)).coerceIn(0f, 1f)
        return (travel * 255f).roundToInt().coerceIn(0, 255)
    }
}
