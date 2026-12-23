package com.shuangxingguidao.game

import com.shuangxingguidao.game.core.BuiltinLevels
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.GameTuning
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.LevelHints
import com.shuangxingguidao.game.core.LevelSession
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.core.SavedPlanet
import com.shuangxingguidao.game.core.SavedReadyPlanet
import com.shuangxingguidao.game.core.SimPlanet
import com.shuangxingguidao.game.core.PlanetDef
import com.shuangxingguidao.game.core.ScenarioDef
import com.shuangxingguidao.game.core.SimWorld
import com.shuangxingguidao.game.core.StarDef
import com.shuangxingguidao.game.core.Validation
import com.shuangxingguidao.game.core.launchSpeedAtPull
import com.shuangxingguidao.game.core.joystickGeometry
import com.shuangxingguidao.game.core.starMass
import com.shuangxingguidao.game.data.ShareCodec
import com.shuangxingguidao.game.data.ShareCodeException
import com.shuangxingguidao.game.data.Profile
import com.shuangxingguidao.game.data.AppSettings
import com.shuangxingguidao.game.data.HintOrbitStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import org.json.JSONArray

class AppCoreTest {
    private val tuning = GameTuning()

    private fun level(
        stars: List<StarDef>,
        mapW: Double = 2400.0,
        mapH: Double = 1350.0,
        planets: Int = 1,
        gravity: Double = 0.0,
        stable: Double = 5.0,
    ) = LevelDef(
        id = "test", name = "测试", mapW = mapW, mapH = mapH,
        planetCount = planets, stableSeconds = stable, gravity = gravity,
        stars = stars.toMutableList(),
    )

    private fun scenario(
        stars: List<StarDef> = emptyList(),
        planets: List<PlanetDef> = emptyList(),
        gravity: Double = 1_000_000.0,
    ) = ScenarioDef(
        id = "scene-test", name = "测试场景", gravity = gravity,
        stars = stars.toMutableList(), planets = planets.toMutableList(),
    )

    private fun advance(session: LevelSession, seconds: Double) {
        var remaining = seconds
        while (remaining > 0) {
            val step = minOf(0.02, remaining)
            session.advance(step)
            remaining -= step
        }
    }

    private fun advance(world: SimWorld, seconds: Double) {
        var remaining = seconds
        while (remaining > 0) {
            val step = minOf(0.02, remaining)
            world.advance(step)
            remaining -= step
        }
    }

    @Test fun starMassGrowsWithRadius() {
        val small = starMass(26.0, 4.0, 3.0)
        val large = starMass(52.0, 4.0, 3.0)
        assertEquals(4.0, small, 1e-9)
        assertEquals(32.0, large, 1e-9)
        assertTrue(large > small)
    }

    @Test fun placementConsumesHandAndPausesWorld() {
        val session = LevelSession(level(listOf(StarDef(1, 0.0, 0.0, 20.0)), planets = 1), tuning)
        assertEquals(1, session.hand)
        assertTrue(session.placeReady(400.0, 0.0))
        assertEquals(0, session.hand)
        assertTrue(session.advance(0.5) == 0)
        assertEquals(0.0, session.world.simulatedTime, 1e-9)
        assertEquals(0.0, session.stableTime, 1e-9)
    }

    @Test fun singlePlanetCanWinAfterContinuousStability() {
        val session = LevelSession(level(listOf(StarDef(1, 0.0, 0.0, 20.0)), planets = 1), tuning)
        assertTrue(session.placeReady(400.0, 0.0))
        assertTrue(session.launchReady(0.0, 10.0))
        advance(session, 5.4)
        assertTrue(session.won)
        assertEquals(0, session.hand)
        assertTrue(session.recoverCount == 0)
    }

