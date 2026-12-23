package com.shuangxingguidao.game.core

import kotlin.math.pow

/**
 * Maps a raw joystick pull to launch speed.
 *
 * [pullFraction] is finger distance divided by the visible joystick radius.
 * [sensitivity] below 1 reduces speed for the same finger movement; full speed then requires
 * pulling farther than the visible ring. [deadzone] and [curve] apply after the sensitivity gain.
 * Returns 0.0 when the effective pull is inside the deadzone.
 */
fun launchSpeedAtPull(
    pullFraction: Double,
    sensitivity: Double,
    deadzone: Double,
    curve: Double,
    launchMin: Double,
    launchMax: Double,
): Double {
    val normalized = (pullFraction * sensitivity.coerceIn(0.25, 2.0)).coerceIn(0.0, 1.0)
    val dz = deadzone.coerceIn(0.0, 0.8)
    if (normalized <= dz) return 0.0
    val t = ((normalized - dz) / (1.0 - dz)).coerceIn(0.0, 1.0)
    val power = t.pow(curve.coerceIn(0.2, 4.0))
    return launchMin + (launchMax - launchMin) * power
}

data class JoystickGeometry(val radius: Float, val cx: Float, val cy: Float)

/**
 * Anchors the joystick inside the safe viewport. The full activation zone
 * ([activationFactor] × radius) plus [edgeMargin] stays clear of every edge.
 */
fun joystickGeometry(
    viewW: Float,
    viewH: Float,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    desiredRadius: Float,
    edgeMargin: Float,
    activationFactor: Float = 1.35f,
): JoystickGeometry {
    val availableW = (viewW - safeLeft - safeRight - edgeMargin * 2f).coerceAtLeast(0f)
    val availableH = (viewH - safeTop - safeBottom - edgeMargin * 2f).coerceAtLeast(0f)
    val radius = desiredRadius.coerceAtMost((minOf(availableW, availableH) / (2f * activationFactor)).coerceAtLeast(0f))
    if (radius <= 0f) return JoystickGeometry(0f, 0f, 0f)
    return JoystickGeometry(
        radius = radius,
        cx = safeLeft + edgeMargin + radius * activationFactor,
        cy = viewH - safeBottom - edgeMargin - radius * activationFactor,
    )
}
