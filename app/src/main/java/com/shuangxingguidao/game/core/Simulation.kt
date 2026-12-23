package com.shuangxingguidao.game.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

data class PlanetVisual(
    val id: Int,
    val x: Double,
    val y: Double,
    val radius: Double,
    val colorIndex: Int,
)

class SimStar(
    val id: Int,
    var x: Double,
    var y: Double,
    var vx: Double,
    var vy: Double,
    val radius: Double,
    val mass: Double,
    val fixed: Boolean,
) {
    var ax: Double = 0.0
    var ay: Double = 0.0
}

class SimPlanet(
    val id: Int,
    var x: Double,
    var y: Double,
    var vx: Double,
    var vy: Double,
    val radius: Double,
    val colorIndex: Int,
) {
    var ax: Double = 0.0
    var ay: Double = 0.0
}

data class WorldEvents(
    val simulatedSeconds: Double,
    val planetsLost: Int,
    val starsLost: Int,
)

/** Pure Jetpack-free physics world. Planets do not attract or collide with each other. */
class SimWorld(
    val gravity: Double,
    val bounds: RectD?,
    val stars: MutableList<SimStar>,
    val planets: MutableList<SimPlanet>,
    private val stepSeconds: Double,
    private val maxSubSteps: Int,
    private var starStarGravity: Boolean,
    private val starStarCollisions: Boolean,
) {
    private var accumulator = 0.0
    var simulatedTime: Double = 0.0
        private set
    private var initialized = false

    init {
        refreshAccelerations()
        initialized = true
    }

    companion object {
        fun fromLevel(level: LevelDef, tuning: GameTuning, withPlanets: Boolean = false): SimWorld {
            val massScale = level.starMassScale * tuning.starMassScaleMultiplier
            val exponent = tuning.starMassExponentOverride ?: level.starMassExponent
            val stars = level.stars.map {
                SimStar(it.id, it.x, it.y, 0.0, 0.0, it.radius,
                    starMass(it.radius, massScale, exponent), true)
            }.toMutableList()
            val planets = mutableListOf<SimPlanet>()
            return SimWorld(
                gravity = level.gravity * tuning.gravityMultiplier,
                bounds = RectD(level.mapW / 2.0, level.mapH / 2.0),
                stars = stars, planets = planets,
                stepSeconds = tuning.physicsStep, maxSubSteps = tuning.maxSubSteps,
                starStarGravity = false, starStarCollisions = false,
            )
        }

        fun fromScenario(scenario: ScenarioDef, tuning: GameTuning, starStarGravity: Boolean): SimWorld {
            val massScale = scenario.starMassScale * tuning.starMassScaleMultiplier
            val exponent = tuning.starMassExponentOverride ?: scenario.starMassExponent
            val stars = scenario.stars.map {
                SimStar(it.id, it.x, it.y, it.vx, it.vy, it.radius,
                    starMass(it.radius, massScale, exponent), false)
            }.toMutableList()
            val planets = scenario.planets.map {
                SimPlanet(it.id, it.x, it.y, it.vx, it.vy,
                    it.radius * tuning.planetRadiusScale, it.colorIndex)
            }.toMutableList()
            return SimWorld(
                gravity = scenario.gravity * tuning.gravityMultiplier,
                bounds = null, stars = stars, planets = planets,
                stepSeconds = tuning.physicsStep, maxSubSteps = tuning.maxSubSteps,
                starStarGravity = starStarGravity, starStarCollisions = true,
            )
        }

        fun empty(): SimWorld = SimWorld(
            gravity = 1_000_000.0, bounds = null, stars = mutableListOf(), planets = mutableListOf(),
            stepSeconds = 1.0 / 240.0, maxSubSteps = 10, starStarGravity = false, starStarCollisions = false,
        )
    }

    fun addPlanet(planet: SimPlanet) { planets.add(planet) }

    /** Rebuilds a saved in-flight set with forces recomputed before the next physics step. */
    fun restoreSimulatedState(time: Double, savedPlanets: List<SimPlanet>) {
        planets.clear()
        planets.addAll(savedPlanets)
        simulatedTime = time.coerceAtLeast(0.0)
        accumulator = 0.0
        refreshAccelerations()
    }

    fun setStarStarGravity(on: Boolean) {
        if (on == starStarGravity) return
        starStarGravity = on
        refreshAccelerations()
    }

    private fun refreshAccelerations() {
        for (s in stars) { s.ax = 0.0; s.ay = 0.0 }
        for (p in planets) { p.ax = 0.0; p.ay = 0.0 }
        for (p in planets) {
            for (s in stars) {
                val dx = s.x - p.x
                val dy = s.y - p.y
                var d2 = dx * dx + dy * dy
                val minD = s.radius + p.radius
                if (d2 < minD * minD) d2 = minD * minD
                if (d2 <= 1e-12) continue
                val inv = gravity * s.mass / (d2 * sqrt(d2))
                p.ax += dx * inv
                p.ay += dy * inv
            }
        }
        if (starStarGravity) {
            for (i in stars.indices) {
                val a = stars[i]
                for (j in i + 1 until stars.size) {
                    val b = stars[j]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    var d2 = dx * dx + dy * dy
                    val minD = a.radius + b.radius
                    if (d2 < minD * minD) d2 = minD * minD
                    if (d2 <= 1e-12) continue
                    val k = gravity / (d2 * sqrt(d2))
                    a.ax += dx * k * b.mass
                    a.ay += dy * k * b.mass
                    b.ax -= dx * k * a.mass
                    b.ay -= dy * k * a.mass
                }
            }
        }
    }

    /** Advances real time using fixed steps. Returns number of simulated seconds actually consumed. */
    fun advance(realDt: Double): WorldEvents {
        if (realDt <= 0.0) return WorldEvents(0.0, 0, 0)
        accumulator += realDt.coerceAtMost(0.05)
        var steps = 0
        var simSeconds = 0.0
        var planetLost = 0
        var starLost = 0
        while (accumulator >= stepSeconds && steps < maxSubSteps) {
            val ev = stepFixed()
            accumulator -= stepSeconds
            simSeconds += stepSeconds
            planetLost += ev.planetsLost
            starLost += ev.starsLost
            steps++
        }
        if (steps == maxSubSteps) accumulator = 0.0
        simulatedTime += simSeconds
        return WorldEvents(simSeconds, planetLost, starLost)
    }

    /** Same fixed-step physics, but with a creator time multiplier and a bounded catch-up budget. */
    fun advanceWithTimeScale(realDt: Double, timeScale: Double, maxSteps: Int): WorldEvents {
        if (realDt <= 0.0 || timeScale <= 0.0) return WorldEvents(0.0, 0, 0)
        accumulator += realDt.coerceAtMost(0.05) * timeScale.coerceIn(0.25, 10.0)
        var steps = 0
        var simSeconds = 0.0
        var planetLost = 0
        var starLost = 0
        while (accumulator >= stepSeconds && steps < maxSteps) {
            val ev = stepFixed()
            accumulator -= stepSeconds
            simSeconds += stepSeconds
            planetLost += ev.planetsLost
            starLost += ev.starsLost
            steps++
        }
        if (steps == maxSteps && accumulator > 0.0) accumulator = 0.0
        simulatedTime += simSeconds
        return WorldEvents(simSeconds, planetLost, starLost)
    }

    fun stepOnce(): WorldEvents = stepFixed()

    private fun stepFixed(): WorldEvents {
        val dt = stepSeconds
        for (p in planets) {
            p.vx += p.ax * dt * 0.5
            p.vy += p.ay * dt * 0.5
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
        for (s in stars) {
            if (s.fixed) continue
            s.vx += s.ax * dt * 0.5
            s.vy += s.ay * dt * 0.5
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        refreshAccelerations()
        for (p in planets) {
            p.vx += p.ax * dt * 0.5
            p.vy += p.ay * dt * 0.5
        }
        for (s in stars) {
            if (s.fixed) continue
            s.vx += s.ax * dt * 0.5
            s.vy += s.ay * dt * 0.5
        }

        var lostPlanets = 0
        var lostStars = 0

        // Planet/star overlap -> planet is recycled. No planet/planet collisions or gravity.
        val deadPlanets = HashSet<Int>()
        if (planets.isNotEmpty() && stars.isNotEmpty()) {
            for (p in planets) {
                for (s in stars) {
                    val dx = p.x - s.x
                    val dy = p.y - s.y
                    val rr = p.radius + s.radius
                    if (dx * dx + dy * dy <= rr * rr) {
                        deadPlanets.add(p.id)
                        break
                    }
                }
            }
        }

        // Out-of-bounds recycled in bounded levels.
        if (bounds != null) {
            for (p in planets) {
                if (!bounds.contains(p.x, p.y)) deadPlanets.add(p.id)
            }
        }

        // Star-star collisions only in creator-style worlds.
        val deadStars = HashSet<Int>()
        if (starStarCollisions && stars.size > 1) {
            for (i in stars.indices) {
                for (j in i + 1 until stars.size) {
                    val a = stars[i]
                    val b = stars[j]
                    val dx = a.x - b.x
                    val dy = a.y - b.y
                    val rr = a.radius + b.radius
                    if (dx * dx + dy * dy <= rr * rr) {
                        deadStars.add(a.id)
                        deadStars.add(b.id)
                    }
                }
            }
        }

        if (deadPlanets.isNotEmpty()) {
            val n = planets.size
            planets.removeAll { deadPlanets.contains(it.id) }
            lostPlanets += n - planets.size
        }
        if (deadStars.isNotEmpty()) {
            val n = stars.size
            stars.removeAll { deadStars.contains(it.id) }
            lostStars += n - stars.size
        }
        if (deadPlanets.isNotEmpty() || deadStars.isNotEmpty()) {
            refreshAccelerations()
        }
        return WorldEvents(dt, lostPlanets, lostStars)
    }

    fun starHitAt(x: Double, y: Double, extraRadius: Double): Boolean {
        for (s in stars) {
            val rr = s.radius + extraRadius
            val dx = x - s.x
            val dy = y - s.y
            if (dx * dx + dy * dy <= rr * rr) return true
        }
        return false
    }

    fun totalEnergyForTest(): Double {
        var e = 0.0
        for (p in planets) e += 0.5 * (p.vx * p.vx + p.vy * p.vy)
        return e
    }
}

/**
 * A playable level: hand of fixed-radius planets, one ready placement, reverse-slingshot launch,
 * recycling refunds and a continuous 5 second stability countdown.
 */
class LevelSession(
    val level: LevelDef,
    val tuning: GameTuning,
    val starStarGravity: Boolean = false,
    restore: EndlessSave? = null,
) {
    val world: SimWorld = SimWorld.fromLevel(level, tuning)
    val planetRadius: Double = level.planetRadius * tuning.planetRadiusScale
    val stabilitySeconds: Double = tuning.stableSecondsOverride ?: level.stableSeconds
    val totalPlanets: Int = level.planetCount
    var hand: Int = level.planetCount
        private set
    var ready: PlanetVisual? = null
        private set
    var stableTime: Double = 0.0
        private set
    var won: Boolean = false
        private set
    var endlessMode: Boolean = false
        private set
    var longestStableSeconds: Double = 0.0
        private set
    var recoverCount: Int = 0
        private set
    var nextColor: Int = 0
        private set
    var elapsedTime: Double = 0.0
        private set

    init {
        if (restore != null) restoreFrom(restore)
    }

    fun mapBounds(): RectD = RectD(level.mapW / 2.0, level.mapH / 2.0)

    fun canPlace(x: Double, y: Double): Boolean {
        if (!mapBounds().contains(x, y)) return false
        if (world.starHitAt(x, y, planetRadius)) return false
        return true
    }

    /** Returns true if placement/move succeeded. A ready planet exists when this returns true. */
    fun placeReady(x: Double, y: Double): Boolean {
        if (won && !endlessMode) return false
        if (!canPlace(x, y)) return false
        if (ready != null) {
            ready = ready!!.copy(x = x, y = y)
            stableTime = 0.0
            return true
        }
        if (hand <= 0) return false
        ready = PlanetVisual(
            id = newId("p").hashCode(),
            x = x, y = y, radius = planetRadius,
            colorIndex = nextColor % PLANET_COLOR_COUNT,
        )
        nextColor++
        hand--
        stableTime = 0.0
        return true
    }

    fun launchReady(vx: Double, vy: Double): Boolean {
        val r = ready ?: return false
        if (vx == 0.0 && vy == 0.0) return false
        world.addPlanet(SimPlanet(r.id, r.x, r.y, vx, vy, r.radius, r.colorIndex))
        ready = null
        return true
    }

    /**
     * Advances the simulation. While a planet is placed but not launched the world is frozen.
     * Returns number of newly recycled planets.
     */
    fun advance(realDt: Double): Int {
        if ((won && !endlessMode) || ready != null) return 0
        val ev = world.advance(realDt)
        if (ev.simulatedSeconds <= 0.0) return 0
        elapsedTime += ev.simulatedSeconds
        var lost = 0
        if (ev.planetsLost > 0) {
            lost = ev.planetsLost
            recoverCount += ev.planetsLost
            hand += ev.planetsLost
            stableTime = 0.0
        }
        if (hand == 0 && ready == null) {
            stableTime += ev.simulatedSeconds
            if (stableTime > longestStableSeconds) longestStableSeconds = stableTime
        }
        if (lost == 0 && stableTime >= stabilitySeconds) {
            won = true
        }
        return lost
    }

    /** Unlock the win state: continue simulating from the current stable timer without another victory. */
    fun continueAfterWin(): Boolean {
        if (!won) return false
        endlessMode = true
        return true
    }

    fun countAlive(): Int = world.planets.size

    /** Snapshot the current endless run, including all in-flight planet vectors. */
    fun snapshotEndless(savedAt: Long): EndlessSave? {
        if (!endlessMode) return null
        return EndlessSave(
            levelId = level.id,
            savedAt = savedAt,
            elapsedTime = elapsedTime,
            stableTime = stableTime,
            longestStableSeconds = longestStableSeconds,
            recoverCount = recoverCount,
            hand = hand,
            nextColor = nextColor,
            worldTime = world.simulatedTime,
            planets = world.planets.map {
                SavedPlanet(it.id, it.x, it.y, it.vx, it.vy, it.radius, it.colorIndex)
            },
            ready = ready?.let {
                SavedReadyPlanet(it.id, it.x, it.y, it.radius, it.colorIndex)
            },
        )
    }

    private fun restoreFrom(save: EndlessSave) {
        if (save.levelId != level.id) return
        world.restoreSimulatedState(
            time = save.worldTime,
            savedPlanets = save.planets.map {
                SimPlanet(it.id, it.x, it.y, it.vx, it.vy, it.radius, it.colorIndex)
            },
        )
        ready = save.ready?.let {
            PlanetVisual(it.id, it.x, it.y, it.radius, it.colorIndex)
        }
        hand = save.hand.coerceIn(0, totalPlanets)
        nextColor = save.nextColor.coerceAtLeast(0)
        elapsedTime = save.elapsedTime.coerceAtLeast(0.0)
        stableTime = save.stableTime.coerceAtLeast(0.0)
        longestStableSeconds = maxOf(save.longestStableSeconds, stableTime)
        recoverCount = save.recoverCount.coerceAtLeast(0)
        won = true
        endlessMode = true
    }

    /** Predicted dotted path for the current ready planet and launch velocity. */
    fun predictTrajectory(vx: Double, vy: Double, samples: Int = 10): MutableList<Pair<Double, Double>> {
        val r = ready ?: return mutableListOf()
        if (!tuning.predictionEnabled) return mutableListOf()
        return predictPathFrom(r.x, r.y, r.radius, vx, vy, samples)
    }

    /** Like [predictTrajectory] but works without a ready planet; used for advisory ghost hints. */
    fun predictPathFrom(
        x0: Double,
        y0: Double,
        radius: Double,
        vx: Double,
        vy: Double,
        samples: Int = 10,
    ): MutableList<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        if (samples <= 0) return out
        var x = x0
        var y = y0
        var pvx = vx
        var pvy = vy
        val dt = tuning.physicsStep.coerceAtMost(1.0 / 120.0)
        val maxTime = tuning.trajectoryPreviewSeconds.coerceIn(0.2, 10.0)
        val checkEvery = 4
        var t = 0.0
        var counter = 0
        val path = mutableListOf<Pair<Double, Double>>()
        val bounds = mapBounds()
        while (t < maxTime) {
            // Star-only acceleration, matching the target particle's flight path.
            var ax = 0.0
            var ay = 0.0
            for (s in world.stars) {
                val dx = s.x - x
                val dy = s.y - y
                var d2 = dx * dx + dy * dy
                val minD = s.radius + radius
                if (d2 < minD * minD) d2 = minD * minD
                val k = world.gravity * s.mass / (d2 * sqrt(d2))
                ax += dx * k
                ay += dy * k
            }
            pvx += ax * dt
            pvy += ay * dt
            x += pvx * dt
            y += pvy * dt
            t += dt
            counter++
            if (world.starHitAt(x, y, radius) || !bounds.contains(x, y)) break
            if (counter % checkEvery == 0) path.add(x to y)
        }
        if (path.isNotEmpty()) {
            val n = path.size
            val wanted = samples.coerceAtLeast(2)
            for (i in 0 until wanted) {
                val index = if (wanted == 1) n - 1 else (i.toLong() * (n - 1) / (wanted - 1)).toInt()
                out.add(path[index])
            }
        }
        return out
    }

    /**
     * Predicts a long-lived hint orbit using the same fixed-step Verlet physics as gameplay.
     * Unlike the short ready-planet preview this is not limited by trajectoryPreviewSeconds.
     */
    fun predictHintPath(
        x0: Double,
        y0: Double,
        radius: Double,
        vx: Double,
        vy: Double,
        duration: Double,
        samples: Int,
    ): MutableList<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        val wanted = samples.coerceAtLeast(2)
        if (duration <= 0.0) return out
        val temp = SimWorld.fromLevel(level, tuning)
        temp.addPlanet(SimPlanet(newId("hint").hashCode(), x0, y0, vx, vy, radius, 0))
        val totalSteps = (duration / tuning.physicsStep).toInt().coerceAtLeast(1)
        val every = (totalSteps / (wanted - 1)).coerceAtLeast(1)
        out.add(x0 to y0)
        var steps = 0
        while (steps < totalSteps) {
            val ev = temp.stepOnce()
            steps++
            if (ev.planetsLost > 0 || temp.planets.isEmpty()) break
            if (steps % every == 0 || steps == totalSteps) {
                val p = temp.planets.firstOrNull() ?: break
                out.add(p.x to p.y)
            }
        }
        return out
    }

    fun resetTuning(t: GameTuning): LevelSession = LevelSession(level, t, starStarGravity)
}
