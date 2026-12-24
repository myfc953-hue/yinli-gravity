package com.shuangxingguidao.game.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.toArgb
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.ScenarioDef
import com.shuangxingguidao.game.core.SimPlanet
import com.shuangxingguidao.game.core.SimStar
import com.shuangxingguidao.game.core.SimWorld
import com.shuangxingguidao.game.data.OrbitTextureKind
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class CreatorRunBody(
    val kind: BodyKind,
    val id: Int,
    val radius: Double,
    val mass: Double?,
    val colorIndex: Int,
)

data class CreatorRunState(
    val simulatedTime: Double,
    val starCount: Int,
    val planetCount: Int,
)

/** Simplified, unbounded simulator used by 创造模式. */
class CreatorRunView(
    context: Context,
    private val scenario: ScenarioDef,
    private val dev: DevConfig,
    private val onState: (CreatorRunState) -> Unit = {},
    private val onBodies: (List<CreatorRunBody>) -> Unit = {},
    private val onSound: (String) -> Unit = {},
    private val onTrackingCancelled: () -> Unit = {},
    private val onTrackingLost: () -> Unit = {},
    private val gravityFieldsVisible: Boolean = true,
    private val trailSeconds: Double = 4.0,
) : View(context) {

    private val world = SimWorld.fromScenario(scenario, dev.toTuning(), scenario.starStarGravity)
    private val density = resources.displayMetrics.density
    private val palette: IntArray get() = OrbitPalette.planetColorInts
    private val starTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.STAR))
    private val planetTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.PLANET))
    private val ink: Int get() = OrbitPalette.Ink.toArgb()
    private val muted: Int get() = OrbitPalette.Muted.toArgb()
    private val starColor: Int get() = OrbitPalette.Star.toArgb()
    private val starGlow: Int get() = OrbitPalette.StarGlow.toArgb()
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
    private var paused = false
    private var timeScale = 1.0
    private var lastFrameNanos = 0L
    private var lastStateMs = 0L
    private var tracking: EditorSelection? = null
    private var highlighted: EditorSelection? = null

    private val pointers = LinkedHashMap<Int, PointF>()
    private var cameraGesture: CameraGesture? = null
    private var lastSingleX = 0f
    private var lastSingleY = 0f
    private var singlePanning = false

    private data class CameraGesture(
        val id1: Int, val id2: Int, val startDist: Float,
        val anchorX: Double, val anchorY: Double, val startZoom: Double,
    )
    private data class TrailPoint(val t: Double, val x: Double, val y: Double)

    private val trails = HashMap<Int, MutableList<TrailPoint>>()
    private val starTrails = HashMap<Int, MutableList<TrailPoint>>()
    private var lastTrailTime = -1.0
    private val bgStars: List<BgStar> by lazy {
        val rnd = Random(scenario.id.hashCode())
        List(dev.backgroundStarDensity.toInt().coerceIn(0, 260)) {
            BgStar(
                (rnd.nextDouble() * 2 - 1) * 3000.0,
                (rnd.nextDouble() * 2 - 1) * 1700.0,
                0.5 + rnd.nextDouble() * 2.0,
                (0.05 + rnd.nextDouble() * 0.12).toFloat(),
                when (rnd.nextInt(6)) {
                    0 -> palette[0]; 1 -> palette[1]; 2 -> palette[2]; 3 -> palette[3]; 4 -> palette[4]
                    else -> muted
                },
            )
        }
    }
    private data class BgStar(val x: Double, val y: Double, val radius: Double, val alpha: Float, val color: Int)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            val dt = if (lastFrameNanos == 0L) 0.0 else ((frameTimeNanos - lastFrameNanos) / 1e9).coerceIn(0.0, 0.05)
            lastFrameNanos = frameTimeNanos
            if (!paused && viewW > 0 && viewH > 0) {
                val ev = world.advanceWithTimeScale(
                    dt,
                    timeScale,
                    maxSteps = max(240, dev.maxSubSteps * 24),
                )
                if (ev.planetsLost > 0 || ev.starsLost > 0) {
                    emitBodies()
                    onSound("recycle")
                    if (tracking != null && bodyPosition(tracking!!) == null) {
                        tracking = null
                        onTrackingLost()
                    }
                }
                updateTrails()
            }
            applyTracking()
            emitState()
            postInvalidateOnAnimation()
            if (isAttachedToWindow) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isFocusable = true
        isClickable = true
    }

    fun setPaused(value: Boolean) {
        paused = value
        lastFrameNanos = 0L
    }

    fun setTimeScale(scale: Double) {
        timeScale = scale.coerceIn(0.25, 10.0)
    }

    fun setTracked(kind: BodyKind, id: Int) {
        val sel = if (kind == BodyKind.NONE) null else EditorSelection(kind, id)
        tracking = sel
        if (sel != null) centerOn(sel)
    }

    fun setHighlighted(kind: BodyKind, id: Int) {
        highlighted = if (kind == BodyKind.NONE) null else EditorSelection(kind, id)
        postInvalidateOnAnimation()
    }

    fun setStarStarGravity(on: Boolean) {
        scenario.starStarGravity = on
        world.setStarStarGravity(on)
    }

    fun resetCamera() {
        fitCamera()
        cameraTouched = false
        postInvalidateOnAnimation()
    }

    fun deleteBody(kind: BodyKind, id: Int) {
        if (kind == BodyKind.STAR) {
            scenario.stars.removeAll { it.id == id }
            world.stars.removeAll { it.id == id }
            starTrails.remove(id)
        } else if (kind == BodyKind.PLANET) {
            scenario.planets.removeAll { it.id == id }
            world.planets.removeAll { it.id == id }
            trails.remove(id)
        }
        if (tracking?.kind == kind && tracking?.id == id) { tracking = null; onTrackingLost() }
        if (highlighted?.kind == kind && highlighted?.id == id) highlighted = null
        emitBodies()
        postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
        emitBodies()
        emitState()
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewW = w; viewH = h
        val first = !cameraInitialized || oldw == 0 || oldh == 0
        if (first || !cameraTouched) fitCamera()
        else camZoom = camZoom.coerceIn(minZoom, maxZoom)
        cameraInitialized = true
    }

    private fun fitCamera() {
        if (viewW <= 0 || viewH <= 0) return
        val pts = mutableListOf<Pair<Double, Double>>()
        world.stars.forEach { pts.add(it.x to it.y) }
        world.planets.forEach { pts.add(it.x to it.y) }
        if (pts.isEmpty()) {
            camX = 0.0; camY = 0.0; camZoom = min(viewW / 2400.0, viewH / 1350.0)
        } else {
            val minX = pts.minOf { it.first }; val maxX = pts.maxOf { it.first }
            val minY = pts.minOf { it.second }; val maxY = pts.maxOf { it.second }
            val width = max(500.0, maxX - minX + 600.0)
            val height = max(300.0, maxY - minY + 400.0)
            camX = (minX + maxX) / 2.0
            camY = (minY + maxY) / 2.0
            camZoom = min(viewW / width, viewH / height)
        }
        initialZoom = camZoom
        minZoom = camZoom * 0.15
        maxZoom = camZoom * 10.0
    }

    private fun screenToWorld(x: Float, y: Float): Pair<Double, Double> =
        (camX + (x - viewW / 2.0) / camZoom) to (camY + (y - viewH / 2.0) / camZoom)

    private fun worldToScreen(x: Double, y: Double): Pair<Float, Float> =
        (viewW / 2.0 + (x - camX) * camZoom).toFloat() to (viewH / 2.0 + (y - camY) * camZoom).toFloat()

    private fun bodyPosition(sel: EditorSelection): Pair<Double, Double>? = when (sel.kind) {
        BodyKind.STAR -> world.stars.firstOrNull { it.id == sel.id }?.let { it.x to it.y }
        BodyKind.PLANET -> world.planets.firstOrNull { it.id == sel.id }?.let { it.x to it.y }
        else -> null
    }

    private fun centerOn(sel: EditorSelection) {
        val p = bodyPosition(sel) ?: return
        camX = p.first; camY = p.second
        cameraTouched = true
        postInvalidateOnAnimation()
    }

    private fun applyTracking() {
        val tr = tracking ?: return
        val p = bodyPosition(tr)
        if (p == null) {
            tracking = null
            onTrackingLost()
            return
        }
        camX = p.first; camY = p.second
        cameraTouched = true
    }

    private fun cancelTrackingByUser() {
        if (tracking != null) {
            tracking = null
            onTrackingCancelled()
        }
    }

    private fun startCameraGesture(id1: Int, id2: Int) {
        val a = pointers[id1] ?: return
        val b = pointers[id2] ?: return
        cancelTrackingByUser()
        val mx = (a.x + b.x) / 2f
        val my = (a.y + b.y) / 2f
        val (wx, wy) = screenToWorld(mx, my)
        cameraGesture = CameraGesture(
            id1, id2, max(1f, hypot(a.x - b.x, a.y - b.y)), wx, wy, camZoom,
        )
        cameraTouched = true
    }

    private fun applyCameraGesture() {
        val g = cameraGesture ?: return
        val a = pointers[g.id1] ?: return
        val b = pointers[g.id2] ?: return
        val dist = max(1f, hypot(a.x - b.x, a.y - b.y))
        val z = (g.startZoom * dist / g.startDist).coerceIn(minZoom, maxZoom)
        val mx = (a.x + b.x) / 2f
        val my = (a.y + b.y) / 2f
        camZoom = z
        camX = g.anchorX - (mx - viewW / 2.0) / z
        camY = g.anchorY - (my - viewH / 2.0) / z
        cameraTouched = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index); val y = event.getY(index)
                pointers[id] = PointF(x, y)
                if (pointers.size == 1) {
                    lastSingleX = x; lastSingleY = y
                    singlePanning = false
                } else {
                    singlePanning = false
                    val ids = pointers.keys.toList()
                    if (ids.size >= 2) startCameraGesture(ids[0], ids[1])
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    pointers[id]?.set(event.getX(i), event.getY(i))
                }
                if (cameraGesture != null) {
                    applyCameraGesture()
                    return true
                }
                if (pointers.size == 1) {
                    val p = pointers.values.first()
                    val dx = p.x - lastSingleX
                    val dy = p.y - lastSingleY
                    if (hypot(dx, dy) > 1.5f) {
                        if (!singlePanning) { singlePanning = true; cancelTrackingByUser() }
                        camX -= dx / camZoom
                        camY -= dy / camZoom
                        cameraTouched = true
                        postInvalidateOnAnimation()
                    }
                    lastSingleX = p.x; lastSingleY = p.y
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                pointers.remove(id)
                if (cameraGesture != null && (id == cameraGesture?.id1 || id == cameraGesture?.id2)) {
                    cameraGesture = null
                }
                if (pointers.size == 1) {
                    val p = pointers.values.first()
                    lastSingleX = p.x; lastSingleY = p.y
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pointers.clear(); cameraGesture = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateTrails() {
        val t = world.simulatedTime
        if (t == lastTrailTime) return
        lastTrailTime = t
        val alive = HashSet<Int>()
        for (p in world.planets) {
            alive.add(p.id)
            val list = trails.getOrPut(p.id) { mutableListOf() }
            list.add(TrailPoint(t, p.x, p.y))
            val cutoff = t - max(0.0, trailSeconds)
            while (list.isNotEmpty() && list[0].t < cutoff) list.removeAt(0)
        }
        trails.keys.retainAll(alive)
        val aliveStars = HashSet<Int>()
        for (s in world.stars) {
            if (s.fixed) continue
            aliveStars.add(s.id)
            val list = starTrails.getOrPut(s.id) { mutableListOf() }
            list.add(TrailPoint(t, s.x, s.y))
            val cutoff = t - max(0.0, trailSeconds)
            while (list.isNotEmpty() && list[0].t < cutoff) list.removeAt(0)
        }
        starTrails.keys.retainAll(aliveStars)
    }

    private fun emitBodies() {
        val list = mutableListOf<CreatorRunBody>()
        world.stars.forEach { s -> list.add(CreatorRunBody(BodyKind.STAR, s.id, s.radius, s.mass, 0)) }
        world.planets.forEach { p -> list.add(CreatorRunBody(BodyKind.PLANET, p.id, p.radius, null, p.colorIndex)) }
        onBodies(list)
    }

    private fun emitState() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastStateMs < 100) return
        lastStateMs = now
        onState(CreatorRunState(world.simulatedTime, world.stars.size, world.planets.size))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(OrbitPalette.Paper.toArgb())
        // faint background dust (fixed in world space)
        canvas.save()
        canvas.translate(w / 2f, h / 2f)
        canvas.scale(camZoom.toFloat(), camZoom.toFloat())
        canvas.translate(-camX.toFloat(), -camY.toFloat())
        for (b in bgStars) {
            fillPaint.color = AColor.argb((b.alpha * 255f).toInt(), AColor.red(b.color), AColor.green(b.color), AColor.blue(b.color))
            canvas.drawCircle(b.x.toFloat(), b.y.toFloat(), b.radius.toFloat(), fillPaint)
        }
        // Thin gravity-well contours and a lensing halo around stars.
        if (gravityFieldsVisible) {
            for (s in world.stars) {
                linePaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.16f else 0.055f)
                linePaint.strokeWidth = 1.2f / camZoom.toFloat()
                canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), (s.radius * 1.24).toFloat(), linePaint)
                linePaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.08f else 0.035f)
                linePaint.strokeWidth = 1f / camZoom.toFloat()
                for (k in 1..3) {
                    canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), (s.radius * (1.8 + k * 0.95)).toFloat(), linePaint)
                }
            }
        }
        // trails
        if (trailSeconds > 0.0) {
            for ((id, list) in trails) {
                val p = world.planets.firstOrNull { it.id == id } ?: continue
                drawTrail(canvas, list, palette[p.colorIndex % palette.size])
            }
            for ((id, list) in starTrails) {
                if (world.stars.none { it.id == id }) continue
                drawTrail(canvas, list, starGlow)
            }
        }
        for (s in world.stars) drawStar(canvas, s)
        for (p in world.planets) drawPlanet(canvas, p)
        // selection / tracking ring
        val ringSel = tracking ?: highlighted
        if (ringSel != null) {
            val pos = bodyPosition(ringSel)
            if (pos != null) {
                val r = when (ringSel.kind) {
                    BodyKind.STAR -> world.stars.firstOrNull { it.id == ringSel.id }?.radius
                    BodyKind.PLANET -> world.planets.firstOrNull { it.id == ringSel.id }?.radius
                    else -> null
                }
                if (r != null) {
                    linePaint.color = withAlpha(starGlow, 0.67f)
                    linePaint.strokeWidth = 1.3f / camZoom.toFloat()
                    canvas.drawCircle(pos.first.toFloat(), pos.second.toFloat(), (r + 11).toFloat(), linePaint)
                }
            }
        }
        canvas.restore()
        if (dev.showFps) {
            textPaint.color = withAlpha(muted, 0.63f)
            textPaint.textSize = 11f * density
            canvas.drawText("模拟 ${"%.1f".format(java.util.Locale.US, world.simulatedTime)} s", 14f * density, h - 14f * density, textPaint)
        }
    }

    private fun drawTrail(canvas: Canvas, list: List<TrailPoint>, base: Int) {
        if (list.size < 2) return
        val n = list.size
        val step = max(1, n / 40)
        var prev = list[0]
        var i = step
        while (i < n) {
            val cur = list[i]
            val f = i.toFloat() / (n - 1).coerceAtLeast(1)
            linePaint.color = AColor.argb(
                (12 + 90 * f).toInt(), AColor.red(base), AColor.green(base), AColor.blue(base),
            )
            linePaint.strokeWidth = (dev.trailLineWidth.toFloat() * (0.5f + 0.5f * f)) / camZoom.toFloat()
            canvas.drawLine(prev.x.toFloat(), prev.y.toFloat(), cur.x.toFloat(), cur.y.toFloat(), linePaint)
            prev = cur
            i += step
        }
    }

    private fun drawStar(canvas: Canvas, s: SimStar) {
        for (i in 3 downTo 1) {
            fillPaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.10f else 0.035f)
            canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), (s.radius * (0.95 + i * 0.55)).toFloat(), fillPaint)
        }
        if (!starTexturePaint.draw(canvas, s.x.toFloat(), s.y.toFloat(), s.radius.toFloat())) {
            fillPaint.color = starColor
            canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), s.radius.toFloat(), fillPaint)
        }
        fillPaint.color = AColor.argb(18, 255, 255, 255)
        canvas.drawCircle((s.x - s.radius * 0.28).toFloat(), (s.y - s.radius * 0.28).toFloat(), (s.radius * 0.28).toFloat(), fillPaint)
        if (dev.showHitboxes) {
            linePaint.color = AColor.argb(150, 200, 80, 80)
            linePaint.strokeWidth = 1f / camZoom.toFloat()
            canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), s.radius.toFloat(), linePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        AColor.argb((alpha.coerceIn(0f, 1f) * 255).toInt(), AColor.red(color), AColor.green(color), AColor.blue(color))

    private fun drawPlanet(canvas: Canvas, p: SimPlanet) {
        val color = palette[p.colorIndex % palette.size]
        fillPaint.color = AColor.argb(34, AColor.red(color), AColor.green(color), AColor.blue(color))
        canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), (p.radius * 2.6).toFloat(), fillPaint)
        if (!planetTexturePaint.draw(canvas, p.x.toFloat(), p.y.toFloat(), p.radius.toFloat())) {
            fillPaint.color = color
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), p.radius.toFloat(), fillPaint)
        }
        fillPaint.color = AColor.argb(58, 255, 255, 255)
        canvas.drawCircle((p.x - p.radius * 0.3).toFloat(), (p.y - p.radius * 0.34).toFloat(), (p.radius * 0.34).toFloat(), fillPaint)
        if (dev.showHitboxes) {
            linePaint.color = AColor.argb(150, 40, 130, 210)
            linePaint.strokeWidth = 1f / camZoom.toFloat()
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), p.radius.toFloat(), linePaint)
        }
    }
}
