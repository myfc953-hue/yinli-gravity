package com.shuangxingguidao.game.core

import org.json.JSONArray
import org.json.JSONObject

/** A planet in flight. Vector and visual state are stored together for exact resumption. */
data class SavedPlanet(
    val id: Int,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    val radius: Double,
    val colorIndex: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("x", x).put("y", y).put("vx", vx).put("vy", vy)
        .put("radius", radius).put("color", colorIndex)

    companion object {
        fun fromJson(o: JSONObject): SavedPlanet = SavedPlanet(
            id = o.optInt("id"),
            x = o.optDouble("x", 0.0),
            y = o.optDouble("y", 0.0),
            vx = o.optDouble("vx", 0.0),
            vy = o.optDouble("vy", 0.0),
            radius = o.optDouble("radius", 6.0).coerceAtLeast(0.5),
            colorIndex = o.optInt("color", 0),
        )
    }
}

data class SavedReadyPlanet(
    val id: Int,
    val x: Double,
    val y: Double,
    val radius: Double,
    val colorIndex: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("x", x).put("y", y).put("radius", radius).put("color", colorIndex)

    companion object {
        fun fromJson(o: JSONObject): SavedReadyPlanet = SavedReadyPlanet(
            id = o.optInt("id"),
            x = o.optDouble("x", 0.0),
            y = o.optDouble("y", 0.0),
            radius = o.optDouble("radius", 6.0).coerceAtLeast(0.5),
            colorIndex = o.optInt("color", 0),
        )
    }
}

/**
 * Snapshot of an adventure level's endless mode. Includes every in-flight planet's vector,
 * the ready (placed but not launched) planet, hand count and timers so loading is exact.
 */
data class EndlessSave(
    val levelId: String,
    val savedAt: Long,
    val elapsedTime: Double,
    val stableTime: Double,
    val longestStableSeconds: Double,
    val recoverCount: Int,
    val hand: Int,
    val nextColor: Int,
    val worldTime: Double,
    val planets: List<SavedPlanet>,
    val ready: SavedReadyPlanet?,
    val id: String = newId("save"),
) {
    val inFlightCount: Int get() = planets.size
    val hasRemainingHand: Boolean get() = hand > 0 || ready != null

    fun toJson(): JSONObject = JSONObject()
        .put("schema", 1)
        .put("id", id)
        .put("levelId", levelId)
        .put("savedAt", savedAt)
        .put("elapsedTime", elapsedTime)
        .put("stableTime", stableTime)
        .put("longestStableSeconds", longestStableSeconds)
        .put("recoverCount", recoverCount)
        .put("hand", hand)
        .put("nextColor", nextColor)
        .put("worldTime", worldTime)
        .put("planets", JSONArray().apply { planets.forEach { put(it.toJson()) } })
        .put("ready", ready?.toJson() ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject): EndlessSave? {
            val levelId = o.optString("levelId")
            if (levelId.isBlank()) return null
            val planets = mutableListOf<SavedPlanet>()
            o.optJSONArray("planets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { planets.add(SavedPlanet.fromJson(it)) }
                }
            }
            val ready = o.optJSONObject("ready")?.let { SavedReadyPlanet.fromJson(it) }
            return EndlessSave(
                levelId = levelId,
                savedAt = o.optLong("savedAt", 0L),
                elapsedTime = o.optDouble("elapsedTime", 0.0).coerceAtLeast(0.0),
                stableTime = o.optDouble("stableTime", 0.0).coerceAtLeast(0.0),
                longestStableSeconds = o.optDouble("longestStableSeconds", 0.0).coerceAtLeast(0.0),
                recoverCount = o.optInt("recoverCount", 0).coerceAtLeast(0),
                hand = o.optInt("hand", 0).coerceAtLeast(0),
                nextColor = o.optInt("nextColor", 0).coerceAtLeast(0),
                worldTime = o.optDouble("worldTime", 0.0).coerceAtLeast(0.0),
                planets = planets,
                ready = ready,
                id = o.optString("id").takeIf { it.isNotBlank() } ?: newId("save"),
            )
        }
    }
}
