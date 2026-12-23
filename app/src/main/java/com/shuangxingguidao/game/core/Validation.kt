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
        if (level.name.isBlank()) errors.add("关卡名不能为空")
        if (level.name.length > 60) errors.add("关卡名过长")
        if (!finite(level.mapW) || level.mapW !in MIN_MAP..MAX_MAP) errors.add("地图宽度需在 $MIN_MAP–$MAX_MAP 之间")
        if (!finite(level.mapH) || level.mapH !in MIN_MAP..MAX_MAP) errors.add("地图高度需在 $MIN_MAP–$MAX_MAP 之间")
        if (level.planetCount !in 1..maxPlanets) errors.add("需要行星数量需在 1–$maxPlanets 之间")
        if (!finite(level.stableSeconds) || level.stableSeconds !in 0.5..30.0) errors.add("稳定秒数需在 0.5–30 之间")
        if (!finite(level.gravity) || level.gravity !in MIN_GRAVITY..MAX_GRAVITY) errors.add("引力常数超出范围")
        if (!finite(level.starMassScale) || level.starMassScale !in 0.001..1000.0) errors.add("恒星质量系数超出范围")
        if (!finite(level.starMassExponent) || level.starMassExponent !in 0.1..5.0) errors.add("恒星质量指数需在 0.1–5 之间")
        if (!finite(level.planetRadius) || level.planetRadius !in MIN_PLANET_RADIUS..MAX_PLANET_RADIUS) errors.add("行星半径需在 $MIN_PLANET_RADIUS–$MAX_PLANET_RADIUS 之间")
        if (!finite(level.launchMin) || level.launchMin !in 0.0..10000.0) errors.add("最小发射速度超出范围")
        if (!finite(level.launchMax) || level.launchMax !in 0.0..10000.0) errors.add("最大发射速度超出范围")
        if (level.launchMin > level.launchMax) errors.add("最小发射速度不能大于最大发射速度")
        if (!finite(level.initialViewFraction) || level.initialViewFraction !in 0.01..1.0) errors.add("初始视野比例需在 0.01–1 之间")
        if (!finite(level.maxZoomMultiplier) || level.maxZoomMultiplier !in 1.0..12.0) errors.add("最大缩放倍数需在 1–12 之间")
        if (!finite(level.gridStep) || level.gridStep !in 2.0..2000.0) errors.add("网格步长超出范围")
        if (level.stars.isEmpty()) errors.add("至少需要 1 颗恒星")
        if (level.stars.size > maxStars) errors.add("恒星数量不能超过 $maxStars 颗")
        val ids = hashSetOf<Int>()
        for ((i, s) in level.stars.withIndex()) {
            if (!ids.add(s.id)) errors.add("恒星 ${i + 1} 的 ID 重复")
            if (!finite(s.x) || !finite(s.y)) errors.add("恒星 ${i + 1} 坐标无效")
            if (!finite(s.radius) || s.radius !in MIN_STAR_RADIUS..MAX_STAR_RADIUS) errors.add("恒星 ${i + 1} 半径需在 $MIN_STAR_RADIUS–$MAX_STAR_RADIUS 之间")
            if (abs(s.x) > level.mapW / 2 || abs(s.y) > level.mapH / 2) errors.add("恒星 ${i + 1} 在地图外")
        }
        return errors
    }

    fun validateScenario(scenario: ScenarioDef, maxBodies: Int = 160): List<String> {
        val errors = mutableListOf<String>()
        if (scenario.name.isBlank()) errors.add("场景名不能为空")
        if (scenario.name.length > 60) errors.add("场景名过长")
        if (!finite(scenario.gravity) || scenario.gravity !in MIN_GRAVITY..MAX_GRAVITY) errors.add("引力常数超出范围")
        if (!finite(scenario.starMassScale) || scenario.starMassScale !in 0.001..1000.0) errors.add("恒星质量系数超出范围")
        if (!finite(scenario.starMassExponent) || scenario.starMassExponent !in 0.1..5.0) errors.add("恒星质量指数需在 0.1–5 之间")
        if (scenario.stars.size + scenario.planets.size > maxBodies) errors.add("天体总数不能超过 $maxBodies")
        scenario.stars.forEachIndexed { i, s ->
            if (!finite(s.x) || !finite(s.y) || !finite(s.vx) || !finite(s.vy)) errors.add("恒星 ${i + 1} 数值无效")
            if (!finite(s.radius) || s.radius !in MIN_STAR_RADIUS..MAX_STAR_RADIUS) errors.add("恒星 ${i + 1} 半径超出范围")
        }
        scenario.planets.forEachIndexed { i, p ->
            if (!finite(p.x) || !finite(p.y) || !finite(p.vx) || !finite(p.vy)) errors.add("行星 ${i + 1} 数值无效")
            if (!finite(p.radius) || p.radius !in MIN_PLANET_RADIUS..MAX_PLANET_RADIUS) errors.add("行星 ${i + 1} 半径超出范围")
        }
        return errors
    }

    fun validateDevConfig(c: DevConfig): List<String> {
        val errors = mutableListOf<String>()
        fun range(name: String, v: Double, lo: Double, hi: Double) {
            if (!finite(v) || v < lo || v > hi) errors.add("$name 需在 $lo–$hi 之间")
        }
        range("引力倍率", c.gravityMultiplier, 0.0, 100.0)
        range("恒星质量倍率", c.starMassScaleMultiplier, 0.0, 100.0)
        c.starMassExponentOverride?.let { range("恒星质量指数覆盖", it, 0.1, 5.0) }
        c.stableSecondsOverride?.let { range("稳定秒数覆盖", it, 0.5, 60.0) }
        range("行星半径倍率", c.planetRadiusScale, 0.05, 5.0)
        range("发射速度倍率", c.launchSpeedScale, 0.05, 10.0)
        c.initialViewFractionOverride?.let { range("初始视野覆盖", it, 0.01, 1.0) }
        c.maxZoomMultiplierOverride?.let { range("最大缩放覆盖", it, 1.0, 20.0) }
        range("物理步长", c.physicsStep, 0.0002, 0.05)
        if (c.maxSubSteps !in 1..40) errors.add("最大子步数需在 1–40 之间")
        if (c.trajectoryPreviewSamples !in 0..60) errors.add("预测点数量需在 0–60 之间")
        range("轨迹预览时长", c.trajectoryPreviewSeconds, 0.3, 10.0)
        range("摇杆灵敏度", c.launchSensitivity, 0.25, 2.0)
        range("发射功率曲线", c.launchPowerCurve, 0.2, 4.0)
        range("摇杆死区", c.launchDeadzone, 0.0, 0.8)
        range("摇杆半径", c.joystickRadiusDp, 24.0, 200.0)
        range("背景星点密度", c.backgroundStarDensity, 0.0, 500.0)
        range("轨迹尾迹秒数", c.trailSeconds, 0.0, 8.0)
        range("轨迹线宽", c.trailLineWidth, 0.5, 8.0)
        range("音乐音量", c.musicVolume, 0.0, 1.0)
        range("音效音量", c.sfxVolume, 0.0, 1.0)
        if (c.maxStars !in 1..64) errors.add("最大恒星数需在 1–64 之间")
        if (c.maxPlanetsPerLevel !in 1..200) errors.add("每关最大行星数需在 1–200 之间")
        if (c.maxCreatorBodies !in 1..500) errors.add("创造模式最大天体数需在 1–500 之间")
        return errors
    }

    fun finite(v: Double): Boolean = !v.isNaN() && !v.isInfinite()
}
