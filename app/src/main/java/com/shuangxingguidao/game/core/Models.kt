package com.shuangxingguidao.game.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private var idCounter = (System.currentTimeMillis() / 1000L).toInt().and(0x3fffffff)

fun newId(prefix: String): String {
    idCounter += 1
    return prefix + "-" + idCounter.toString(36)
}

data class StarDef(
    var id: Int,
    var x: Double,
    var y: Double,
    var radius: Double,
    var vx: Double = 0.0,
    var vy: Double = 0.0,
) {
    fun toJson(includeVelocity: Boolean = true): JSONObject = JSONObject()
        .put("id", id).put("x", x).put("y", y).put("radius", radius)
        .apply { if (includeVelocity) put("vx", vx).put("vy", vy) }

    companion object {
        fun fromJson(o: JSONObject): StarDef = StarDef(
            id = o.optInt("id", 0),
            x = o.optDouble("x", 0.0),
            y = o.optDouble("y", 0.0),
            radius = o.optDouble("radius", 26.0),
            vx = o.optDouble("vx", 0.0),
            vy = o.optDouble("vy", 0.0),
        )
    }
}

data class PlanetDef(
    var id: Int,
    var x: Double,
    var y: Double,
    var radius: Double,
    var vx: Double = 0.0,
    var vy: Double = 0.0,
    var colorIndex: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("x", x).put("y", y).put("radius", radius)
        .put("vx", vx).put("vy", vy).put("colorIndex", colorIndex)

    companion object {
        fun fromJson(o: JSONObject): PlanetDef = PlanetDef(
            id = o.optInt("id", 0),
            x = o.optDouble("x", 0.0),
            y = o.optDouble("y", 0.0),
            radius = o.optDouble("radius", 6.0),
            vx = o.optDouble("vx", 0.0),
            vy = o.optDouble("vy", 0.0),
            colorIndex = o.optInt("colorIndex", 0),
        )
    }
}

