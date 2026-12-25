package com.shuangxingguidao.game.ui

import com.shuangxingguidao.game.core.i18n

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.DashPathEffect
import android.graphics.PathEffect
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import androidx.compose.ui.graphics.toArgb
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.LevelSession
import com.shuangxingguidao.game.core.LevelHint
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.core.SimStar
import com.shuangxingguidao.game.core.launchSpeedAtPull
import com.shuangxingguidao.game.core.joystickGeometry
import com.shuangxingguidao.game.data.OrbitTextureKind
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class GameUiState(
    val hand: Int = 0,
    val alive: Int = 0,
    val total: Int = 0,
    val ready: Boolean = false,
    val stableTime: Double = 0.0,
    val stableSeconds: Double = 5.0,
    val won: Boolean = false,
    val endless: Boolean = false,
    val longestStableTime: Double = 0.0,
    val recoverCount: Int = 0,
    val elapsedTime: Double = 0.0,
    val fps: Int = 60,
    val preparedSpeed: Double = 0.0,
    val charging: Boolean = false,
)

/**
 * Native hardware-accelerated game field. All gameplay rendering and multi-touch live here;
 * Compose only draws the HUD, pause and win overlays.
 */
class GameFieldView(
    context: Context,
    val level: LevelDef,
    val dev: DevConfig,
    private val onUiState: (GameUiState) -> Unit = {},
    private val onWin: (Double, Int) -> Unit = { _, _ -> },
    private val onSound: (String) -> Unit = {},
    private val onHint: (String) -> Unit = {},
    private val hint: LevelHint? = null,
    private val gravityFieldsVisible: Boolean = true,
    private val hintPreviewMode: Boolean = false,
    private val trailSeconds: Double = 4.0,
    restore: EndlessSave? = null,
) : View(context) {

    private val session = LevelSession(level, dev.toTuning(), restore = restore)
    private val starTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.STAR))
    private val planetTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.PLANET))
    private val halfW = level.mapW / 2.0
    private val halfH = level.mapH / 2.0
    private val density = resources.displayMetrics.density
    private val planetColors: IntArray get() = OrbitPalette.planetColorInts

    private var viewW = 0
    private var viewH = 0
    private var camX = 0.0
    private var camY = 0.0
    private var camZoom = 1.0
    private var minZoom = 0.1
    private var maxZoom = 10.0
    private var initialZoom = 1.0
    private var cameraInitialized = false
    private var cameraTouched = false

    private var safeLeft = 0f
    private var safeTop = 0f
    private var safeRight = 0f
    private var safeBottom = 0f
    private var joystickCx = 0f
    private var joystickCy = 0f
    private var joystickRadius = 0f
    private var joystickPointerId = -1
    private var joystickVector = PointF(0f, 0f)
    private var joystickPreviewVx = 0.0
    private var joystickPreviewVy = 0.0
    private var previewPoints: MutableList<Pair<Double, Double>> = mutableListOf()
    private var hintVisible = false
    private var hintPath: MutableList<Pair<Double, Double>> = mutableListOf()

    private val fieldPointers = LinkedHashMap<Int, PointF>()
    private var tapPointerId = -1
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapCancelled = false
    private var cameraGesture: CameraGesture? = null
    private var suppressTap = false

    private var externalPaused = false
    private var finished = false
    private var winNotified = restore != null
    private var lastFrameNanos = 0L
    private var fpsSmoothed = 60f
    private var lastUiMs = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            val dt = if (lastFrameNanos == 0L) 0.0 else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
            lastFrameNanos = frameTimeNanos
            if (dt > 0) fpsSmoothed = (fpsSmoothed * 0.92 + (1.0 / dt) * 0.08).toFloat()
            if (!isPausedForSimulation() && viewW > 0 && viewH > 0) {
                val before = HashMap<Int, PlanetSnapshot>()
                for (p in session.world.planets) before[p.id] = PlanetSnapshot(p.x, p.y, p.colorIndex)
                val lost = session.advance(dt)
                if (lost > 0) {
                    for ((id, snap) in before) {
                        if (session.world.planets.none { it.id == id }) {
                            bursts.add(RecycleBurst(snap.x, snap.y, snap.colorIndex, frameTimeNanos / 1_000_000_000.0))
                        }
                    }
                    onSound("recycle")
                    onHint(i18n("行星已回收 +%s", "Planet recycled +%s", lost))
                }
                updateTrails()
                if (session.won && !winNotified) {
                    winNotified = true
                    finished = true
                    onSound("win")
                    onWin(session.elapsedTime, session.recoverCount)
                }
            } else {
                // joystick preview/charging and placement stay frozen for physics while still redrawing
                updateTrailsTime()
            }
            updateBursts(frameTimeNanos / 1_000_000_000.0)
            emitUiState(false)
            postInvalidateOnAnimation()
            if (isAttachedToWindow) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isFocusable = true
        isClickable = true
        background = null
        refreshJoystickMetrics()
        session.world.stars // force session initialization before first frame
    }

    private data class PlanetSnapshot(val x: Double, val y: Double, val colorIndex: Int)
    private data class TrailPoint(val t: Double, val x: Double, val y: Double)
    private data class RecycleBurst(val x: Double, val y: Double, val colorIndex: Int, val startS: Double)
    private data class CameraGesture(
        val id1: Int, val id2: Int,
        val startDist: Float, val anchorX: Double, val anchorY: Double,
        val startZoom: Double,
    )

    private val trails = HashMap<Int, MutableList<TrailPoint>>()
    private val bursts = mutableListOf<RecycleBurst>()
    private var lastTrailSimTime = -1.0
    private val bgStars: List<BgStar> by lazy {
        val rnd = Random(level.id.hashCode())
        val count = dev.backgroundStarDensity.toInt().coerceIn(0, 300)
        List(count) {
            BgStar(
                x = (rnd.nextDouble() * 2 - 1) * halfW,
                y = (rnd.nextDouble() * 2 - 1) * halfH,
                radius = 0.6 + rnd.nextDouble() * 2.4,
                alpha = (0.05 + rnd.nextDouble() * 0.14).toFloat(),
                color = when (rnd.nextInt(6)) {
                    0 -> planetColors[0]; 1 -> planetColors[1]; 2 -> planetColors[2]
                    3 -> planetColors[3]; 4 -> planetColors[4]; else -> OrbitPalette.Muted.toArgb()
                },
            )
        }
    }

    private data class BgStar(val x: Double, val y: Double, val radius: Double, val alpha: Float, val color: Int)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }
    private val mapPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val paperColor: Int get() = OrbitPalette.Paper.toArgb()
    private val paperDeep: Int get() = OrbitPalette.PaperDeep.toArgb()
    private val ink: Int get() = OrbitPalette.Ink.toArgb()
    private val inkSoft: Int get() = OrbitPalette.Muted.toArgb()
    private val starColor: Int get() = OrbitPalette.Star.toArgb()
    private val starGlow: Int get() = OrbitPalette.StarGlow.toArgb()

    private fun isPausedForSimulation(): Boolean = externalPaused || finished || (session.won && !session.endlessMode)

    fun setExternallyPaused(paused: Boolean) {
        externalPaused = paused
        lastFrameNanos = 0L
    }

    /** Continue the same attempt after a win; the victory overlay must not be shown again. */
    fun continueAfterWin(): Boolean {
        if (!session.continueAfterWin()) return false
        finished = false
        lastFrameNanos = 0L
        emitUiState(true)
        postInvalidateOnAnimation()
        return true
    }

    fun snapshotEndless(): EndlessSave? = session.snapshotEndless(System.currentTimeMillis())

    fun setHintVisible(visible: Boolean) {
        hintVisible = visible && hint != null
        if (hintVisible) {
            val h = hint ?: return
            hintPath = if (hintPreviewMode) {
                session.predictPathFrom(
                    h.x, h.y, session.planetRadius, h.vx, h.vy,
                    max(dev.trajectoryPreviewSamples, 10),
                )
            } else {
                session.predictHintPath(
                    h.x, h.y, session.planetRadius, h.vx, h.vy, h.displaySeconds, HINT_PATH_SAMPLES,
                )
            }
            fitHintView()
        } else {
            hintPath.clear()
        }
        postInvalidateOnAnimation()
    }

    fun resetCamera() {
        if (viewW <= 0 || viewH <= 0) return
        camZoom = initialZoom
        camX = 0.0
        camY = 0.0
        cameraTouched = false
        postInvalidateOnAnimation()
    }

    fun applySafeInsets(left: Float, top: Float, right: Float, bottom: Float) {
        if (safeLeft == left && safeTop == top && safeRight == right && safeBottom == bottom) return
        safeLeft = left; safeTop = top; safeRight = right; safeBottom = bottom
        refreshJoystickMetrics()
        postInvalidateOnAnimation()
    }

    private fun refreshJoystickMetrics() {
        val geometry = joystickGeometry(
            viewW = viewW.toFloat(),
            viewH = viewH.toFloat(),
            safeLeft = safeLeft,
            safeTop = safeTop,
            safeRight = safeRight,
            safeBottom = safeBottom,
            desiredRadius = (dev.joystickRadiusDp * density).toFloat(),
            edgeMargin = 24f * density,
            activationFactor = JOYSTICK_ACTIVATION,
        )
        joystickRadius = geometry.radius
        joystickCx = geometry.cx
        joystickCy = geometry.cy
    }

    private fun computeCameraBounds() {
        if (viewW <= 0 || viewH <= 0) return
        minZoom = min(viewW / level.mapW, viewH / level.mapH)
        val fraction = (dev.initialViewFractionOverride ?: level.initialViewFraction).coerceIn(0.01, 1.0)
        initialZoom = sqrt((viewW * viewH) / (level.mapW * level.mapH * fraction)).coerceAtLeast(minZoom)
        val maxMult = (dev.maxZoomMultiplierOverride ?: level.maxZoomMultiplier).coerceIn(1.0, 20.0)
        maxZoom = max(initialZoom * maxMult, initialZoom)
        if (!cameraInitialized) {
            camZoom = initialZoom
            camX = 0.0; camY = 0.0
        } else {
            camZoom = camZoom.coerceIn(minZoom, maxZoom)
            clampCamera()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewW = w; viewH = h
        refreshJoystickMetrics()
        val first = !cameraInitialized || oldw == 0 || oldh == 0
        computeCameraBounds()
        if (first || !cameraTouched) {
            camZoom = initialZoom; camX = 0.0; camY = 0.0
        }
        cameraInitialized = true
        clampCamera()
        emitUiState(true)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
        requestApplyInsets()
        emitUiState(true)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            applySafeInsets(i.left.toFloat(), i.top.toFloat(), i.right.toFloat(), i.bottom.toFloat())
        } else {
            val cut = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) insets.displayCutout else null
            applySafeInsets(
                maxOf(insets.systemWindowInsetLeft, cut?.safeInsetLeft ?: 0).toFloat(),
                maxOf(insets.systemWindowInsetTop, cut?.safeInsetTop ?: 0).toFloat(),
                maxOf(insets.systemWindowInsetRight, cut?.safeInsetRight ?: 0).toFloat(),
                maxOf(insets.systemWindowInsetBottom, cut?.safeInsetBottom ?: 0).toFloat(),
            )
        }
        return insets
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
    }

    private fun clampCamera() {
        val hw = viewW / (2.0 * camZoom)
        val hh = viewH / (2.0 * camZoom)
        camX = if (2 * hw >= level.mapW) 0.0 else camX.coerceIn(-halfW + hw, halfW - hw)
        camY = if (2 * hh >= level.mapH) 0.0 else camY.coerceIn(-halfH + hh, halfH - hh)
    }

    private fun screenToWorld(x: Float, y: Float): Pair<Double, Double> {
        val wx = camX + (x - viewW / 2.0) / camZoom
        val wy = camY + (y - viewH / 2.0) / camZoom
        return wx to wy
    }

    private fun worldToScreen(x: Double, y: Double): Pair<Float, Float> {
        val sx = (viewW / 2.0 + (x - camX) * camZoom).toFloat()
        val sy = (viewH / 2.0 + (y - camY) * camZoom).toFloat()
        return sx to sy
    }

    private fun isInJoystickZone(x: Float, y: Float): Boolean {
        if (joystickRadius <= 0f) return false
        val d = hypot(x - joystickCx, y - joystickCy)
        return d <= joystickRadius * JOYSTICK_ACTIVATION
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (finished) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index); val y = event.getY(index)
                if (isInJoystickZone(x, y)) {
                    if (session.ready != null && joystickPointerId == -1 && !externalPaused) {
                        joystickPointerId = id
                        joystickVector.set(x - joystickCx, y - joystickCy)
                        fieldPointers.remove(id)
                        tapPointerId = -1
                        cameraGesture = null
                        updatePreviewFromJoystick()
                        emitUiState(true)
                    } else {
                        fieldPointers.remove(id)
                    }
                    return true
                }
                if (joystickPointerId == id) return true
                fieldPointers[id] = PointF(x, y)
                if (fieldPointers.size == 1) {
                    tapPointerId = id; tapDownX = x; tapDownY = y; tapCancelled = false; suppressTap = false
                } else {
                    tapPointerId = -1
                    suppressTap = true
                    val ids = fieldPointers.keys.toList()
                    if (ids.size >= 2 && cameraGesture == null) startCameraGesture(ids[0], ids[1])
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                var idx = -1
                var joystickPos: PointF? = null
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val x = event.getX(i); val y = event.getY(i)
                    if (id == joystickPointerId) {
                        joystickPos = PointF(x, y)
                    } else if (fieldPointers.containsKey(id)) {
                        fieldPointers[id] = PointF(x, y)
                    }
                }
                if (joystickPointerId != -1 && joystickPos != null) {
                    joystickVector.set(joystickPos.x - joystickCx, joystickPos.y - joystickCy)
                    updatePreviewFromJoystick()
                    return true
                }
                if (cameraGesture != null) {
                    applyCameraGesture()
                    return true
                }
                if (tapPointerId != -1) {
                    val p = fieldPointers[tapPointerId]
                    if (p != null && hypot(p.x - tapDownX, p.y - tapDownY) > 10f * density) tapCancelled = true
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index); val y = event.getY(index)
                if (id == joystickPointerId) {
                    attachJoystickVector(PointF(x, y))
                    releaseJoystick()
                    return true
                }
                val wasTap = id == tapPointerId && !tapCancelled && !suppressTap && cameraGesture == null && joystickPointerId == -1
                fieldPointers.remove(id)
                if (cameraGesture != null && (id == cameraGesture!!.id1 || id == cameraGesture!!.id2)) {
                    cameraGesture = null
                }
                if (wasTap) handleFieldTap(x, y)
                tapPointerId = -1
                if (fieldPointers.isEmpty() && joystickPointerId == -1) {
                    suppressTap = false
                    cameraGesture = null
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                fieldPointers.clear()
                cameraGesture = null
                tapPointerId = -1
                joystickPointerId = -1
                joystickVector.set(0f, 0f)
                previewPoints.clear()
                suppressTap = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun startCameraGesture(id1: Int, id2: Int) {
        val a = fieldPointers[id1] ?: return
        val b = fieldPointers[id2] ?: return
        val mx = (a.x + b.x) / 2f
        val my = (a.y + b.y) / 2f
        val (wx, wy) = screenToWorld(mx, my)
        cameraGesture = CameraGesture(
            id1 = id1, id2 = id2,
            startDist = max(1f, hypot(a.x - b.x, a.y - b.y)),
            anchorX = wx, anchorY = wy, startZoom = camZoom,
        )
        cameraTouched = true
    }

    private fun applyCameraGesture() {
        val g = cameraGesture ?: return
        val a = fieldPointers[g.id1] ?: return
        val b = fieldPointers[g.id2] ?: return
        val dist = max(1f, hypot(a.x - b.x, a.y - b.y))
        val z = (g.startZoom * dist / g.startDist).coerceIn(minZoom, maxZoom)
        val mx = (a.x + b.x) / 2f
        val my = (a.y + b.y) / 2f
        camZoom = z
        camX = g.anchorX - (mx - viewW / 2.0) / z
        camY = g.anchorY - (my - viewH / 2.0) / z
        clampCamera()
        cameraTouched = true
    }

    private fun handleFieldTap(sx: Float, sy: Float) {
        if (externalPaused || finished) return
        if (isInJoystickZone(sx, sy)) return
        val (wx, wy) = screenToWorld(sx, sy)
        val beforeHand = session.hand
        val readyBefore = session.ready != null
        val ok = session.placeReady(wx, wy)
        if (ok) {
            if (!readyBefore) onSound("place") else onSound("move")
            previewPoints.clear()
            emitUiState(true)
            postInvalidateOnAnimation()
        } else {
            onSound("invalid")
            if (session.hand <= 0 && session.ready == null) onHint(i18n("所有行星都已发射"))
            else if (!session.mapBounds().contains(wx, wy)) onHint(i18n("请在地图范围内放置行星"))
            else onHint(i18n("不能放在恒星上"))
        }
    }

    private fun attachJoystickVector(pos: PointF) {
        joystickVector.set(pos.x - joystickCx, pos.y - joystickCy)
    }

    private fun launchVelocity(): Pair<Double, Double>? {
        val len = hypot(joystickVector.x.toDouble(), joystickVector.y.toDouble())
        if (len < 0.001 || joystickRadius <= 0f) return null
        val normalized = len / joystickRadius
        val rawSpeed = launchSpeedAtPull(
            normalized,
            sensitivity = dev.launchSensitivity,
            deadzone = dev.launchDeadzone,
            curve = dev.launchPowerCurve,
            launchMin = level.launchMin,
            launchMax = level.launchMax,
        )
        if (rawSpeed <= 0.0) return null
        val speed = rawSpeed * dev.launchSpeedScale
        var dx = joystickVector.x / len
        var dy = joystickVector.y / len
        if (dev.reverseSlingshot) { dx = -dx; dy = -dy }
        return dx * speed to dy * speed
    }

    private fun updatePreviewFromJoystick() {
        val v = launchVelocity()
        if (v == null) {
            previewPoints.clear()
            return
        }
        joystickPreviewVx = v.first; joystickPreviewVy = v.second
        previewPoints = session.predictTrajectory(v.first, v.second, dev.trajectoryPreviewSamples)
    }

    private fun releaseJoystick() {
        val v = launchVelocity()
        if (v != null && session.ready != null) {
            if (session.launchReady(v.first, v.second)) {
                onSound("launch")
                previewPoints.clear()
                emitUiState(true)
            }
        } else if (v == null) {
            onHint(i18n("拉远一点蓄力，松手发射"))
        }
        joystickPointerId = -1
        joystickVector.set(0f, 0f)
        previewPoints.clear()
        postInvalidateOnAnimation()
    }

    private fun updateTrails() {
        val t = session.world.simulatedTime
        if (t == lastTrailSimTime) return
        lastTrailSimTime = t
        val alive = HashSet<Int>()
        for (p in session.world.planets) {
            alive.add(p.id)
            val list = trails.getOrPut(p.id) { mutableListOf() }
            list.add(TrailPoint(t, p.x, p.y))
            val cutoff = t - max(0.0, trailSeconds)
            while (list.isNotEmpty() && list[0].t < cutoff) list.removeAt(0)
        }
        trails.keys.retainAll(alive)
        updateTrailsTime()
    }

    private fun updateTrailsTime() {
        val t = session.world.simulatedTime
        for (list in trails.values) {
            val cutoff = t - max(0.0, trailSeconds)
            while (list.isNotEmpty() && list[0].t < cutoff) list.removeAt(0)
        }
    }

    private fun fitHintView() {
        val h = hint ?: return
        if (viewW <= 0 || viewH <= 0) return
        val points = ArrayList<Pair<Double, Double>>(hintPath.size + 1)
        points.add(h.x to h.y)
        points.addAll(hintPath)
        val minX = points.minOf { it.first }
        val maxX = points.maxOf { it.first }
        val minY = points.minOf { it.second }
        val maxY = points.maxOf { it.second }
        val targetW = max(420.0, maxX - minX + 360.0)
        val targetH = max(320.0, maxY - minY + 320.0)
        val fitZoom = min(viewW / targetW, viewH / targetH)
        camZoom = min(camZoom, fitZoom).coerceIn(minZoom, maxZoom)
        camX = (minX + maxX) / 2.0
        camY = (minY + maxY) / 2.0
        clampCamera()
        cameraTouched = true
    }

    private fun updateBursts(nowS: Double) {
        bursts.removeAll { nowS - it.startS > 0.85 }
    }

    private fun emitUiState(force: Boolean) {
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && now - lastUiMs < 80) return
        lastUiMs = now
        val launch = if (session.ready != null && joystickPointerId != -1) launchVelocity() else null
        onUiState(
            GameUiState(
                hand = session.hand,
                alive = session.world.planets.size,
                total = session.totalPlanets,
                ready = session.ready != null,
                stableTime = session.stableTime,
                stableSeconds = session.stabilitySeconds,
                won = session.won,
                endless = session.endlessMode,
                longestStableTime = session.longestStableSeconds,
                recoverCount = session.recoverCount,
                elapsedTime = session.elapsedTime,
                fps = fpsSmoothed.toInt(),
                preparedSpeed = launch?.let { hypot(it.first, it.second) } ?: 0.0,
                charging = launch != null,
            )
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(paperDeep)
        // Map card, with a lip that separates the playable rectangle from the page.
        val (left, top) = worldToScreen(-halfW, -halfH)
        val (right, bottom) = worldToScreen(halfW, halfH)
        val mapRect = RectF(left, top, right, bottom)
        fillPaint.color = OrbitPalette.Map.toArgb()
        canvas.drawRect(mapRect, fillPaint)
        linePaint.color = withAlpha(OrbitPalette.MapLine.toArgb(), 0.27f)
        linePaint.strokeWidth = 1.1f * density
        linePaint.pathEffect = null
        canvas.drawRect(mapRect, linePaint)

        canvas.save()
        canvas.translate(w / 2f, h / 2f)
        canvas.scale(camZoom.toFloat(), camZoom.toFloat())
        canvas.translate(-camX.toFloat(), -camY.toFloat())

        // Background star dust, clipped by the map rectangle so zooming out reveals the page.
        for (s in bgStars) {
            bgPaint.color = AColor.argb((s.alpha * 255f).toInt(), AColor.red(s.color), AColor.green(s.color), AColor.blue(s.color))
            canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), s.radius.toFloat(), bgPaint)
        }

        // Thin gravity hints around each star.
        if (gravityFieldsVisible) {
            for (star in session.world.stars) {
                drawStarOrbits(canvas, star)
            }
        }
        // Stars.
        for (star in session.world.stars) drawStar(canvas, star)

        // Trails.
        drawTrails(canvas)

        // Advisory ghost for a level hint, below real bodies.
        if (hintVisible) drawHint(canvas)

        // Planets.
        for (p in session.world.planets) drawPlanet(canvas, p.x, p.y, p.radius, p.colorIndex, 1f)
        // The unlaunched planet is visually distinct: pulsing outline and trajectory preview.
        val ready = session.ready
        if (ready != null) {
            drawPlanet(canvas, ready.x, ready.y, ready.radius, ready.colorIndex, 0.92f)
            val pulse = (0.75f + 0.25f * sin((android.os.SystemClock.uptimeMillis() / 1000.0) * 3.3).toFloat())
            linePaint.pathEffect = DashPathEffect(floatArrayOf(7f / camZoom.toFloat(), 6f / camZoom.toFloat()), 0f)
            linePaint.strokeWidth = 1.5f / camZoom.toFloat()
            linePaint.color = withAlpha(planetColors[ready.colorIndex % planetColors.size], (0.55f * pulse))
            canvas.drawCircle(ready.x.toFloat(), ready.y.toFloat(), (ready.radius + 11.0).toFloat(), linePaint)
            linePaint.pathEffect = null
            if (previewPoints.isNotEmpty()) {
                drawPreview(canvas, ready.colorIndex)
            }
        }

        // Recycle rings.
        val nowS = android.os.SystemClock.uptimeMillis() / 1000.0
        for (b in bursts) {
            val age = (nowS - b.startS).toFloat()
            val f = (age / 0.85f).coerceIn(0f, 1f)
            val color = withAlpha(planetColors[b.colorIndex % planetColors.size], (1f - f) * 0.8f)
            linePaint.color = color
            linePaint.strokeWidth = 2.0f / camZoom.toFloat() + 1f
            linePaint.pathEffect = null
            canvas.drawCircle(b.x.toFloat(), b.y.toFloat(), 12.0f + 85.0f * f, linePaint)
        }
        canvas.restore()

        // Joystick (screen space, outside the world transform).
        drawJoystick(canvas)

        if (dev.showFps) {
            textPaint.color = withAlpha(inkSoft, 0.70f)
            textPaint.textSize = 11f * density
            textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            canvas.drawText("${fpsSmoothed.toInt()} fps   ${session.world.planets.size} bodies", safeLeft + 12f * density, h - safeBottom - 10f * density, textPaint)
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }

    private fun drawStarOrbits(canvas: Canvas, star: SimStar) {
        linePaint.pathEffect = null
        linePaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.18f else 0.06f)
        linePaint.strokeWidth = 1.3f / camZoom.toFloat()
        canvas.drawCircle(star.x.toFloat(), star.y.toFloat(), (star.radius * 1.24).toFloat(), linePaint)
        for (i in 1..3) {
            val r = star.radius * (1.7 + i * 0.75)
            linePaint.color = withAlpha(inkSoft, (26 - i * 5).coerceAtLeast(6) / 255f)
            linePaint.strokeWidth = (1.0f - i * 0.16f) / camZoom.toFloat()
            canvas.drawCircle(star.x.toFloat(), star.y.toFloat(), r.toFloat(), linePaint)
        }
    }

    private fun drawStar(canvas: Canvas, star: SimStar) {
        for (i in 3 downTo 1) {
            bgPaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.10f else 0.035f)
            canvas.drawCircle(star.x.toFloat(), star.y.toFloat(), (star.radius * (0.95 + i * 0.55)).toFloat(), bgPaint)
        }
        if (!starTexturePaint.draw(canvas, star.x.toFloat(), star.y.toFloat(), star.radius.toFloat())) {
            fillPaint.color = starColor
            canvas.drawCircle(star.x.toFloat(), star.y.toFloat(), star.radius.toFloat(), fillPaint)
        }
        fillPaint.color = AColor.argb(18, 255, 255, 255)
        canvas.drawCircle((star.x - star.radius * 0.28).toFloat(), (star.y - star.radius * 0.28).toFloat(), (star.radius * 0.28).toFloat(), fillPaint)
        if (dev.showStarMassLabels) {
            textPaint.color = withAlpha(inkSoft, 0.80f)
            textPaint.textSize = (10.0 / camZoom).toFloat().coerceAtLeast(7f)
            canvas.drawText("m ${"%.1f".format(star.mass)}", (star.x - star.radius * 0.5).toFloat(), (star.y + star.radius + 16.0 / camZoom).toFloat(), textPaint)
        }
        if (dev.showHitboxes) {
            linePaint.color = AColor.argb(150, 210, 80, 80)
            linePaint.strokeWidth = 1f / camZoom.toFloat()
            linePaint.pathEffect = null
            canvas.drawCircle(star.x.toFloat(), star.y.toFloat(), star.radius.toFloat(), linePaint)
        }
    }

    private fun drawPlanet(canvas: Canvas, x: Double, y: Double, radius: Double, colorIndex: Int, alphaMul: Float) {
        val color = planetColors[colorIndex % planetColors.size]
        fillPaint.color = withAlpha(color, 0.13f * alphaMul)
        canvas.drawCircle(x.toFloat(), y.toFloat(), (radius * 2.6).toFloat(), fillPaint)
        if (!planetTexturePaint.draw(canvas, x.toFloat(), y.toFloat(), radius.toFloat(), alphaMul)) {
            fillPaint.color = withAlpha(color, alphaMul)
            canvas.drawCircle(x.toFloat(), y.toFloat(), radius.toFloat(), fillPaint)
        }
        fillPaint.color = AColor.argb((58 * alphaMul).toInt(), 255, 255, 255)
        canvas.drawCircle((x - radius * 0.3).toFloat(), (y - radius * 0.34).toFloat(), (radius * 0.34).toFloat(), fillPaint)
        if (dev.showHitboxes) {
            linePaint.color = AColor.argb(140, 40, 130, 190)
            linePaint.strokeWidth = 1f / camZoom.toFloat()
            linePaint.pathEffect = null
            canvas.drawCircle(x.toFloat(), y.toFloat(), radius.toFloat(), linePaint)
        }
    }

    private fun drawTrails(canvas: Canvas) {
        if (trailSeconds <= 0.0) return
        linePaint.pathEffect = null
        for ((id, list) in trails) {
            val planet = session.world.planets.firstOrNull { it.id == id } ?: continue
            if (list.size < 2) continue
            val baseColor = planetColors[planet.colorIndex % planetColors.size]
            val n = list.size
            var prev = list[0]
            var i = 1
            while (i < n) {
                val cur = list[i]
                val f = i.toFloat() / (n - 1).coerceAtLeast(1)
                linePaint.color = withAlpha(baseColor, (0.05f + 0.38f * f))
                linePaint.strokeWidth = (dev.trailLineWidth.toFloat() * (0.55f + 0.45f * f)) / camZoom.toFloat()
                canvas.drawLine(prev.x.toFloat(), prev.y.toFloat(), cur.x.toFloat(), cur.y.toFloat(), linePaint)
                prev = cur
                i++
            }
        }
    }

    private fun drawPreview(canvas: Canvas, colorIndex: Int) {
        val color = planetColors[colorIndex % planetColors.size]
        fillPaint.color = AColor.argb(44, AColor.red(color), AColor.green(color), AColor.blue(color))
        for (i in previewPoints.indices) {
            val (x, y) = previewPoints[i]
            val frac = 1f - i.toFloat() / previewPoints.size
            fillPaint.color = withAlpha(color, (0.84f * frac).coerceAtLeast(0.18f))
            canvas.drawCircle(x.toFloat(), y.toFloat(), (3.2f * frac + 1.0f), fillPaint)
        }
        // faint slingshot line from the planet in the launch direction
        val ready = session.ready ?: return
        val len = hypot(joystickPreviewVx, joystickPreviewVy)
        if (len > 0.001) {
            val ux = joystickPreviewVx / len
            val uy = joystickPreviewVy / len
            val shown = min(160.0, len / 3.0)
            linePaint.color = AColor.argb(76, AColor.red(color), AColor.green(color), AColor.blue(color))
            linePaint.strokeWidth = 1.5f / camZoom.toFloat()
            linePaint.pathEffect = DashPathEffect(floatArrayOf(5f / camZoom.toFloat(), 6f / camZoom.toFloat()), 0f)
            canvas.drawLine(ready.x.toFloat(), ready.y.toFloat(), (ready.x + ux * shown).toFloat(), (ready.y + uy * shown).toFloat(), linePaint)
            linePaint.pathEffect = null
        }
    }

    private fun drawHint(canvas: Canvas) {
        val h = hint ?: return
        val color = planetColors[1]
        val r = session.planetRadius
        val markerR = max(r, 6.0 * density / camZoom)
        fillPaint.color = withAlpha(color, 0.12f)
        canvas.drawCircle(h.x.toFloat(), h.y.toFloat(), (markerR * 2.2).toFloat(), fillPaint)
        fillPaint.color = withAlpha(color, 0.40f)
        canvas.drawCircle(h.x.toFloat(), h.y.toFloat(), markerR.toFloat(), fillPaint)
        linePaint.color = withAlpha(color, 0.80f)
        linePaint.strokeWidth = 1.4f * density / camZoom.toFloat()
        linePaint.pathEffect = DashPathEffect(floatArrayOf(6f * density / camZoom.toFloat(), 5f * density / camZoom.toFloat()), 0f)
        canvas.drawCircle(h.x.toFloat(), h.y.toFloat(), (markerR + 8.0 / camZoom).toFloat(), linePaint)
        linePaint.pathEffect = null
        if (hintPreviewMode) {
            for (i in hintPath.indices) {
                val (x, y) = hintPath[i]
                val frac = 1f - i.toFloat() / hintPath.size
                fillPaint.color = withAlpha(color, (0.48f * frac).coerceAtLeast(0.10f))
                canvas.drawCircle(
                    x.toFloat(), y.toFloat(),
                    (2.2f * frac + 0.8f) * density / camZoom.toFloat(), fillPaint,
                )
            }
        } else {
            linePaint.color = withAlpha(color, 0.38f)
            linePaint.strokeWidth = 1.0f * density / camZoom.toFloat()
            linePaint.pathEffect = DashPathEffect(
                floatArrayOf(9f * density / camZoom.toFloat(), 6f * density / camZoom.toFloat()), 0f,
            )
            for (i in 1 until hintPath.size) {
                val (px, py) = hintPath[i - 1]
                val (x, y) = hintPath[i]
                canvas.drawLine(px.toFloat(), py.toFloat(), x.toFloat(), y.toFloat(), linePaint)
            }
            linePaint.pathEffect = null
            for (i in hintPath.indices step 14) {
                val (x, y) = hintPath[i]
                fillPaint.color = withAlpha(color, 0.42f)
                canvas.drawCircle(x.toFloat(), y.toFloat(), 1.5f * density / camZoom.toFloat(), fillPaint)
            }
        }
    }

    private fun drawJoystick(canvas: Canvas) {
        if (joystickRadius <= 0f) return
        val ready = session.ready != null && !finished
        val baseAlpha = if (ready) 1f else 0.36f
        // soft shadow and base
        fillPaint.color = withAlpha(ink, 18f * baseAlpha / 255f)
        canvas.drawCircle(joystickCx, joystickCy + 5f * density, joystickRadius + 4f * density, fillPaint)
        fillPaint.color = withAlpha(OrbitPalette.Card.toArgb(), (if (OrbitPalette.isDark) 0.55f else 0.18f) * baseAlpha)
        canvas.drawCircle(joystickCx, joystickCy, joystickRadius, fillPaint)
        linePaint.color = withAlpha(inkSoft, 0.44f * baseAlpha)
        linePaint.strokeWidth = 1.25f * density
        linePaint.pathEffect = null
        canvas.drawCircle(joystickCx, joystickCy, joystickRadius, linePaint)
        linePaint.color = withAlpha(inkSoft, 0.28f * baseAlpha)
        linePaint.strokeWidth = 1f * density
        canvas.drawCircle(joystickCx, joystickCy, joystickRadius * 0.72f, linePaint)
        // knob
        val vecLen = hypot(joystickVector.x, joystickVector.y)
        val clamped = if (vecLen > joystickRadius && vecLen > 0f) joystickRadius / vecLen else 1f
        val kx = joystickCx + joystickVector.x * clamped
        val ky = joystickCy + joystickVector.y * clamped
        val knobR = joystickRadius * 0.36f
        fillPaint.color = withAlpha(ink, 0.11f * baseAlpha)
        canvas.drawCircle(kx, ky + 3f * density, knobR + 2f * density, fillPaint)
        fillPaint.color = withAlpha(OrbitPalette.Card.toArgb(), 0.97f * baseAlpha)
        canvas.drawCircle(kx, ky, knobR, fillPaint)
        linePaint.color = withAlpha(ink, 0.70f * baseAlpha)
        linePaint.strokeWidth = 1.3f * density
        canvas.drawCircle(kx, ky, knobR, linePaint)
        fillPaint.color = withAlpha(OrbitPalette.Amber.toArgb(), (if (ready) 0.74f else 0.20f) * baseAlpha)
        canvas.drawCircle(kx, ky, knobR * 0.30f, fillPaint)
        // hint direction marker
        if (ready) {
            linePaint.color = withAlpha(inkSoft, 0.35f * baseAlpha)
            linePaint.strokeWidth = 1.2f * density
            val a = atan2(joystickVector.y.toDouble(), joystickVector.x.toDouble()) + Math.PI
            val r1 = joystickRadius * 0.45f
            val ax = joystickCx + cos(a).toFloat() * r1
            val ay = joystickCy + sin(a).toFloat() * r1
            canvas.drawLine(kx, ky, ax, ay, linePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        AColor.argb((alpha.coerceIn(0f, 1f) * 255).toInt(), AColor.red(color), AColor.green(color), AColor.blue(color))

    private companion object {
        const val JOYSTICK_ACTIVATION = 1.35f
        const val HINT_PATH_SAMPLES = 260
    }
}
