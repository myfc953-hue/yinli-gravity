package com.shuangxingguidao.game.core

import kotlin.math.abs

object Validation {
    const val MIN_MAP = 600.0
    const val MAX_MAP = 20000.0
    const val MIN_STAR_RADIUS = 4.0
    const val MAX_STAR_RADIUS = 160.0
    const val MIN_PLANET_RADIUS = 2.0
    const val MAX_PLANET_RADIUS = 40.0
    const val MIN_GRAVITY = 1_000.0
    const val MAX_GRAVITY = 100_000_000_000.0

    fun validateLevel(level: LevelDef, maxStars: Int = 12, maxPlanets: Int = 20): List<String> {
        val errors = mutableListOf<String>()
        if (level.name.isBlank()) errors.add(i18n("关卡名不能为空"))
        if (level.name.length > 60) errors.add(i18n("关卡名过长"))
        if (!finite(level.mapW) || level.mapW !in MIN_MAP..MAX_MAP) errors.add(i18n("地图宽度需在 %s–%s 之间", "Map width must be between %s and %s", MIN_MAP, MAX_MAP))
        if (!finite(level.mapH) || level.mapH !in MIN_MAP..MAX_MAP) errors.add(i18n("地图高度需在 %s–%s 之间", "Map height must be between %s and %s", MIN_MAP, MAX_MAP))
        if (level.planetCount !in 1..maxPlanets) errors.add(i18n("需要行星数量需在 1–%s 之间", "Planet count must be between 1 and %s", maxPlanets))
        if (!finite(level.stableSeconds) || level.stableSeconds !in 0.5..30.0) errors.add(i18n("稳定秒数需在 0.5–30 之间"))
        if (!finite(level.gravity) || level.gravity !in MIN_GRAVITY..MAX_GRAVITY) errors.add(i18n("引力常数超出范围"))
        if (!finite(level.starMassScale) || level.starMassScale !in 0.001..1000.0) errors.add(i18n("恒星质量系数超出范围"))
        if (!finite(level.starMassExponent) || level.starMassExponent !in 0.1..5.0) errors.add(i18n("恒星质量指数需在 0.1–5 之间"))
        if (!finite(level.planetRadius) || level.planetRadius !in MIN_PLANET_RADIUS..MAX_PLANET_RADIUS) errors.add(i18n("行星半径需在 %s–%s 之间", "Planet radius must be between %s and %s", MIN_PLANET_RADIUS, MAX_PLANET_RADIUS))
        if (!finite(level.launchMin) || level.launchMin !in 0.0..10000.0) errors.add(i18n("最小发射速度超出范围"))
        if (!finite(level.launchMax) || level.launchMax !in 0.0..10000.0) errors.add(i18n("最大发射速度超出范围"))
        if (level.launchMin > level.launchMax) errors.add(i18n("最小发射速度不能大于最大发射速度"))
        if (!finite(level.initialViewFraction) || level.initialViewFraction !in 0.01..1.0) errors.add(i18n("初始视野比例需在 0.01–1 之间"))
        if (!finite(level.maxZoomMultiplier) || level.maxZoomMultiplier !in 1.0..12.0) errors.add(i18n("最大缩放倍数需在 1–12 之间"))
        if (!finite(level.gridStep) || level.gridStep !in 2.0..2000.0) errors.add(i18n("网格步长超出范围"))
        if (level.stars.isEmpty()) errors.add(i18n("至少需要 1 颗恒星"))
        if (level.stars.size > maxStars) errors.add(i18n("恒星数量不能超过 %s 颗", "Star count cannot exceed %s", maxStars))
        val ids = hashSetOf<Int>()
        for ((i, s) in level.stars.withIndex()) {
            if (!ids.add(s.id)) errors.add(i18n("恒星 %s 的 ID 重复", "Star %s has a duplicate ID", i + 1))
            if (!finite(s.x) || !finite(s.y)) errors.add(i18n("恒星 %s 坐标无效", "Star %s has invalid coordinates", i + 1))
            if (!finite(s.radius) || s.radius !in MIN_STAR_RADIUS..MAX_STAR_RADIUS) errors.add(i18n("恒星 %s 半径需在 %s–%s 之间", "Star %s radius must be between %s and %s", i + 1, MIN_STAR_RADIUS, MAX_STAR_RADIUS))
            if (abs(s.x) > level.mapW / 2 || abs(s.y) > level.mapH / 2) errors.add(i18n("恒星 %s 在地图外", "Star %s is outside the map", i + 1))
        }
        return errors
    }