    @Test fun starCollisionRecyclesPlanetAndNeverFails() {
        val session = LevelSession(level(listOf(StarDef(1, 0.0, 0.0, 20.0)), planets = 1), tuning)
        assertTrue(session.placeReady(100.0, 0.0))
        assertTrue(session.launchReady(-300.0, 0.0))
        advance(session, 1.5)
        assertFalse(session.won)
        assertEquals(1, session.hand)
        assertEquals(1, session.recoverCount)
        assertEquals(0, session.world.planets.size)
        assertEquals(0.0, session.stableTime, 1e-9)
    }

    @Test fun leavingMapRecyclesPlanet() {
        val session = LevelSession(
            level(listOf(StarDef(1, 0.0, 0.0, 6.0)), mapW = 400.0, mapH = 400.0, planets = 1),
            tuning,
        )
        assertTrue(session.placeReady(150.0, 0.0))
        assertTrue(session.launchReady(500.0, 0.0))
        advance(session, 0.6)
        assertEquals(1, session.hand)
        assertEquals(1, session.recoverCount)
        assertEquals(0, session.world.planets.size)
        assertFalse(session.won)
    }

    @Test fun losingPlanetResetsFinalStabilityCountdown() {
        val session = LevelSession(
            level(
                listOf(StarDef(1, 0.0, 0.0, 20.0)),
                mapW = 4000.0, mapH = 2000.0, planets = 2,
            ),
            tuning,
        )
        assertTrue(session.placeReady(400.0, 0.0))
        assertTrue(session.launchReady(0.0, 5.0))
        assertTrue(session.placeReady(100.0, 0.0))
        assertTrue(session.launchReady(-300.0, 0.0))
        advance(session, 0.5)
        assertFalse(session.won)
        assertEquals(1, session.hand)
        assertEquals(1, session.recoverCount)
        assertEquals(0.0, session.stableTime, 1e-9)
        assertEquals(1, session.world.planets.size)
    }

    @Test fun planetsDoNotAttractOrCollideWithEachOther() {
        val world = SimWorld.fromScenario(
            scenario(
                planets = listOf(
                    PlanetDef(1, -100.0, 0.0, 6.0, 50.0, 0.0),
                    PlanetDef(2, 100.0, 0.0, 6.0, -50.0, 0.0),
                ),
            ),
            tuning,
            starStarGravity = false,
        )
        advance(world, 2.2)
        assertEquals(2, world.planets.size)
        // They cross through each other around x=0.
        assertTrue(world.planets.any { it.x > 0 })
        assertTrue(world.planets.any { it.x < 0 })
    }

    @Test fun planetIsRecycledWhenItHitsAStarInScenario() {
        val world = SimWorld.fromScenario(
            scenario(
                stars = listOf(StarDef(1, 0.0, 0.0, 20.0)),
                planets = listOf(PlanetDef(1, 100.0, 0.0, 6.0, -200.0, 0.0)),
            ),
            tuning,
            starStarGravity = false,
        )
        advance(world, 1.2)
        assertEquals(0, world.planets.size)
        assertEquals(1, world.stars.size)
    }

    @Test fun starsCollideAndBothDisappear() {
        val world = SimWorld.fromScenario(
            scenario(
                stars = listOf(
                    StarDef(1, -50.0, 0.0, 30.0, 100.0, 0.0),
                    StarDef(2, 50.0, 0.0, 30.0, -100.0, 0.0),
                ),
            ),
            tuning,
            starStarGravity = false,
        )
        advance(world, 0.5)
        assertEquals(0, world.stars.size)
    }

    @Test fun starStarGravityCanBeToggled() {
        val src = scenario(
            stars = listOf(StarDef(1, -200.0, 0.0, 26.0), StarDef(2, 200.0, 0.0, 26.0)),
        )
        val off = SimWorld.fromScenario(src, tuning, starStarGravity = false)
        val on = SimWorld.fromScenario(src, tuning, starStarGravity = true)
        advance(off, 0.5)
        advance(on, 0.5)
        assertEquals(-200.0, off.stars[0].x, 1e-6)
        assertTrue(on.stars[0].x > -200.0)
        on.setStarStarGravity(false)
        val frozen = on.stars[0].x
        advance(on, 0.2)
        assertNotEquals(frozen, on.stars[0].x)
    }

