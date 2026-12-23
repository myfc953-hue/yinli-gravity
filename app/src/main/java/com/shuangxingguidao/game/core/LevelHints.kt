package com.shuangxingguidao.game.core

/**
 * Verified reference launch for each built-in adventure level.
 * Each hint is a long-lived reference orbit around the whole star system, not a short
 * five-second trajectory. They were selected and verified against the real game physics
 * for at least 600 seconds; all N planets can be stacked on the same path because planets
 * do not collide. Keep in sync with [BuiltinLevels] and the hint validation test.
 */
data class LevelHint(
    val levelId: String,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    /** Time to trace for the visible orbit; usually one measured revolution. */
    val displaySeconds: Double = 25.0,
    /** Production hints are verified against the real physics for this long. */
    val verifiedSeconds: Double = 600.0,
    val orbitCenterX: Double = 0.0,
    val orbitCenterY: Double = 0.0,
    val minTurns: Double = 3.0,
    val orbitLabel: String = "绕恒星系统",
)

object LevelHints {
    val all: Map<String, LevelHint> = listOf(
        LevelHint(
            "core-01", -205.724838, 283.155948, -152.889841, -111.080972,
            displaySeconds = 29.3292, orbitCenterX = 0.0, orbitCenterY = 0.0,
        ),
        LevelHint(
            "core-02", -461.334789, -295.899552, 136.545481, -187.938731,
            displaySeconds = 30.6917, orbitCenterX = -137.727992, orbitCenterY = -60.785451,
        ),
        LevelHint(
            "core-03", 465.882499, -118.239009, 68.483137, 210.769424,
            displaySeconds = 32.9875, orbitCenterX = 37.907067, orbitCenterY = 20.818638,
        ),
        LevelHint(
            "core-04", 325.208931, -120.076226, -64.27942, -197.831714,
            displaySeconds = 34.0125, orbitCenterX = -55.213675, orbitCenterY = 3.530572,
        ),
        LevelHint(
            "core-05", 628.929766, 11.73913, 0.0, -233.319244,
            displaySeconds = 27.4292, orbitCenterX = 128.929766, orbitCenterY = 11.73913,
        ),
        LevelHint(
            "core-06", -899.364059, -147.149891, 0.0, 263.31915,
            displaySeconds = 28.1125, orbitCenterX = -299.364059, orbitCenterY = -147.149891,
        ),
        LevelHint(
            "core-07", 502.372161, 273.007297, 134.127131, -184.610158,
            displaySeconds = 28.2125, orbitCenterX = 57.412814, orbitCenterY = -50.274592,
        ),
        LevelHint(
            "core-08", -731.042941, 233.558724, 88.785269, 273.252961,
            displaySeconds = 23.5792, orbitCenterX = -17.750554, orbitCenterY = 1.795979,
        ),
        LevelHint(
            "core-09", 635.312777, -202.135041, -73.373227, -225.819573,
            displaySeconds = 31.6125, orbitCenterX = 17.126041, orbitCenterY = -1.273995,
        ),
        LevelHint(
            "core-10", 608.407429, -601.969397, 204.390107, 204.390107,
            displaySeconds = 20.5708, orbitCenterX = 42.722004, orbitCenterY = -36.283972,
        ),
    ).associateBy { it.levelId }

    fun forLevel(levelId: String): LevelHint? = all[levelId]

    /** The original compact preview hints retained as an optional quick-play reference mode. */
    val previewAll: Map<String, LevelHint> = listOf(
        LevelHint("core-01", 41.0, -160.0, 0.0, -406.0517809103758, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-02", -127.0, -80.0, 0.0, 485.40856351732583, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-03", -209.0, 100.0, 0.0, 468.5212856658182, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-04", -75.0, -60.0, 0.0, 554.2897631714554, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-05", -261.0, -180.0, 0.0, -369.2307692307692, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-06", -359.0, -160.0, 0.0, 602.6175892230847, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-07", -343.0, 40.0, 0.0, 383.87903284778827, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-08", -185.4522727852475, 44.54772721475249, -581.0184313620504, 581.0184313620505, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-09", -441.0, -180.0, 0.0, 426.03550295857985, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
        LevelHint("core-10", -420.5, -148.90450117671813, -645.3524551708514, 372.594413715077, displaySeconds = 1.5, verifiedSeconds = 5.0, orbitLabel = "旧版短预览", minTurns = 0.0),
    ).associateBy { it.levelId }

    fun previewForLevel(levelId: String): LevelHint? = previewAll[levelId]

}