    fun validateScenario(scenario: ScenarioDef, maxBodies: Int = 160): List<String> {
        val errors = mutableListOf<String>()
        if (scenario.name.isBlank()) errors.add(i18n("场景名不能为空"))
        if (scenario.name.length > 60) errors.add(i18n("场景名过长"))
        if (!finite(scenario.gravity) || scenario.gravity !in MIN_GRAVITY..MAX_GRAVITY) errors.add(i18n("引力常数超出范围"))
        if (!finite(scenario.starMassScale) || scenario.starMassScale !in 0.001..1000.0) errors.add(i18n("恒星质量系数超出范围"))
        if (!finite(scenario.starMassExponent) || scenario.starMassExponent !in 0.1..5.0) errors.add(i18n("恒星质量指数需在 0.1–5 之间"))
        if (scenario.stars.size + scenario.planets.size > maxBodies) errors.add(i18n("天体总数不能超过 %s", "Body count cannot exceed %s", maxBodies))
        scenario.stars.forEachIndexed { i, s ->
            if (!finite(s.x) || !finite(s.y) || !finite(s.vx) || !finite(s.vy)) errors.add(i18n("恒星 %s 数值无效", "Star %s has invalid values", i + 1))
            if (!finite(s.radius) || s.radius !in MIN_STAR_RADIUS..MAX_STAR_RADIUS) errors.add(i18n("恒星 %s 半径超出范围", "Star %s radius is out of range", i + 1))
        }
        scenario.planets.forEachIndexed { i, p ->
            if (!finite(p.x) || !finite(p.y) || !finite(p.vx) || !finite(p.vy)) errors.add(i18n("行星 %s 数值无效", "Planet %s has invalid values", i + 1))
            if (!finite(p.radius) || p.radius !in MIN_PLANET_RADIUS..MAX_PLANET_RADIUS) errors.add(i18n("行星 %s 半径超出范围", "Planet %s radius is out of range", i + 1))
        }
        return errors
    }

    fun validateDevConfig(c: DevConfig): List<String> {
        val errors = mutableListOf<String>()
        fun range(name: String, v: Double, lo: Double, hi: Double) {
            if (!finite(v) || v < lo || v > hi) errors.add(i18n("%s 需在 %s–%s 之间", "%s must be between %s and %s", name, lo, hi))
        }
        range(i18n("引力倍率"), c.gravityMultiplier, 0.0, 100.0)
        range(i18n("恒星质量倍率"), c.starMassScaleMultiplier, 0.0, 100.0)
        c.starMassExponentOverride?.let { range(i18n("恒星质量指数覆盖"), it, 0.1, 5.0) }
        c.stableSecondsOverride?.let { range(i18n("稳定秒数覆盖"), it, 0.5, 60.0) }
        range(i18n("行星半径倍率"), c.planetRadiusScale, 0.05, 5.0)
        range(i18n("发射速度倍率"), c.launchSpeedScale, 0.05, 10.0)
        c.initialViewFractionOverride?.let { range(i18n("初始视野覆盖"), it, 0.01, 1.0) }
        c.maxZoomMultiplierOverride?.let { range(i18n("最大缩放覆盖"), it, 1.0, 20.0) }
        range(i18n("物理步长"), c.physicsStep, 0.0002, 0.05)
        if (c.maxSubSteps !in 1..40) errors.add(i18n("最大子步数需在 1–40 之间"))
        if (c.trajectoryPreviewSamples !in 0..60) errors.add(i18n("预测点数量需在 0–60 之间"))
        range(i18n("轨迹预览时长"), c.trajectoryPreviewSeconds, 0.3, 10.0)
        range(i18n("摇杆灵敏度"), c.launchSensitivity, 0.25, 2.0)
        range(i18n("发射功率曲线"), c.launchPowerCurve, 0.2, 4.0)
        range(i18n("摇杆死区"), c.launchDeadzone, 0.0, 0.8)
        range(i18n("摇杆半径"), c.joystickRadiusDp, 24.0, 200.0)
        range(i18n("背景星点密度"), c.backgroundStarDensity, 0.0, 500.0)
        range(i18n("轨迹线宽"), c.trailLineWidth, 0.5, 8.0)
        range(i18n("音乐音量"), c.musicVolume, 0.0, 1.0)
        range(i18n("音效音量"), c.sfxVolume, 0.0, 1.0)
        if (c.maxStars !in 1..64) errors.add(i18n("最大恒星数需在 1–64 之间"))
        if (c.maxPlanetsPerLevel !in 1..200) errors.add(i18n("每关最大行星数需在 1–200 之间"))
        if (c.maxCreatorBodies !in 1..500) errors.add(i18n("创造模式最大天体数需在 1–500 之间"))
        return errors
    }

    fun finite(v: Double): Boolean = !v.isNaN() && !v.isInfinite()
}