    @Test fun builtInLevelsAreValidAndProgressivelyCounted() {
        assertEquals(10, BuiltinLevels.levels.size)
        assertEquals(listOf(3, 4, 4, 5, 6, 6, 7, 8, 8, 9), BuiltinLevels.levels.map { it.planetCount })
        assertEquals(10, BuiltinLevels.levels.map { it.id }.toSet().size)
        assertEquals(10, BuiltinLevels.levels.map { it.stars.map { s -> Triple(s.x, s.y, s.radius) } }.toSet().size)
        for (level in BuiltinLevels.levels) {
            assertTrue(level.name, Validation.validateLevel(level, 12, 20).isEmpty())
        }
    }

    @Test fun everyBuiltInLevelHasAStableStackedSolution() {
        // The production hint table and the player-facing hint ghost must stay solvable.
        assertEquals(BuiltinLevels.levels.size, LevelHints.all.size)
        BuiltinLevels.levels.forEach { level ->
            val sol = LevelHints.forLevel(level.id) ?: error("${level.name} missing hint")
            val speed = kotlin.math.hypot(sol.vx, sol.vy)
            assertTrue("${level.name} speed $speed", speed >= level.launchMin && speed <= level.launchMax)
            val session = LevelSession(level.deepCopy(), tuning)
            assertTrue("${level.name} placement", session.canPlace(sol.x, sol.y))
            repeat(level.planetCount) {
                assertTrue(session.placeReady(sol.x, sol.y))
                assertTrue(session.launchReady(sol.vx, sol.vy))
            }
            assertEquals(0, session.hand)
            advance(session, 5.4)
            assertTrue("${level.name} should be winnable; recovered=${session.recoverCount}", session.won)
        }
    }

    @Test fun everyHintOrbitsItsStarSystemForTenMinutes() {
        assertEquals(BuiltinLevels.levels.size, LevelHints.all.size)
        BuiltinLevels.levels.forEach { level ->
            val hint = LevelHints.forLevel(level.id) ?: error("${level.name} missing hint")
            val speed = kotlin.math.hypot(hint.vx, hint.vy)
            assertTrue("${level.name} hint speed $speed", speed >= level.launchMin && speed <= level.launchMax)
            assertTrue("${level.name} hint start", level.mapW / 2 >= kotlin.math.abs(hint.x))
            assertTrue("${level.name} hint start Y", level.mapH / 2 >= kotlin.math.abs(hint.y))
            assertTrue("${level.name} hint display horizon", hint.displaySeconds > 0.0)
            assertEquals(600.0, hint.verifiedSeconds, 1e-9)

            val world = SimWorld.fromLevel(level.deepCopy(), tuning)
            world.addPlanet(
                SimPlanet(1, hint.x, hint.y, hint.vx, hint.vy, level.planetRadius, 0),
            )
            val steps = (hint.verifiedSeconds / tuning.physicsStep).toInt()
            var winding = 0.0
            var previous = hint.x to hint.y
            for (step in 0 until steps) {
                val ev = world.stepOnce()
                assertEquals("${level.name} lost planet at step $step", 0, ev.planetsLost)
                assertTrue("${level.name} disappeared at step $step", world.planets.isNotEmpty())
                val p = world.planets[0]
                val ax = previous.first - hint.orbitCenterX
                val ay = previous.second - hint.orbitCenterY
                val bx = p.x - hint.orbitCenterX
                val by = p.y - hint.orbitCenterY
                winding += kotlin.math.atan2(ax * by - ay * bx, ax * bx + ay * by)
                previous = p.x to p.y
            }
            assertTrue(
                "${level.name} only wound ${winding} rad",
                kotlin.math.abs(winding) >= hint.minTurns * 2.0 * Math.PI,
            )
        }
    }

