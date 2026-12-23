package com.shuangxingguidao.game.core

import org.json.JSONObject

/** Global developer-tunable parameters. Per-level values remain the primary design. */
data class DevConfig(
    var gravityMultiplier: Double = 1.0,
    var starMassScaleMultiplier: Double = 1.0,
    var starMassExponentOverride: Double? = null,
    var stableSecondsOverride: Double? = null,
    var planetRadiusScale: Double = 1.0,
    var launchSpeedScale: Double = 1.0,
    var initialViewFractionOverride: Double? = null,
    var maxZoomMultiplierOverride: Double? = null,
    var physicsStep: Double = 1.0 / 240.0,
    var maxSubSteps: Int = 10,
    var starStarGravityDefault: Boolean = false,
    var trajectoryPreviewSamples: Int = 10,
    var trajectoryPreviewSeconds: Double = 1.5,
    var predictionEnabled: Boolean = true,
    var launchSensitivity: Double = 0.75,
    var launchPowerCurve: Double = 1.0,
    var launchDeadzone: Double = 0.12,
    var joystickRadiusDp: Double = 74.0,
    var reverseSlingshot: Boolean = true,
    var backgroundStarDensity: Double = 70.0,
    var trailSeconds: Double = 1.2,
    var trailLineWidth: Double = 2.2,
    var showStarMassLabels: Boolean = false,
    var showFps: Boolean = false,
    var showHitboxes: Boolean = false,
    var reduceMotion: Boolean = false,
    var musicVolume: Double = 0.38,
    var sfxVolume: Double = 0.75,
    var maxStars: Int = 12,
    var maxPlanetsPerLevel: Int = 20,
    var maxCreatorBodies: Int = 160,
) {
    fun toTuning(): GameTuning = GameTuning(
        gravityMultiplier = gravityMultiplier,
        starMassScaleMultiplier = starMassScaleMultiplier,
        starMassExponentOverride = starMassExponentOverride,
        stableSecondsOverride = stableSecondsOverride,
        planetRadiusScale = planetRadiusScale,
        launchSpeedScale = launchSpeedScale,
        initialViewFractionOverride = initialViewFractionOverride,
        maxZoomMultiplierOverride = maxZoomMultiplierOverride,
        physicsStep = physicsStep,
        maxSubSteps = maxSubSteps,
        starStarGravityDefault = starStarGravityDefault,
        trajectoryPreviewSamples = trajectoryPreviewSamples,
        trajectoryPreviewSeconds = trajectoryPreviewSeconds,
        predictionEnabled = predictionEnabled,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("gravityMultiplier", gravityMultiplier)
        .put("starMassScaleMultiplier", starMassScaleMultiplier)
        .putNullable("starMassExponentOverride", starMassExponentOverride)
        .putNullable("stableSecondsOverride", stableSecondsOverride)
        .put("planetRadiusScale", planetRadiusScale)
        .put("launchSpeedScale", launchSpeedScale)
        .putNullable("initialViewFractionOverride", initialViewFractionOverride)
        .putNullable("maxZoomMultiplierOverride", maxZoomMultiplierOverride)
        .put("physicsStep", physicsStep)
        .put("maxSubSteps", maxSubSteps)
        .put("starStarGravityDefault", starStarGravityDefault)
        .put("trajectoryPreviewSamples", trajectoryPreviewSamples)
        .put("trajectoryPreviewSeconds", trajectoryPreviewSeconds)
        .put("predictionEnabled", predictionEnabled)
        .put("launchSensitivity", launchSensitivity)
        .put("launchPowerCurve", launchPowerCurve)
        .put("launchDeadzone", launchDeadzone)
        .put("joystickRadiusDp", joystickRadiusDp)
        .put("reverseSlingshot", reverseSlingshot)
        .put("backgroundStarDensity", backgroundStarDensity)
        .put("trailSeconds", trailSeconds)
        .put("trailLineWidth", trailLineWidth)
        .put("showStarMassLabels", showStarMassLabels)
        .put("showFps", showFps)
        .put("showHitboxes", showHitboxes)
        .put("reduceMotion", reduceMotion)
        .put("musicVolume", musicVolume)
        .put("sfxVolume", sfxVolume)
        .put("maxStars", maxStars)
        .put("maxPlanetsPerLevel", maxPlanetsPerLevel)
        .put("maxCreatorBodies", maxCreatorBodies)

    companion object {
        fun fromJson(o: JSONObject): DevConfig = DevConfig(
            gravityMultiplier = o.optDouble("gravityMultiplier", 1.0),
            starMassScaleMultiplier = o.optDouble("starMassScaleMultiplier", 1.0),
            starMassExponentOverride = o.optNullableDouble("starMassExponentOverride"),
            stableSecondsOverride = o.optNullableDouble("stableSecondsOverride"),
            planetRadiusScale = o.optDouble("planetRadiusScale", 1.0),
            launchSpeedScale = o.optDouble("launchSpeedScale", 1.0),
            initialViewFractionOverride = o.optNullableDouble("initialViewFractionOverride"),
            maxZoomMultiplierOverride = o.optNullableDouble("maxZoomMultiplierOverride"),
            physicsStep = o.optDouble("physicsStep", 1.0 / 240.0),
            maxSubSteps = o.optInt("maxSubSteps", 10),
            starStarGravityDefault = o.optBoolean("starStarGravityDefault", false),
            trajectoryPreviewSamples = o.optInt("trajectoryPreviewSamples", 10),
            trajectoryPreviewSeconds = o.optDouble("trajectoryPreviewSeconds", 1.5),
            predictionEnabled = o.optBoolean("predictionEnabled", true),
            launchSensitivity = o.optDouble("launchSensitivity", 0.75),
            launchPowerCurve = o.optDouble("launchPowerCurve", 1.0),
            launchDeadzone = o.optDouble("launchDeadzone", 0.12),
            joystickRadiusDp = o.optDouble("joystickRadiusDp", 74.0),
            reverseSlingshot = o.optBoolean("reverseSlingshot", true),
            backgroundStarDensity = o.optDouble("backgroundStarDensity", 70.0),
            trailSeconds = o.optDouble("trailSeconds", 1.2),
            trailLineWidth = o.optDouble("trailLineWidth", 2.2),
            showStarMassLabels = o.optBoolean("showStarMassLabels", false),
            showFps = o.optBoolean("showFps", false),
            showHitboxes = o.optBoolean("showHitboxes", false),
            reduceMotion = o.optBoolean("reduceMotion", false),
            musicVolume = o.optDouble("musicVolume", 0.38),
            sfxVolume = o.optDouble("sfxVolume", 0.75),
            maxStars = o.optInt("maxStars", 12),
            maxPlanetsPerLevel = o.optInt("maxPlanetsPerLevel", 20),
            maxCreatorBodies = o.optInt("maxCreatorBodies", 160),
        )
    }
}

fun JSONObject.putNullable(name: String, value: Any?): JSONObject = apply {
    if (value == null) put(name, JSONObject.NULL) else put(name, value)
}

fun JSONObject.optNullableDouble(name: String): Double? =
    if (!has(name) || isNull(name)) null else optDouble(name)
