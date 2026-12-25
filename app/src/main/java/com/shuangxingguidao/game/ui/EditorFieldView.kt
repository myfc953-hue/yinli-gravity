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
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.toArgb
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.PlanetDef
import com.shuangxingguidao.game.core.ScenarioDef
import com.shuangxingguidao.game.core.StarDef
import com.shuangxingguidao.game.data.OrbitTextureKind
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

enum class BodyKind { NONE, STAR, PLANET }
enum class EditorTool { SELECT, ADD_STAR, ADD_PLANET }
data class EditorSelection(val kind: BodyKind = BodyKind.NONE, val id: Int = 0)

/** Shared level/scenario editing canvas: grid, stars, planets, selection, drag and velocity handles. */
class EditorFieldView(
    context: Context,
    private val dev: DevConfig,
    private val isScenario: Boolean,
    private var level: LevelDef? = null,
    private var scenario: ScenarioDef? = null,
    private val onSelectionChanged: (EditorSelection) -> Unit = {},
    private val onBeforeMutation: () -> Unit = {},
    private val onModified: () -> Unit = {},
    private val onHint: (String) -> Unit = {},
    var gravityFieldsVisible: Boolean = true,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val starTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.STAR))
    private val planetTexturePaint = BodyTexturePaint(loadTexture(context, OrbitTextureKind.PLANET))
    private val colors: IntArray get() = OrbitPalette.planetColorInts
    private var viewW = 0
    private var viewH = 0
    private var camX = 0.0
    private var camY = 0.0
    private var camZoom = 1.0
    private var minZoom = 0.1
    private var maxZoom = 10.0
    private var cameraTouched = false
    private var cameraInitialized = false

    var tool: EditorTool = EditorTool.SELECT
        set(value) { field = value; invalidate() }
    var gridVisible: Boolean = true
        set(value) { field = value; invalidate() }
    var snapEnabled: Boolean = true
        set(value) { field = value; invalidate() }
    var selection: EditorSelection = EditorSelection()
        private set

    private val pointers = LinkedHashMap<Int, PointF>()
    private var tapPointerId = -1
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapCancelled = false
    private var suppressTap = false
    private var panning = false
    private var downHitObject = false
    private var emptyPointerId = -1
    private var panStartX = 0f
    private var panStartY = 0f
    private var panStartCamX = 0.0
    private var panStartCamY = 0.0
    private var cameraGesture: CameraGesture? = null
    private var drag: DragState? = null

    private data class CameraGesture(
        val id1: Int, val id2: Int, val startDist: Float,
        val anchorX: Double, val anchorY: Double, val startZoom: Double,
    )
    private data class DragState(
        val pointerId: Int, val kind: BodyKind, val id: Int,
        val startScreenX: Float, val startScreenY: Float,
        val startX: Double, val startY: Double,
        val velocityDrag: Boolean, var mutated: Boolean = false,
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }
    private val paper: Int get() = OrbitPalette.Map.toArgb()
    private val paperDeep: Int get() = OrbitPalette.PaperDeep.toArgb()
    private val ink: Int get() = OrbitPalette.Ink.toArgb()
    private val muted: Int get() = OrbitPalette.Muted.toArgb()
    private val starColor: Int get() = OrbitPalette.Star.toArgb()
    private val starGlow: Int get() = OrbitPalette.StarGlow.toArgb()

    init {
        isFocusable = true
        isClickable = true
    }

    fun setModel(level: LevelDef? = null, scenario: ScenarioDef? = null) {
        this.level = level
        this.scenario = scenario
        if (selection.kind != BodyKind.NONE) {
            val exists = when (selection.kind) {
                BodyKind.STAR -> (level?.stars ?: scenario?.stars)?.any { it.id == selection.id } == true
                BodyKind.PLANET -> scenario?.planets?.any { it.id == selection.id } == true
                else -> false
            }
            if (!exists) setSelection(EditorSelection(), false)
        }
        invalidate()
    }

    fun setSelection(sel: EditorSelection, notify: Boolean = true) {
        selection = sel
        if (notify) onSelectionChanged(sel)
        invalidate()
    }

    fun selectById(kind: BodyKind, id: Int, center: Boolean = false) {
        setSelection(EditorSelection(kind, id))
        if (center) centerOnBody(kind, id)
    }

    fun clearSelection() = setSelection(EditorSelection())

    fun resetCamera() {
        if (viewW <= 0 || viewH <= 0) return
        cameraTouched = false
        fitCamera()
        invalidate()
    }

    fun invalidateField() = invalidate()

    private fun centerOnBody(kind: BodyKind, id: Int) {
        val pos = bodyPosition(kind, id) ?: return
        camX = pos.first; camY = pos.second
        if (!isScenario) clampCamera()
        invalidate()
    }

    private fun fitCamera() {
        if (viewW <= 0 || viewH <= 0) return
        if (isScenario) {
            val sc = scenario
            val pts = mutableListOf<Pair<Double, Double>>()
            sc?.stars?.forEach { pts.add(it.x to it.y) }
            sc?.planets?.forEach { pts.add(it.x to it.y) }
            if (pts.isEmpty()) {
                camX = 0.0; camY = 0.0; camZoom = min(viewW / 2400.0, viewH / 1350.0)
            } else {
                val minX = pts.minOf { it.first }; val maxX = pts.maxOf { it.first }
                val minY = pts.minOf { it.second }; val maxY = pts.maxOf { it.second }
                val width = max(600.0, maxX - minX + 600.0)
                val height = max(400.0, maxY - minY + 400.0)
                camX = (minX + maxX) / 2.0
                camY = (minY + maxY) / 2.0
                camZoom = min(viewW / width, viewH / height)
            }
            minZoom = camZoom * 0.2
            maxZoom = camZoom * 8.0
        } else {
            val lv = level ?: return
            camX = 0.0; camY = 0.0
            camZoom = min(viewW / lv.mapW, viewH / lv.mapH)
            minZoom = camZoom
            maxZoom = camZoom * 8.0
        }
        if (isScenario) {
            camZoom = camZoom.coerceIn(minZoom, maxZoom)
        }
    }

    private fun refreshCameraBoundsOnly() {
        if (!isScenario) {
            val lv = level ?: return
            minZoom = min(viewW / lv.mapW, viewH / lv.mapH)
            maxZoom = max(minZoom * 8.0, minZoom)
            camZoom = camZoom.coerceIn(minZoom, maxZoom)
            clampCamera()
        }
    }

    private fun clampCamera() {
        val lv = level ?: return
        if (isScenario) return
        val hw = viewW / (2.0 * camZoom)
        val hh = viewH / (2.0 * camZoom)
        camX = if (2 * hw >= lv.mapW) 0.0 else camX.coerceIn(-lv.mapW / 2 + hw, lv.mapW / 2 - hw)
        camY = if (2 * hh >= lv.mapH) 0.0 else camY.coerceIn(-lv.mapH / 2 + hh, lv.mapH / 2 - hh)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewW = w; viewH = h
        val first = !cameraInitialized || oldw == 0 || oldh == 0
        if (first || !cameraTouched) {
            fitCamera()
            cameraInitialized = true
        } else {
            refreshCameraBoundsOnly()
        }
        invalidate()
    }

    private fun screenToWorld(x: Float, y: Float): Pair<Double, Double> =
        (camX + (x - viewW / 2.0) / camZoom) to (camY + (y - viewH / 2.0) / camZoom)

    private fun worldToScreen(x: Double, y: Double): Pair<Float, Float> =
        (viewW / 2.0 + (x - camX) * camZoom).toFloat() to (viewH / 2.0 + (y - camY) * camZoom).toFloat()

    private fun bodyPosition(kind: BodyKind, id: Int): Pair<Double, Double>? {
        return when (kind) {
            BodyKind.STAR -> (level?.stars ?: scenario?.stars)?.firstOrNull { it.id == id }?.let { it.x to it.y }
            BodyKind.PLANET -> scenario?.planets?.firstOrNull { it.id == id }?.let { it.x to it.y }
            else -> null
        }
    }

    private fun bodyRadius(kind: BodyKind, id: Int): Double? = when (kind) {
        BodyKind.STAR -> (level?.stars ?: scenario?.stars)?.firstOrNull { it.id == id }?.radius
        BodyKind.PLANET -> scenario?.planets?.firstOrNull { it.id == id }?.radius
        else -> null
    }

    private fun bodyVelocity(kind: BodyKind, id: Int): Pair<Double, Double>? = when (kind) {
        BodyKind.STAR -> scenario?.stars?.firstOrNull { it.id == id }?.let { it.vx to it.vy }
        BodyKind.PLANET -> scenario?.planets?.firstOrNull { it.id == id }?.let { it.vx to it.vy }
        else -> null
    }

    private fun hitBody(sx: Float, sy: Float): Pair<BodyKind, Int>? {
        var bestKind = BodyKind.NONE; var bestId = 0; var bestScore = Float.MAX_VALUE
        val stars = if (isScenario) scenario?.stars else level?.stars
        stars?.forEach { s ->
            val (x, y) = worldToScreen(s.x, s.y)
            val rr = (s.radius * camZoom).toFloat() + 24f * density
            val d = hypot(sx - x, sy - y)
            if (d <= rr && d < bestScore) { bestKind = BodyKind.STAR; bestId = s.id; bestScore = d }
        }
        if (isScenario) {
            scenario?.planets?.forEach { p ->
                val (x, y) = worldToScreen(p.x, p.y)
                val rr = max(p.radius * camZoom, 18.0 * density).toFloat()
                val d = hypot(sx - x, sy - y)
                if (d <= rr && d < bestScore) { bestKind = BodyKind.PLANET; bestId = p.id; bestScore = d }
            }
        }
        return if (bestKind == BodyKind.NONE) null else bestKind to bestId
    }

    private fun velocityHandleScreen(): Pair<Float, Float>? {
        if (!isScenario || selection.kind == BodyKind.NONE) return null
        val pos = bodyPosition(selection.kind, selection.id) ?: return null
        val vel = bodyVelocity(selection.kind, selection.id) ?: return null
        val (bx, by) = worldToScreen(pos.first, pos.second)
        val speed = hypot(vel.first, vel.second)
        val scale = 0.38f * density
        return if (speed < 0.01) {
            (bx + 60f * density) to by
        } else {
            val capped = min(speed * scale.toDouble(), 165.0 * density).toFloat()
            val ux = (vel.first / speed).toFloat(); val uy = (vel.second / speed).toFloat()
            (bx + ux * capped) to (by + uy * capped)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index); val y = event.getY(index)
                pointers[id] = PointF(x, y)
                if (pointers.size == 1) {
                    tapPointerId = id; tapDownX = x; tapDownY = y; tapCancelled = false; suppressTap = false
                    panning = false
                    downHitObject = false
                    if (tool == EditorTool.SELECT) {
                        val handle = velocityHandleScreen()
                        if (handle != null && hypot(x - handle.first, y - handle.second) <= 28f * density) {
                            val pos = bodyPosition(selection.kind, selection.id)
                            if (pos != null) {
                                drag = DragState(id, selection.kind, selection.id, x, y, pos.first, pos.second, true)
                                downHitObject = true
                                emptyPointerId = -1
                                return true
                            }
                        }
                        val hit = hitBody(x, y)
                        if (hit != null) {
                            setSelection(EditorSelection(hit.first, hit.second))
                            val pos = bodyPosition(hit.first, hit.second)
                            if (pos != null) {
                                drag = DragState(id, hit.first, hit.second, x, y, pos.first, pos.second, false)
                                downHitObject = true
                                emptyPointerId = -1
                                return true
                            }
                        }
                    }
                    // Single-finger pan / tap candidate.
                    emptyPointerId = id
                    panStartX = x; panStartY = y
                    panStartCamX = camX; panStartCamY = camY
                } else {
                    tapPointerId = -1
                    suppressTap = true
                    drag = null
                    panning = false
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
                val movingId = event.getPointerId(0)
                val currentDrag = drag
                if (currentDrag != null && currentDrag.pointerId == movingId) {
                    val dxScreen = event.getX(0) - currentDrag.startScreenX
                    val dyScreen = event.getY(0) - currentDrag.startScreenY
                    if (hypot(dxScreen, dyScreen) > 6f * density) {
                        if (!currentDrag.mutated) {
                            onBeforeMutation()
                            currentDrag.mutated = true
                        }
                        val pos = bodyPosition(currentDrag.kind, currentDrag.id)
                        if (currentDrag.velocityDrag && pos != null) {
                            val (bx, by) = worldToScreen(pos.first, pos.second)
                            val vx = (event.getX(0) - bx) / (0.38f * density)
                            val vy = (event.getY(0) - by) / (0.38f * density)
                            setBodyVelocity(currentDrag.kind, currentDrag.id, vx.toDouble(), vy.toDouble())
                            onModified()
                            invalidate()
                            return true
                        }
                        val startPos = currentDrag.startX to currentDrag.startY
                        val newX = startPos.first + dxScreen / camZoom
                        val newY = startPos.second + dyScreen / camZoom
                        moveBody(currentDrag.kind, currentDrag.id, newX, newY)
                        onModified()
                        invalidate()
                        return true
                    }
                    tapCancelled = tapPointerId != -1 && hypot(
                        event.getX(0) - tapDownX, event.getY(0) - tapDownY
                    ) > 10f * density
                    return true
                }
                if (!panning && emptyPointerId == motionPointerId(event) && tapPointerId == emptyPointerId) {
                    val dx = event.getX(0) - panStartX
                    val dy = event.getY(0) - panStartY
                    if (hypot(dx, dy) > 10f * density) {
                        panning = true
                        tapCancelled = true
                        cameraTouched = true
                    }
                }
                if (panning) {
                    val dx = event.getX(0) - panStartX
                    val dy = event.getY(0) - panStartY
                    camX = panStartCamX - dx / camZoom
                    camY = panStartCamY - dy / camZoom
                    if (!isScenario) clampCamera()
                    invalidate()
                    return true
                }
                if (tapPointerId != -1) {
                    if (hypot(event.getX(0) - tapDownX, event.getY(0) - tapDownY) > 10f * density) tapCancelled = true
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index); val y = event.getY(index)
                val dragWasMutated = drag?.pointerId == id && drag?.mutated == true
                val dragKind = drag?.kind
                val dragId = drag?.id
                pointers.remove(id)
                if (cameraGesture != null && (id == cameraGesture!!.id1 || id == cameraGesture!!.id2)) {
                    cameraGesture = null
                }
                if (drag?.pointerId == id) {
                    drag = null
                }
                if (cameraGesture == null && pointers.isEmpty()) {
                    suppressTap = false
                    if (!panning && tapPointerId == id && !tapCancelled) {
                        if (tool == EditorTool.ADD_STAR || tool == EditorTool.ADD_PLANET) {
                            addBodyAt(x, y)
                        } else if (tool == EditorTool.SELECT && !dragWasMutated && !downHitObject) {
                            // Tapping empty space clears selection; tapping a body already selected it on down.
                            if (hitBody(x, y) == null) clearSelection()
                        }
                    }
                    tapPointerId = -1
                    panning = false
                    emptyPointerId = -1
                    suppressTap = false
                    downHitObject = false
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pointers.clear(); drag = null; cameraGesture = null; tapPointerId = -1
                panning = false; suppressTap = false; emptyPointerId = -1
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun motionPointerId(event: MotionEvent): Int = if (event.pointerCount > 0) event.getPointerId(0) else -1

    private fun startCameraGesture(id1: Int, id2: Int) {
        val a = pointers[id1] ?: return
        val b = pointers[id2] ?: return
        val mx = (a.x + b.x) / 2f
        val my = (a.y + b.y) / 2f
        val (wx, wy) = screenToWorld(mx, my)
        cameraGesture = CameraGesture(
            id1, id2, max(1f, hypot(a.x - b.x, a.y - b.y)), wx, wy, camZoom,
        )
        cameraTouched = true
        drag = null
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
        if (!isScenario) clampCamera()
        cameraTouched = true
        invalidate()
    }

    private fun moveBody(kind: BodyKind, id: Int, x: Double, y: Double) {
        val snap = snapEnabled
        val step = if (isScenario) 50.0 else (level?.gridStep ?: 50.0)
        val targetX = if (snap) (x / step).roundToLong() * step else x
        val targetY = if (snap) (y / step).roundToLong() * step else y
        if (kind == BodyKind.STAR) {
            val s = (level?.stars ?: scenario?.stars)?.firstOrNull { it.id == id } ?: return
            s.x = targetX; s.y = targetY
            if (!isScenario) {
                val lv = level ?: return
                s.x = s.x.coerceIn(-lv.mapW / 2, lv.mapW / 2)
                s.y = s.y.coerceIn(-lv.mapH / 2, lv.mapH / 2)
            }
        } else if (kind == BodyKind.PLANET) {
            val p = scenario?.planets?.firstOrNull { it.id == id } ?: return
            p.x = targetX; p.y = targetY
        }
    }

    private fun setBodyVelocity(kind: BodyKind, id: Int, vx: Double, vy: Double) {
        if (kind == BodyKind.STAR) {
            val s = scenario?.stars?.firstOrNull { it.id == id } ?: return
            s.vx = vx; s.vy = vy
        } else if (kind == BodyKind.PLANET) {
            val p = scenario?.planets?.firstOrNull { it.id == id } ?: return
            p.vx = vx; p.vy = vy
        }
    }

    private fun addBodyAt(sx: Float, sy: Float) {
        val (wx, wy) = screenToWorld(sx, sy)
        if (tool == EditorTool.ADD_STAR) {
            val stars = if (isScenario) scenario?.stars else level?.stars
            if (stars == null) return
            if (stars.size >= (if (isScenario) dev.maxCreatorBodies else dev.maxStars)) {
                onHint(if (isScenario) i18n("天体数量已达上限") else i18n("恒星数量已达上限"))
                return
            }
            if (!isScenario) {
                val lv = level ?: return
                if (abs(wx) > lv.mapW / 2 || abs(wy) > lv.mapH / 2) { onHint(i18n("请在地图范围内放置恒星")); return }
            }
            val step = if (isScenario) 50.0 else (level?.gridStep ?: 50.0)
            var x = if (snapEnabled) (wx / step).roundToLong() * step else wx
            var y = if (snapEnabled) (wy / step).roundToLong() * step else wy
            if (!isScenario) {
                val lv = level ?: return
                x = x.coerceIn(-lv.mapW / 2, lv.mapW / 2); y = y.coerceIn(-lv.mapH / 2, lv.mapH / 2)
            }
            onBeforeMutation()
            val newId = ((stars.maxOfOrNull { it.id } ?: 0) + 1)
            stars.add(StarDef(newId, x, y, 26.0))
            setSelection(EditorSelection(BodyKind.STAR, newId))
            onModified()
            invalidate()
        } else if (tool == EditorTool.ADD_PLANET && isScenario) {
            val sc = scenario ?: return
            if (sc.stars.size + sc.planets.size >= dev.maxCreatorBodies) { onHint(i18n("天体数量已达上限")); return }
            val step = 50.0
            val x = if (snapEnabled) (wx / step).roundToLong() * step else wx
            val y = if (snapEnabled) (wy / step).roundToLong() * step else wy
            onBeforeMutation()
            val newId = ((sc.planets.maxOfOrNull { it.id } ?: 0) + 1)
            sc.planets.add(PlanetDef(newId, x, y, 6.0, 0.0, 0.0, sc.planets.size % colors.size))
            setSelection(EditorSelection(BodyKind.PLANET, newId))
            onModified()
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (viewW <= 0 || viewH <= 0) return
        canvas.drawColor(paperDeep)
        val mapRect = if (!isScenario && level != null) {
            val lv = level!!
            val (l, t) = worldToScreen(-lv.mapW / 2, -lv.mapH / 2)
            val (r, b) = worldToScreen(lv.mapW / 2, lv.mapH / 2)
            RectF(l, t, r, b)
        } else null
        if (mapRect != null) {
            fillPaint.color = paper
            canvas.drawRect(mapRect, fillPaint)
        }
        canvas.save()
        canvas.translate(viewW / 2f, viewH / 2f)
        canvas.scale(camZoom.toFloat(), camZoom.toFloat())
        canvas.translate(-camX.toFloat(), -camY.toFloat())

        if (gridVisible) drawGrid(canvas)
        if (mapRect != null) {
            linePaint.color = withAlpha(OrbitPalette.MapLine.toArgb(), 0.37f)
            linePaint.strokeWidth = 1.2f / camZoom.toFloat()
            linePaint.pathEffect = null
            canvas.drawRect(-(level!!.mapW / 2).toFloat(), -(level!!.mapH / 2).toFloat(), (level!!.mapW / 2).toFloat(), (level!!.mapH / 2).toFloat(), linePaint)
        }

        val stars = if (isScenario) scenario?.stars else level?.stars
        stars?.forEach {
            if (gravityFieldsVisible) drawGravityFields(canvas, it)
            drawStar(canvas, it)
        }
        if (isScenario) scenario?.planets?.forEach { drawPlanet(canvas, it) }

        // Selection halo (screen-constant stroke via 1/zoom width).
        if (selection.kind != BodyKind.NONE) {
            val pos = bodyPosition(selection.kind, selection.id)
            val radius = bodyRadius(selection.kind, selection.id)
            if (pos != null && radius != null) {
                linePaint.color = withAlpha(starGlow, 0.60f)
                linePaint.strokeWidth = 1.3f / camZoom.toFloat()
                linePaint.pathEffect = DashPathEffect(
                    floatArrayOf(7f / camZoom.toFloat(), 6f / camZoom.toFloat()), 0f
                )
                canvas.drawCircle(pos.first.toFloat(), pos.second.toFloat(), (radius + 10).toFloat(), linePaint)
                linePaint.pathEffect = null
            }
        }
        canvas.restore()

        // Screen-space labels and velocity arrows.
        val all = mutableListOf<Triple<BodyKind, Int, Pair<Double, Double>>>()
        stars?.forEach { all.add(Triple(BodyKind.STAR, it.id, it.x to it.y)) }
        scenario?.planets?.forEach { all.add(Triple(BodyKind.PLANET, it.id, it.x to it.y)) }
        if (isScenario) {
            for ((k, id, pos) in all) {
                val vel = bodyVelocity(k, id) ?: continue
                val speed = hypot(vel.first, vel.second)
                if (speed < 1.0) continue
                val (bx, by) = worldToScreen(pos.first, pos.second)
                val len = min(speed * 0.38 * density, 165.0 * density).toFloat()
                val ux = (vel.first / speed).toFloat(); val uy = (vel.second / speed).toFloat()
                val ex = bx + ux * len; val ey = by + uy * len
                val isSel = selection.kind == k && selection.id == id
                linePaint.color = withAlpha(muted, if (isSel) 0.82f else 0.28f)
                linePaint.strokeWidth = if (isSel) 1.8f * density else 1.1f * density
                linePaint.pathEffect = null
                canvas.drawLine(bx, by, ex, ey, linePaint)
                if (isSel) {
                    fillPaint.color = OrbitPalette.Card.toArgb()
                    canvas.drawCircle(ex, ey, 8f * density, fillPaint)
                    linePaint.color = ink
                    linePaint.strokeWidth = 1.4f * density
                    canvas.drawCircle(ex, ey, 8f * density, linePaint)
                    textPaint.color = withAlpha(muted, 0.75f)
                    textPaint.textSize = 10f * density
                    canvas.drawText(i18n("速度"), ex + 11f * density, ey - 8f * density, textPaint)
                }
            }
            if (selection.kind != BodyKind.NONE) {
                val vel = bodyVelocity(selection.kind, selection.id)
                val pos = bodyPosition(selection.kind, selection.id)
                if (vel != null && pos != null && hypot(vel.first, vel.second) < 0.01) {
                    val (bx, by) = worldToScreen(pos.first, pos.second)
                    val hx = bx + 60f * density
                    linePaint.color = withAlpha(muted, 0.46f)
                    linePaint.strokeWidth = 1.2f * density
                    linePaint.pathEffect = DashPathEffect(floatArrayOf(5f * density, 5f * density), 0f)
                    canvas.drawLine(bx, by, hx, by, linePaint)
                    linePaint.pathEffect = null
                    fillPaint.color = OrbitPalette.Card.toArgb()
                    canvas.drawCircle(hx, by, 8f * density, fillPaint)
                    linePaint.color = ink
                    linePaint.strokeWidth = 1.4f * density
                    canvas.drawCircle(hx, by, 8f * density, linePaint)
                }
            }
        }
        // Labels.
        textPaint.textSize = 10.5f * density
        textPaint.color = withAlpha(ink, 0.74f)
        val starList = stars ?: emptyList()
        for ((i, s) in starList.withIndex()) {
            val (x, y) = worldToScreen(s.x, s.y)
            val r = (s.radius * camZoom).toFloat()
            canvas.drawText(i18n("星 %s", "Star %s", i + 1), x - 14f * density, y + r + 17f * density, textPaint)
        }
        if (isScenario) {
            scenario?.planets?.forEachIndexed { i, p ->
                val (x, y) = worldToScreen(p.x, p.y)
                val r = max(p.radius * camZoom, 4.0 * density).toFloat()
                textPaint.color = withAlpha(ink, 0.74f)
                canvas.drawText(i18n("行星 %s", "Planet %s", i + 1), x - 17f * density, y + r + 17f * density, textPaint)
            }
        }
    }

    private fun drawGrid(canvas: Canvas) {
        val step = if (isScenario) 50.0 else (level?.gridStep ?: 50.0)
        if (step <= 0) return
        val left: Double
        val right: Double
        val top: Double
        val bottom: Double
        if (isScenario) {
            left = camX - viewW / (2 * camZoom); right = camX + viewW / (2 * camZoom)
            top = camY - viewH / (2 * camZoom); bottom = camY + viewH / (2 * camZoom)
        } else {
            val lv = level ?: return
            left = -lv.mapW / 2; right = lv.mapW / 2; top = -lv.mapH / 2; bottom = lv.mapH / 2
        }
        linePaint.pathEffect = null
        var gx = (left / step).toLong() * step.toLong()
        var i = 0
        while (gx <= right.toLong() + step) {
            val major = (gx / step).toLong() % 5L == 0L
            linePaint.color = withAlpha(muted, if (major) 0.24f else 0.125f)
            linePaint.strokeWidth = ((if (major) 1.0f else 0.65f) / camZoom.toFloat()).toFloat()
            canvas.drawLine(gx.toFloat(), top.toFloat(), gx.toFloat(), bottom.toFloat(), linePaint)
            gx += step.toLong(); i++
            if (i > 1000) break
        }
        var gy = (top / step).toLong() * step.toLong()
        i = 0
        while (gy <= bottom.toLong() + step) {
            val major = (gy / step).toLong() % 5L == 0L
            linePaint.color = withAlpha(muted, if (major) 0.24f else 0.125f)
            linePaint.strokeWidth = ((if (major) 1.0f else 0.65f) / camZoom.toFloat()).toFloat()
            canvas.drawLine(left.toFloat(), gy.toFloat(), right.toFloat(), gy.toFloat(), linePaint)
            gy += step.toLong(); i++
            if (i > 1000) break
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        AColor.argb((alpha.coerceIn(0f, 1f) * 255).toInt(), AColor.red(color), AColor.green(color), AColor.blue(color))

    private fun drawStar(canvas: Canvas, s: StarDef) {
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
    }

    private fun drawGravityFields(canvas: Canvas, s: StarDef) {
        linePaint.pathEffect = null
        linePaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.16f else 0.055f)
        linePaint.strokeWidth = 1.2f / camZoom.toFloat()
        canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), (s.radius * 1.24).toFloat(), linePaint)
        linePaint.color = withAlpha(starGlow, if (OrbitPalette.isDark) 0.09f else 0.035f)
        for (i in 1..2) {
            linePaint.strokeWidth = (0.9f - i * 0.15f) / camZoom.toFloat()
            canvas.drawCircle(s.x.toFloat(), s.y.toFloat(), (s.radius * (1.75 + i * 0.8)).toFloat(), linePaint)
        }
    }

    private fun drawPlanet(canvas: Canvas, p: PlanetDef) {
        val color = colors[p.colorIndex % colors.size]
        fillPaint.color = AColor.argb(34, AColor.red(color), AColor.green(color), AColor.blue(color))
        canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), (p.radius * 2.6).toFloat(), fillPaint)
        if (!planetTexturePaint.draw(canvas, p.x.toFloat(), p.y.toFloat(), p.radius.toFloat())) {
            fillPaint.color = color
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), p.radius.toFloat(), fillPaint)
        }
        fillPaint.color = AColor.argb(58, 255, 255, 255)
        canvas.drawCircle((p.x - p.radius * 0.3).toFloat(), (p.y - p.radius * 0.34).toFloat(), (p.radius * 0.34).toFloat(), fillPaint)
    }
}