    @Test fun retainedPreviewHintsCanStillClearTheirLevels() {
        assertEquals(BuiltinLevels.levels.size, LevelHints.previewAll.size)
        BuiltinLevels.levels.forEach { level ->
            val hint = LevelHints.previewForLevel(level.id) ?: error("${level.name} missing preview hint")
            val speed = kotlin.math.hypot(hint.vx, hint.vy)
            assertTrue("${level.name} preview speed $speed", speed >= level.launchMin && speed <= level.launchMax)
            val session = LevelSession(level.deepCopy(), tuning)
            assertTrue("${level.name} preview placement", session.canPlace(hint.x, hint.y))
            repeat(level.planetCount) {
                assertTrue(session.placeReady(hint.x, hint.y))
                assertTrue(session.launchReady(hint.vx, hint.vy))
            }
            advance(session, 5.4)
            assertTrue("${level.name} preview should be winnable", session.won)
        }
    }

    @Test fun hintPathPredictionStaysInsideTheMap() {
        val level = BuiltinLevels.byId("core-01")!!
        val hint = LevelHints.forLevel("core-01")!!
        val session = LevelSession(level.deepCopy(), tuning)
        val path = session.predictHintPath(
            hint.x, hint.y, session.planetRadius, hint.vx, hint.vy, hint.displaySeconds, 180,
        )
        assertTrue(path.size > 80)
        assertEquals(hint.x, path.first().first, 1e-9)
        path.forEach { (x, y) ->
            assertTrue(kotlin.math.abs(x) <= level.mapW / 2.0)
            assertTrue(kotlin.math.abs(y) <= level.mapH / 2.0)
        }
    }

    @Test fun endlessSaveRoundTripsPlanetVectorsAndProfile() {
        val save = EndlessSave(
            id = "save-test",
            levelId = "core-01",
            savedAt = 123456789L,
            elapsedTime = 12.5,
            stableTime = 8.25,
            longestStableSeconds = 12.5,
            recoverCount = 2,
            hand = 1,
            nextColor = 4,
            worldTime = 12.5,
            planets = listOf(
                SavedPlanet(7, 100.0, -50.0, 10.0, 20.0, 6.0, 2),
                SavedPlanet(9, -200.0, 75.0, -5.0, -3.0, 6.0, 4),
            ),
            ready = SavedReadyPlanet(11, 300.0, 200.0, 6.0, 1),
        )
        assertEquals(save, EndlessSave.fromJson(JSONObject(save.toJson().toString())))
        val profile = Profile(endlessSaves = mutableMapOf("core-01" to mutableListOf(save)))
        val round = Profile.fromJson(JSONObject(profile.toJson().toString()))
        assertEquals(listOf(save), round.endlessSaves["core-01"])
    }

    @Test fun restoringEndlessSaveRestoresVectorsHandReadyAndTimers() {
        val level = level(
            listOf(StarDef(1, 0.0, 0.0, 20.0)),
            mapW = 4000.0, mapH = 2000.0, planets = 3,
        )
        val save = EndlessSave(
            id = "save-restore",
            levelId = "test",
            savedAt = 123L,
            elapsedTime = 30.0,
            stableTime = 7.5,
            longestStableSeconds = 12.0,
            recoverCount = 2,
            hand = 1,
            nextColor = 4,
            worldTime = 30.0,
            planets = listOf(SavedPlanet(7, 400.0, 0.0, 0.0, 10.0, 6.0, 2)),
            ready = SavedReadyPlanet(11, 300.0, 0.0, 6.0, 1),
        )
        val session = LevelSession(level, tuning, restore = save)
        assertTrue(session.won)
        assertTrue(session.endlessMode)
        assertEquals(1, session.hand)
        assertEquals(7.5, session.stableTime, 1e-9)
        assertEquals(12.0, session.longestStableSeconds, 1e-9)
        assertEquals(30.0, session.elapsedTime, 1e-9)
        assertEquals(2, session.recoverCount)
        assertEquals(4, session.nextColor)
        assertEquals(30.0, session.world.simulatedTime, 1e-9)
        assertEquals(1, session.world.planets.size)
        assertEquals(10.0, session.world.planets.single().vy, 1e-9)
        assertTrue(session.ready != null)
        assertEquals(0, session.advance(0.5))
        assertEquals(30.0, session.world.simulatedTime, 1e-9)
    }