data class LevelDef(
    var id: String,
    var name: String,
    var mapW: Double = 3600.0,
    var mapH: Double = 2025.0,
    var planetCount: Int = 3,
    var stableSeconds: Double = 5.0,
    var gravity: Double = 1_000_000.0,
    var starMassScale: Double = 4.0,
    var starMassExponent: Double = 3.0,
    var planetRadius: Double = 6.0,
    var launchMin: Double = 140.0,
    var launchMax: Double = 900.0,
    var initialViewFraction: Double = 1.0 / 9.0,
    var maxZoomMultiplier: Double = 2.0,
    var gridStep: Double = 50.0,
    var snapToGrid: Boolean = true,
    var stars: MutableList<StarDef> = mutableListOf(),
    var builtIn: Boolean = false,
) {
    fun deepCopy(): LevelDef = LevelDef(
        id = id, name = name, mapW = mapW, mapH = mapH, planetCount = planetCount,
        stableSeconds = stableSeconds, gravity = gravity, starMassScale = starMassScale,
        starMassExponent = starMassExponent, planetRadius = planetRadius,
        launchMin = launchMin, launchMax = launchMax,
        initialViewFraction = initialViewFraction, maxZoomMultiplier = maxZoomMultiplier,
        gridStep = gridStep, snapToGrid = snapToGrid,
        stars = stars.map { it.copy() }.toMutableList(), builtIn = builtIn,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("schema", LEVEL_SCHEMA).put("id", id).put("name", name).put("mapW", mapW).put("mapH", mapH)
        .put("planetCount", planetCount).put("stableSeconds", stableSeconds)
        .put("gravity", gravity).put("starMassScale", starMassScale)
        .put("starMassExponent", starMassExponent).put("planetRadius", planetRadius)
        .put("launchMin", launchMin).put("launchMax", launchMax)
        .put("initialViewFraction", initialViewFraction)
        .put("maxZoomMultiplier", maxZoomMultiplier).put("gridStep", gridStep)
        .put("snapToGrid", snapToGrid).put("builtIn", builtIn)
        .put("stars", JSONArray().apply { stars.forEach { put(it.toJson(false)) } })

    companion object {
        fun fromJson(o: JSONObject): LevelDef {
            val legacy = o.optInt("schema", 1) < LEVEL_SCHEMA
            val baseW = o.optDouble("mapW", if (legacy) 2400.0 else 3600.0)
            val baseH = o.optDouble("mapH", if (legacy) 1350.0 else 2025.0)
            val scale = if (legacy) 1.5 else 1.0
            return LevelDef(
                id = o.optString("id", newId("level")),
                name = o.optString("name", i18n("未命名关卡")),
                mapW = baseW * scale,
                mapH = baseH * scale,
                planetCount = o.optInt("planetCount", 3),
                stableSeconds = o.optDouble("stableSeconds", 5.0),
                gravity = o.optDouble("gravity", 1_000_000.0),
                starMassScale = o.optDouble("starMassScale", 4.0),
                starMassExponent = o.optDouble("starMassExponent", 3.0),
                planetRadius = o.optDouble("planetRadius", 6.0),
                launchMin = o.optDouble("launchMin", 140.0),
                launchMax = o.optDouble("launchMax", 900.0),
                initialViewFraction = o.optDouble("initialViewFraction", 1.0 / 9.0),
                maxZoomMultiplier = o.optDouble("maxZoomMultiplier", 2.0),
                gridStep = o.optDouble("gridStep", 50.0),
                snapToGrid = o.optBoolean("snapToGrid", true),
                stars = (o.optJSONArray("stars") ?: JSONArray()).let { arr ->
                    mutableListOf<StarDef>().apply {
                        for (i in 0 until arr.length()) add(StarDef.fromJson(arr.getJSONObject(i)))
                    }
                },
                builtIn = o.optBoolean("builtIn", false),
            )
        }
    }
}

const val LEVEL_SCHEMA = 2

data class ScenarioDef(
    var id: String,
    var name: String,
    var gravity: Double = 1_000_000.0,
    var starMassScale: Double = 4.0,
    var starMassExponent: Double = 3.0,
    var starStarGravity: Boolean = false,
    var stars: MutableList<StarDef> = mutableListOf(),
    var planets: MutableList<PlanetDef> = mutableListOf(),
) {
    fun deepCopy(): ScenarioDef = ScenarioDef(
        id = id, name = name, gravity = gravity, starMassScale = starMassScale,
        starMassExponent = starMassExponent, starStarGravity = starStarGravity,
        stars = stars.map { it.copy() }.toMutableList(),
        planets = planets.map { it.copy() }.toMutableList(),
    )

    fun toJson(): JSONObject = JSONObject()
        .put("schema", 1).put("id", id).put("name", name)
        .put("gravity", gravity).put("starMassScale", starMassScale)
        .put("starMassExponent", starMassExponent).put("starStarGravity", starStarGravity)
        .put("stars", JSONArray().apply { stars.forEach { put(it.toJson()) } })
        .put("planets", JSONArray().apply { planets.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): ScenarioDef = ScenarioDef(
            id = o.optString("id", newId("scene")),
            name = o.optString("name", i18n("未命名场景")),
            gravity = o.optDouble("gravity", 1_000_000.0),
            starMassScale = o.optDouble("starMassScale", 4.0),
            starMassExponent = o.optDouble("starMassExponent", 3.0),
            starStarGravity = o.optBoolean("starStarGravity", false),
            stars = (o.optJSONArray("stars") ?: JSONArray()).let { arr ->
                mutableListOf<StarDef>().apply {
                    for (i in 0 until arr.length()) add(StarDef.fromJson(arr.getJSONObject(i)))
                }
            },
            planets = (o.optJSONArray("planets") ?: JSONArray()).let { arr ->
                mutableListOf<PlanetDef>().apply {
                    for (i in 0 until arr.length()) add(PlanetDef.fromJson(arr.getJSONObject(i)))
                }
            },
        )
    }
}

fun starMass(radius: Double, scale: Double, exponent: Double): Double =
    scale * Math.pow(radius / 26.0, exponent)

fun round1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
fun fmtInt(v: Double): String = v.roundToInt().toString()
