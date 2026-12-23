package com.shuangxingguidao.game.core

/**
 * Global tunables applied on top of per-level / per-scenario values.
 * The defaults reproduce the shipped rules.
 */
data class GameTuning(
    val gravityMultiplier: Double = 1.0,
    val starMassScaleMultiplier: Double = 1.0,
    val starMassExponentOverride: Double? = null,
    val stableSecondsOverride: Double? = null,
    val planetRadiusScale: Double = 1.0,
    val launchSpeedScale: Double = 1.0,
    val initialViewFractionOverride: Double? = null,
    val maxZoomMultiplierOverride: Double? = null,
    val physicsStep: Double = 1.0 / 240.0,
    val maxSubSteps: Int = 10,
    val starStarGravityDefault: Boolean = false,
    val trajectoryPreviewSamples: Int = 10,
    val trajectoryPreviewSeconds: Double = 1.5,
    val predictionEnabled: Boolean = true,
    val predictionHorizonSuppressRefund: Boolean = false,
)

data class RectD(val halfW: Double, val halfH: Double) {
    fun contains(x: Double, y: Double): Boolean = x >= -halfW && x <= halfW && y >= -halfH && y <= halfH
}

const val PLANET_COLOR_COUNT = 5