    @Test fun endlessSnapshotCapturesCurrentSessionState() {
        val session = LevelSession(
            level(listOf(StarDef(1, 0.0, 0.0, 20.0)), mapW = 4000.0, mapH = 2000.0, planets = 1),
            tuning,
        )
        assertTrue(session.placeReady(400.0, 0.0))
        assertTrue(session.launchReady(0.0, 10.0))
        advance(session, 5.4)
        assertTrue(session.won)
        assertTrue(session.continueAfterWin())
        session.advance(1.0 / 240.0)
        val snapshot = session.snapshotEndless(777L)
        assertTrue(snapshot != null)
        val saved = snapshot!!
        assertEquals(1, saved.planets.size)
        assertEquals(session.world.planets.single().x, saved.planets.single().x, 1e-9)
        assertEquals(session.world.planets.single().vy, saved.planets.single().vy, 1e-9)
        assertEquals(session.stableTime, saved.stableTime, 1e-9)
        val restored = LevelSession(session.level, tuning, restore = saved)
        assertEquals(session.elapsedTime, restored.elapsedTime, 1e-9)
        assertEquals(session.stableTime, restored.stableTime, 1e-9)
        assertEquals(session.longestStableSeconds, restored.longestStableSeconds, 1e-9)
        assertEquals(session.world.planets.single().x, restored.world.planets.single().x, 1e-9)
    }

    @Test fun builtInMapsUseNewDimensionsAndLegacyMapsScaleOnce() {
        BuiltinLevels.levels.forEach { level ->
            assertEquals(3600.0, level.mapW, 1e-9)
            assertEquals(2025.0, level.mapH, 1e-9)
        }
        assertEquals(3600.0, BuiltinLevels.newBlank().mapW, 1e-9)
        assertEquals(2025.0, BuiltinLevels.newBlank().mapH, 1e-9)
        val legacy = LevelDef(
            id = "legacy", name = "旧关卡", mapW = 2400.0, mapH = 1350.0,
            stars = mutableListOf(StarDef(1, 123.0, -45.0, 20.0)),
        ).toJson().put("schema", 1)
        val migrated = LevelDef.fromJson(legacy)
        assertEquals(3600.0, migrated.mapW, 1e-9)
        assertEquals(2025.0, migrated.mapH, 1e-9)
        assertEquals(123.0, migrated.stars.single().x, 1e-9)
        val again = LevelDef.fromJson(migrated.toJson())
        assertEquals(3600.0, again.mapW, 1e-9)
        assertEquals(2025.0, again.mapH, 1e-9)
    }

    @Test fun continueAfterWinKeepsTimerAndResetsItOnRecycle() {
        val session = LevelSession(
            level(listOf(StarDef(1, 0.0, 0.0, 20.0)), mapW = 4000.0, mapH = 2000.0, planets = 1),
            tuning,
        )
        assertTrue(session.placeReady(900.0, 0.0))
        assertTrue(session.launchReady(-150.0, 0.0))
        var guard = 0
        while (!session.won && guard < 2000) {
            session.advance(1.0 / 240.0)
            guard++
        }
        assertTrue(session.won)
        val atWin = session.stableTime
        assertTrue(session.continueAfterWin())
        assertTrue(session.endlessMode)
        assertTrue(session.won)
        guard = 0
        while (session.hand == 0 && guard < 2000) {
            session.advance(1.0 / 240.0)
            guard++
        }
        assertEquals(1, session.hand)
        assertEquals(0.0, session.stableTime, 1e-9)
        assertTrue(session.longestStableSeconds > atWin)
        assertTrue(session.placeReady(900.0, 0.0))
        assertTrue(session.launchReady(-150.0, 0.0))
    }

