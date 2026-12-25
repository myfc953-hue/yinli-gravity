package com.shuangxingguidao.game.core

object BuiltinLevels {
    private fun s(id: Int, x: Double, y: Double, r: Double) = StarDef(id, x, y, r)

    private val baseLevels: List<LevelDef> = listOf(
        LevelDef(
            id = "core-01", name = "初见", planetCount = 3, builtIn = true,
            stars = mutableListOf(s(1, 0.0, -160.0, 26.0), s(2, 0.0, 160.0, 26.0)),
        ),
        LevelDef(
            id = "core-02", name = "偏心", planetCount = 4, builtIn = true,
            stars = mutableListOf(s(1, -180.0, -80.0, 38.0), s(2, 260.0, 120.0, 18.0)),
        ),
        LevelDef(
            id = "core-03", name = "三角", planetCount = 4, builtIn = true,
            stars = mutableListOf(s(1, -250.0, 100.0, 26.0), s(2, 0.0, -180.0, 26.0), s(3, 250.0, 100.0, 30.0)),
        ),
        LevelDef(
            id = "core-04", name = "潮汐", planetCount = 5, builtIn = true,
            stars = mutableListOf(s(1, -120.0, -60.0, 30.0), s(2, 120.0, 60.0, 26.0), s(3, -380.0, 180.0, 16.0)),
        ),
        LevelDef(
            id = "core-05", name = "四极", planetCount = 6, builtIn = true,
            stars = mutableListOf(
                s(1, -300.0, -180.0, 24.0), s(2, 300.0, -180.0, 28.0),
                s(3, -300.0, 180.0, 20.0), s(4, 300.0, 180.0, 32.0),
            ),
        ),
        LevelDef(
            id = "core-06", name = "暗礁", planetCount = 6, builtIn = true,
            stars = mutableListOf(s(1, -420.0, -160.0, 46.0), s(2, 80.0, 240.0, 18.0), s(3, 390.0, -220.0, 24.0)),
        ),
        LevelDef(
            id = "core-07", name = "回廊", planetCount = 7, builtIn = true,
            stars = mutableListOf(
                s(1, -380.0, 40.0, 22.0), s(2, -120.0, -170.0, 26.0),
                s(3, 170.0, -90.0, 30.0), s(4, 400.0, 110.0, 24.0),
            ),
        ),
        LevelDef(
            id = "core-08", name = "双核", planetCount = 8, builtIn = true,
            stars = mutableListOf(
                s(1, -230.0, 0.0, 48.0), s(2, 250.0, 0.0, 44.0),
                s(3, -80.0, -280.0, 16.0), s(4, 140.0, 260.0, 18.0),
            ),
        ),
        LevelDef(
            id = "core-09", name = "星桥", planetCount = 8, builtIn = true,
            stars = mutableListOf(
                s(1, -480.0, -180.0, 24.0), s(2, -170.0, 70.0, 30.0),
                s(3, 0.0, -230.0, 20.0), s(4, 220.0, 170.0, 28.0),
                s(5, 450.0, -80.0, 26.0),
            ),
        ),
        LevelDef(
            id = "core-10", name = "终章", planetCount = 9, builtIn = true,
            stars = mutableListOf(
                s(1, -450.0, -200.0, 44.0), s(2, -80.0, 260.0, 20.0),
                s(3, 120.0, -250.0, 28.0), s(4, 300.0, 60.0, 52.0),
                s(5, 520.0, 220.0, 22.0),
            ),
        ),
    )

    /** Names follow the current UI language; IDs and physics data are language-neutral. */
    val levels: List<LevelDef>
        get() = baseLevels.map { it.copy(name = i18n(it.name)) }

    fun byId(id: String): LevelDef? = levels.firstOrNull { it.id == id }

    fun newBlank(): LevelDef = LevelDef(
        id = newId("level"), name = i18n("未命名关卡"), mapW = 3600.0, mapH = 2025.0,
        planetCount = 3, stars = mutableListOf(s(1, 0.0, -160.0, 26.0), s(2, 0.0, 160.0, 26.0)),
        builtIn = false,
    )
}