    @Test fun profileRoundTripsLongestStableRecords() {
        val old = Profile.fromJson(JSONObject().put("completed", JSONArray().put("core-01")))
        assertEquals(5.0, old.longestStableTimes["core-01"] ?: -1.0, 1e-9)
        old.longestStableTimes["core-01"] = 12.75
        old.bestTimes["core-01"] = 9.5
        val round = Profile.fromJson(old.toJson())
        assertEquals(12.75, round.longestStableTimes["core-01"] ?: -1.0, 1e-9)
        assertEquals(9.5, round.bestTimes["core-01"] ?: -1.0, 1e-9)
    }

    @Test fun joystickActivationMaskStaysInsideSafeEdges() {
        val g = joystickGeometry(800f, 360f, 10f, 20f, 30f, 40f, 74f, 24f)
        assertTrue(g.radius > 0f)
        assertEquals(24f, g.cx - 10f - g.radius * 1.35f, 0.01f)
        assertEquals(360f - 40f - 24f, g.cy + g.radius * 1.35f, 0.01f)
        val squeezed = joystickGeometry(300f, 200f, 0f, 0f, 0f, 0f, 500f, 24f)
        assertTrue(squeezed.radius < 500f)
        assertTrue(squeezed.cx + squeezed.radius * 1.35f <= 300f - 24f + 0.01f)
        assertTrue(squeezed.cy - squeezed.radius * 1.35f >= 24f - 0.01f)
    }

    @Test fun creatorTimeScaleUsesFixedStepPhysics() {
        val world = SimWorld.fromScenario(
            scenario(
                stars = listOf(StarDef(1, 0.0, 0.0, 20.0)),
                planets = listOf(PlanetDef(1, 400.0, 0.0, 6.0, 0.0, 10.0)),
            ),
            tuning,
            starStarGravity = false,
        )
        val ev = world.advanceWithTimeScale(1.0 / 60.0, 10.0, 240)
        assertTrue(ev.simulatedSeconds > 0.15)
        assertTrue(ev.simulatedSeconds <= 0.17)
    }

    @Test fun newAppearanceSettingsRoundTrip() {
        val original = AppSettings(
            darkTheme = true,
            showGravityFields = false,
            starTextureFile = "star.png",
            planetTextureFile = "planet.png",
            hintOrbitStyle = HintOrbitStyle.PREVIEW,
        )
        val round = AppSettings.fromJson(original.toJson())
        assertTrue(round.darkTheme)
        assertFalse(round.showGravityFields)
        assertEquals("star.png", round.starTextureFile)
        assertEquals("planet.png", round.planetTextureFile)
        assertEquals(HintOrbitStyle.PREVIEW, round.hintOrbitStyle)
        assertEquals(HintOrbitStyle.ORBIT, AppSettings.fromJson(org.json.JSONObject()).hintOrbitStyle)
    }

    @Test fun invalidLevelAndDevConfigAreRejected() {
        val bad = LevelDef(id = "bad", name = "", stars = mutableListOf())
        assertTrue(Validation.validateLevel(bad, 12, 20).isNotEmpty())
        val badDev = DevConfig(maxSubSteps = 0, physicsStep = -1.0)
        assertTrue(Validation.validateDevConfig(badDev).isNotEmpty())
        assertTrue(Validation.validateDevConfig(DevConfig()).isEmpty())
    }

    @Test fun defaultJoystickFeelIsGentlerAndRemainsTunable() {
        val cfg = DevConfig()
        assertEquals(0.75, cfg.launchSensitivity, 1e-9)
        assertEquals(1.5, cfg.trajectoryPreviewSeconds, 1e-9)
        assertEquals(1.5, cfg.toTuning().trajectoryPreviewSeconds, 1e-9)
        val oldJson = JSONObject(cfg.toJson().toString())
        oldJson.remove("launchSensitivity")
        oldJson.remove("trajectoryPreviewSeconds")
        val migrated = DevConfig.fromJson(oldJson)
        assertEquals(0.75, migrated.launchSensitivity, 1e-9)
        assertEquals(1.5, migrated.trajectoryPreviewSeconds, 1e-9)
        assertTrue(Validation.validateDevConfig(migrated).isEmpty())

        val oldSpeed = launchSpeedAtPull(0.5, 1.0, 0.12, 1.0, 140.0, 900.0)
        val newSpeed = launchSpeedAtPull(0.5, cfg.launchSensitivity, cfg.launchDeadzone, cfg.launchPowerCurve, 140.0, 900.0)
        assertTrue(newSpeed < oldSpeed)
        assertEquals(900.0, launchSpeedAtPull(1.34, cfg.launchSensitivity, 0.12, 1.0, 140.0, 900.0), 1e-9)
        assertTrue(launchSpeedAtPull(0.01, 0.75, 0.12, 1.0, 140.0, 900.0) == 0.0)
    }

    @Test fun trajectoryPreviewStopsAtConfiguredDuration() {
        val session = LevelSession(
            level(listOf(StarDef(1, -1100.0, 0.0, 6.0)), planets = 1, gravity = 0.0),
            tuning,
        )
        assertTrue(session.placeReady(-500.0, 0.0))
        val path = session.predictTrajectory(100.0, 0.0, samples = 2)
        assertEquals(2, path.size)
        assertTrue(path.last().first in -355.0..-345.0)
    }

    @Test fun shareCodecRoundTripsLevelAndScenario() {
        val src = BuiltinLevels.levels.first().deepCopy()
        val code = ShareCodec.encodeLevel(src)
        assertTrue(code.startsWith("SX1."))
        val decoded = ShareCodec.decodeLevel(code)
        assertEquals(src.id, decoded.id)
        assertEquals(src.name, decoded.name)
        assertEquals(src.planetCount, decoded.planetCount)
        assertEquals(src.stars.size, decoded.stars.size)
        assertEquals(src.stars[0].radius, decoded.stars[0].radius, 1e-9)
        assertEquals(src.initialViewFraction, decoded.initialViewFraction, 1e-9)

        val scene = scenario(
            stars = listOf(StarDef(1, 10.0, 20.0, 30.0, 1.0, 2.0)),
            planets = listOf(PlanetDef(1, -50.0, 40.0, 6.0, 3.0, -4.0, 2)),
        )
        val sceneCode = ShareCodec.encodeScenario(scene)
        assertTrue(sceneCode.startsWith("SC1."))
        val decodedScene = ShareCodec.decodeScenario(sceneCode)
        assertEquals(scene.stars[0].vx, decodedScene.stars[0].vx, 1e-9)
        assertEquals(scene.planets[0].colorIndex, decodedScene.planets[0].colorIndex)
    }

    @Test fun shareCodecRejectsCorruptionAndWrongType() {
        val code = ShareCodec.encodeLevel(BuiltinLevels.levels.first())
        assertThrows<ShareCodeException> { ShareCodec.decodeScenario(code) }
        val broken = code.dropLast(2) + "zz"
        assertThrows<ShareCodeException> { ShareCodec.decodeLevel(broken) }
    }

    private inline fun <reified T : Throwable> assertThrows(noinline block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return
            throw AssertionError("Expected ${T::class.java.simpleName} but got ${e::class.java.simpleName}", e)
        }
        throw AssertionError("Expected ${T::class.java.simpleName} but nothing was thrown")
    }
}
