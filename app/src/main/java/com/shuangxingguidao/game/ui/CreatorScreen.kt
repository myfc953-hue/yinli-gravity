package com.shuangxingguidao.game.ui

import com.shuangxingguidao.game.core.i18n

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.ScenarioDef
import com.shuangxingguidao.game.core.Validation
import com.shuangxingguidao.game.core.newId
import com.shuangxingguidao.game.core.starMass
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.data.ShareCodec
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun CreatorScreen(store: OrbitStore, onBack: () -> Unit, openLibraryInitially: Boolean = false) {
    val context = LocalContext.current
    val dev = store.devConfig
    val revision = store.revision
    var scenario by remember { mutableStateOf(store.newScenario()) }
    var version by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(EditorSelection()) }
    var tool by remember { mutableStateOf(EditorTool.SELECT) }
    var gridVisible by remember { mutableStateOf(store.profile.settings.gridDefault) }
    var snapEnabled by remember { mutableStateOf(true) }
    var dirty by remember { mutableStateOf(false) }
    val undo = remember { mutableStateListOf<ScenarioDef>() }
    val redo = remember { mutableStateListOf<ScenarioDef>() }
    var fieldView by remember { mutableStateOf<EditorFieldView?>(null) }
    var runView by remember { mutableStateOf<CreatorRunView?>(null) }
    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var timeScale by remember { mutableStateOf(1.0) }
    var runBodies by remember { mutableStateOf<List<CreatorRunBody>>(emptyList()) }
    var runState by remember { mutableStateOf(CreatorRunState(0.0, 0, 0)) }
    var followSelected by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeSeq by remember { mutableIntStateOf(0) }
    var showBackConfirm by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(openLibraryInitially) }
    var libraryFromMenu by remember { mutableStateOf(openLibraryInitially) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var pendingReplace by remember { mutableStateOf<ScenarioDef?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val errors = remember(version, dev.maxCreatorBodies) { Validation.validateScenario(scenario, dev.maxCreatorBodies) }
    val editBodies = remember(version) {
        buildList {
            scenario.stars.forEach { add(CreatorRunBody(BodyKind.STAR, it.id, it.radius, starMass(it.radius, scenario.starMassScale, scenario.starMassExponent), 0)) }
            scenario.planets.forEach { add(CreatorRunBody(BodyKind.PLANET, it.id, it.radius, null, it.colorIndex)) }
        }
    }
    val bodies = if (running) runBodies else editBodies
    val selectedStar = scenario.stars.firstOrNull { selected.kind == BodyKind.STAR && it.id == selected.id }
    val selectedPlanet = scenario.planets.firstOrNull { selected.kind == BodyKind.PLANET && it.id == selected.id }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(noticeSeq) {
        if (notice != null) {
            delay(2800)
            notice = null
        }
    }

    fun bump() {
        version++
        dirty = true
    }

    fun pushUndo() {
        undo.add(scenario.deepCopy())
        if (undo.size > 60) undo.removeAt(0)
        redo.clear()
    }

    fun loadModel(newScenario: ScenarioDef) {
        scenario = newScenario.deepCopy()
        undo.clear(); redo.clear()
        libraryFromMenu = false
        selected = EditorSelection()
        tool = EditorTool.SELECT
        running = false; paused = false; followSelected = false
        fieldView?.setModel(null, scenario)
        fieldView?.clearSelection()
        fieldView?.resetCamera()
        fieldView?.invalidateField()
        version++
        dirty = false
    }

    fun closeLibrary() {
        showLibrary = false
        if (libraryFromMenu) {
            libraryFromMenu = false
            onBack()
        }
    }

    fun requestReplace(newScenario: ScenarioDef) {
        if (dirty) {
            showLibrary = false
            pendingReplace = newScenario
        } else {
            showLibrary = false
            loadModel(newScenario)
        }
    }

    fun saveCurrent(showMessage: Boolean = true): Boolean {
        val errs = store.saveScenario(scenario)
        if (errs.isEmpty()) {
            dirty = false
            if (showMessage) { notice = i18n("已保存，可在 沙盒 › 我的场景 找到"); noticeSeq++ }
            return true
        }
        notice = errs.joinToString("；"); noticeSeq++
        return false
    }

    fun startRun() {
        if (errors.isNotEmpty()) {
            notice = errors.firstOrNull() ?: i18n("场景参数有误")
            noticeSeq++
            return
        }
        AudioHub.play("click")
        running = true
        paused = false
        timeScale = 1.0
        followSelected = false
        runBodies = emptyList()
        runState = CreatorRunState(0.0, 0, 0)
        runView = null
        fieldView?.clearSelection()
        // AndroidView recreates with the current scenario; selection is kept for highlighting if still present.
    }

    fun stopRun() {
        running = false
        paused = false
        followSelected = false
        runView = null
        runBodies = emptyList()
        selected = EditorSelection()
        version++
    }

    fun requestBack() {
        when {
            running -> stopRun()
            dirty -> showBackConfirm = true
            else -> onBack()
        }
    }

    fun copyShareCode() {
        try {
            val code = ShareCodec.encodeScenario(scenario)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(i18n("引力创造场景"), code))
            Toast.makeText(context, i18n("场景特征码已复制（%s 字符）", "Scene code copied (%s characters)", code.length), Toast.LENGTH_SHORT).show()
            AudioHub.play("click")
        } catch (e: Exception) {
            notice = i18n("复制失败：%s", "Copy failed: %s", e.message ?: ""); noticeSeq++
        }
    }

    fun parseImport() {
        try {
            val decoded = ShareCodec.decodeScenario(importText)
            if (store.scenarios.any { it.id == decoded.id }) decoded.id = newId("scene")
            val errs = Validation.validateScenario(decoded, dev.maxCreatorBodies)
            if (errs.isNotEmpty()) { importError = errs.joinToString("；"); return }
            showImport = false
            importError = null
            notice = i18n("特征码解析成功"); noticeSeq++
            requestReplace(decoded)
        } catch (e: Exception) {
            importError = e.message ?: i18n("无法解析特征码")
        }
    }

    fun selectBody(kind: BodyKind, id: Int) {
        selected = EditorSelection(kind, id)
        if (running) {
            followSelected = true
            runView?.setTracked(kind, id)
            runView?.setHighlighted(kind, id)
        } else {
            tool = EditorTool.SELECT
            fieldView?.selectById(kind, id, center = true)
        }
    }

    fun deleteBody(kind: BodyKind, id: Int) {
        pushUndo()
        if (running) {
            runView?.deleteBody(kind, id)
        } else {
            if (kind == BodyKind.STAR) scenario.stars.removeAll { it.id == id }
            else scenario.planets.removeAll { it.id == id }
            fieldView?.setModel(null, scenario)
            fieldView?.clearSelection()
        }
        if (selected.kind == kind && selected.id == id) {
            selected = EditorSelection()
            followSelected = false
        }
        version++
        dirty = true
    }

    BackHandler(enabled = true) {
        when {
            showBackConfirm -> showBackConfirm = false
            pendingReplace != null -> pendingReplace = null
            pendingDelete != null -> pendingDelete = null
            showImport -> showImport = false
            showLibrary -> closeLibrary()
            fullscreen -> {
                fullscreen = false
                panelOpen = false
                AudioHub.play("click")
            }
            panelOpen -> panelOpen = false
            running -> stopRun()
            dirty -> showBackConfirm = true
            else -> onBack()
        }
    }

    LaunchedEffect(running, paused, runView) {
        runView?.setPaused(paused)
    }
    LaunchedEffect(running, timeScale, runView) {
        runView?.setTimeScale(timeScale)
    }
    LaunchedEffect(running, followSelected, selected, runView, runBodies) {
        val rv = runView
        if (running && rv != null) {
            if (followSelected && selected.kind != BodyKind.NONE) rv.setTracked(selected.kind, selected.id)
            else rv.setTracked(BodyKind.NONE, 0)
            rv.setHighlighted(selected.kind, selected.id)
        }
    }
    LaunchedEffect(running, runBodies) {
        if (running && selected.kind != BodyKind.NONE && runBodies.none { it.kind == selected.kind && it.id == selected.id }) {
            selected = EditorSelection()
            followSelected = false
        }
    }

    Box(Modifier.fillMaxSize().background(OrbitPalette.Paper)) {
        Box(Modifier.fillMaxSize()) {
            if (running) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        CreatorRunView(
                            context = ctx,
                            scenario = scenario,
                            dev = dev,
                            onState = { runState = it },
                            onBodies = { list -> runBodies = list },
                            onSound = { AudioHub.play(it) },
                            onTrackingCancelled = { followSelected = false },
                            onTrackingLost = { followSelected = false },
                            gravityFieldsVisible = store.profile.settings.showGravityFields,
                            trailSeconds = store.profile.settings.trailSeconds,
                        ).also { runView = it }
                    },
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        EditorFieldView(
                            context = ctx,
                            dev = dev,
                            isScenario = true,
                            scenario = scenario,
                            onSelectionChanged = { sel -> selected = sel },
                            onBeforeMutation = { pushUndo() },
                            onModified = { bump() },
                            onHint = { msg -> notice = msg; noticeSeq++ },
                            gravityFieldsVisible = store.profile.settings.showGravityFields,
                        ).also { fieldView = it }
                    },
                    update = { view ->
                        view.tool = tool
                        view.gridVisible = gridVisible
                        view.snapEnabled = snapEnabled
                        view.setModel(null, scenario)
                        view.gravityFieldsVisible = store.profile.settings.showGravityFields
                    },
                )
            }
        }

        if (!fullscreen) {
            Surface(
                modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp),
                shape = RoundedCornerShape(24.dp),
                color = OrbitPalette.Card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, OrbitPalette.Hairline),
                shadowElevation = 2.dp,
            ) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    EditorChip(i18n("返回"), false) { requestBack() }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(178.dp)) {
                        Text(i18n("创造模式"), style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink, maxLines = 1)
                        Text(
                            if (running) {
                                if (paused) i18n("已暂停 · t=%.1fs", "Paused · t=%.1fs", runState.simulatedTime)
                                else i18n("模拟中 · t=%.1fs · %s 恒星 / %s 行星", "Simulating · t=%.1fs · %s stars / %s planets", runState.simulatedTime, runState.starCount, runState.planetCount)
                            } else {
                                scenario.name + if (dirty) i18n(" · 未保存") else ""
                            },
                            style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp),
                shape = RoundedCornerShape(24.dp),
                color = OrbitPalette.Card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, OrbitPalette.Hairline),
                shadowElevation = 2.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (running) {
                        OrbitOutlinedButton(i18n("倍速 %s", "Speed %s", formatSpeed(timeScale)), {
                            AudioHub.play("click")
                            timeScale = nextTimeScale(timeScale)
                        })
                        OrbitPrimaryButton(if (paused) i18n("继续") else i18n("暂停"), {
                            AudioHub.play("click")
                            paused = !paused
                        })
                        OrbitOutlinedButton(i18n("停止并编辑"), {
                            AudioHub.play("click")
                            panelOpen = false
                            stopRun()
                        })
                    } else {
                        OrbitOutlinedButton(i18n("保存"), { if (saveCurrent()) AudioHub.play("click") }, enabled = errors.isEmpty())
                        OrbitPrimaryButton(i18n("运行"), {
                            panelOpen = false
                            startRun()
                        }, enabled = errors.isEmpty())
                    }
                    EditorChip(i18n("全屏"), false) {
                        AudioHub.play("click")
                        panelOpen = false
                        fullscreen = true
                    }
                }
            }

            if (notice != null) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 62.dp, start = 40.dp, end = 40.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = OrbitPalette.Card.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, OrbitPalette.Hairline),
                ) {
                    Text(
                        notice ?: "",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = OrbitPalette.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!running) {
                Row(
                    Modifier.align(Alignment.BottomStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorChip(i18n("选择"), tool == EditorTool.SELECT) { AudioHub.play("click"); tool = EditorTool.SELECT }
                        EditorChip(i18n("加恒星"), tool == EditorTool.ADD_STAR) { AudioHub.play("click"); tool = EditorTool.ADD_STAR }
                        EditorChip(i18n("加行星"), tool == EditorTool.ADD_PLANET) { AudioHub.play("click"); tool = EditorTool.ADD_PLANET }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorChip(i18n("网格"), gridVisible) { AudioHub.play("click"); gridVisible = !gridVisible }
                        EditorChip(i18n("吸附"), snapEnabled) { AudioHub.play("click"); snapEnabled = !snapEnabled }
                        EditorChip(i18n("适配"), false) { fieldView?.resetCamera() }
                    }
                }

                Row(
                    Modifier.align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(end = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorChip(i18n("属性"), panelOpen) { panelOpen = true }
                    EditorChip(i18n("我的场景"), false) {
                        AudioHub.play("click")
                        libraryFromMenu = false
                        showLibrary = true
                    }
                    EditorChip(i18n("复制码"), false) { copyShareCode() }
                    EditorChip(i18n("导入码"), false) { AudioHub.play("click"); showImport = true; importError = null }
                }
            } else {
                Row(
                    Modifier.align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(end = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorChip(i18n("天体"), panelOpen) { panelOpen = true }
                }
            }
        }

        if (fullscreen) {
            Row(
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditorChip(i18n("退出全屏"), false) {
                    AudioHub.play("click")
                    fullscreen = false
                }
            }
        }

        if (panelOpen && !fullscreen) {
            Surface(
                modifier = Modifier.align(Alignment.CenterEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 64.dp, end = 10.dp, bottom = 10.dp)
                    .width(330.dp)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = OrbitPalette.Card.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, OrbitPalette.Hairline),
                shadowElevation = 2.dp,
            ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (running) i18n("天体") else i18n("属性"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                        Spacer(Modifier.weight(1f))
                        EditorChip(i18n("收起"), false) { panelOpen = false }
                    }
                    Spacer(Modifier.height(4.dp))
                        if (!running) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                EditorChip(i18n("选择"), tool == EditorTool.SELECT) { AudioHub.play("click"); tool = EditorTool.SELECT }
                                EditorChip(i18n("加恒星"), tool == EditorTool.ADD_STAR) { AudioHub.play("click"); tool = EditorTool.ADD_STAR }
                                EditorChip(i18n("加行星"), tool == EditorTool.ADD_PLANET) { AudioHub.play("click"); tool = EditorTool.ADD_PLANET }
                                Spacer(Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                EditorChip(i18n("撤销"), false, undo.isNotEmpty()) {
                                    if (undo.isNotEmpty()) {
                                        AudioHub.play("click")
                                        redo.add(scenario.deepCopy())
                                        val snap = undo.removeAt(undo.lastIndex)
                                        scenario = snap.deepCopy()
                                        fieldView?.setModel(null, scenario)
                                        fieldView?.clearSelection()
                                        selected = EditorSelection()
                                        version++; dirty = true
                                    }
                                }
                                EditorChip(i18n("重做"), false, redo.isNotEmpty()) {
                                    if (redo.isNotEmpty()) {
                                        AudioHub.play("click")
                                        undo.add(scenario.deepCopy())
                                        val snap = redo.removeAt(redo.lastIndex)
                                        scenario = snap.deepCopy()
                                        fieldView?.setModel(null, scenario)
                                        fieldView?.clearSelection()
                                        selected = EditorSelection()
                                        version++; dirty = true
                                    }
                                }
                                EditorChip(i18n("我的场景"), false) {
                                    AudioHub.play("click")
                                    libraryFromMenu = false
                                    showLibrary = true
                                }
                                EditorChip(i18n("复制码"), false) { copyShareCode() }
                                EditorChip(i18n("导入码"), false) { AudioHub.play("click"); showImport = true; importError = null }
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i18n("网格"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                Switch(checked = gridVisible, onCheckedChange = { gridVisible = it }, colors = editorSwitchColors(), modifier = Modifier.height(28.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(i18n("吸附"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                Switch(checked = snapEnabled, onCheckedChange = { snapEnabled = it }, colors = editorSwitchColors(), modifier = Modifier.height(28.dp))
                                Spacer(Modifier.weight(1f))
                                EditorChip(i18n("适配"), false) { fieldView?.resetCamera() }
                            }
                            if (errors.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = OrbitPalette.Rose.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, OrbitPalette.Rose.copy(alpha = 0.30f)),
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                ) {
                                    Text(errors.joinToString("；"), modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Danger)
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i18n("跟随选中"), style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (followSelected) i18n("相机正在跟踪") else i18n("开启后相机会跟随选中的天体"),
                                    style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(checked = followSelected, onCheckedChange = { followSelected = it; AudioHub.play("click") }, colors = editorSwitchColors(), modifier = Modifier.height(28.dp))
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(i18n("恒星互引"), style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (scenario.starStarGravity) i18n("恒星会互相吸引并相撞消失") else i18n("恒星只按初速度移动，相撞消失"),
                                style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted,
                                modifier = Modifier.weight(1f), maxLines = 2,
                            )
                            Switch(
                                checked = scenario.starStarGravity,
                                onCheckedChange = {
                                    AudioHub.play("click")
                                    pushUndo()
                                    scenario.starStarGravity = it
                                    if (running) runView?.setStarStarGravity(it)
                                    version++; dirty = true
                                },
                                colors = editorSwitchColors(), modifier = Modifier.height(28.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        EditorSection(i18n("天体列表"))
                        if (bodies.isEmpty()) {
                            Text(if (running) i18n("当前没有天体") else i18n("还没有天体，使用上方按钮添加。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                        } else {
                            bodies.forEachIndexed { index, body ->
                                val sel = selected.kind == body.kind && selected.id == body.id
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 1.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) OrbitPalette.PaperShade else Color.Transparent, RoundedCornerShape(10.dp))
                                        .clickable { AudioHub.play("click"); selectBody(body.kind, body.id) }
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(10.dp)
                                            .background(if (body.kind == BodyKind.STAR) OrbitPalette.Ink else OrbitPalette.PlanetColors[body.colorIndex % OrbitPalette.PlanetColors.size], CircleShape),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (body.kind == BodyKind.STAR) i18n("恒星 %s", "Star %s", bodies.take(index).count { it.kind == BodyKind.STAR } + 1) else i18n("行星 %s", "Planet %s", bodies.take(index).count { it.kind == BodyKind.PLANET } + 1),
                                            style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Ink, maxLines = 1,
                                        )
                                        Text(
                                            "r ${String.format(Locale.US, "%.1f", body.radius)}",
                                            style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted,
                                        )
                                    }
                                    TextButton(onClick = { AudioHub.play("click"); deleteBody(body.kind, body.id) }) {
                                        Text(i18n("删除"), color = OrbitPalette.Rose, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (!running) {
                            Spacer(Modifier.height(6.dp))
                            if (selectedStar == null && selectedPlanet == null) {
                                Text(i18n("点击画布或列表选择恒星/行星，设置初速度与大小。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                            } else if (selectedStar != null) {
                                EditorSection(i18n("选中的恒星"))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(i18n("恒星 %s", "Star %s", scenario.stars.indexOf(selectedStar) + 1), style = MaterialTheme.typography.titleSmall)
                                    Spacer(Modifier.weight(1f))
                                    Text(i18n("推导质量 %s", "Derived mass %s", String.format(Locale.US, "%.2f", starMass(selectedStar.radius, scenario.starMassScale, scenario.starMassExponent))), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                }
                                OrbitNumberField(
                                    i18n("半径（直接输入）"), selectedStar.radius,
                                    onValueChange = { selectedStar.radius = it.coerceIn(0.1, 500.0); version++; dirty = true },
                                    onFocusStarted = { pushUndo() },
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OrbitNumberField("X", selectedStar.x, modifier = Modifier.weight(1f), onValueChange = { selectedStar.x = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                    OrbitNumberField("Y", selectedStar.y, modifier = Modifier.weight(1f), onValueChange = { selectedStar.y = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OrbitNumberField(i18n("初速度 VX"), selectedStar.vx, modifier = Modifier.weight(1f), onValueChange = { selectedStar.vx = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                    OrbitNumberField(i18n("初速度 VY"), selectedStar.vy, modifier = Modifier.weight(1f), onValueChange = { selectedStar.vy = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                }
                                Text(i18n("速度方向：X 向右为正、Y 向下为正。也可以拖画布上的速度手柄。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                TextButton(onClick = { AudioHub.play("click"); deleteBody(BodyKind.STAR, selectedStar.id) }) { Text(i18n("删除恒星"), color = OrbitPalette.Rose) }
                            } else if (selectedPlanet != null) {
                                EditorSection(i18n("选中的行星"))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(11.dp).background(OrbitPalette.PlanetColors[selectedPlanet.colorIndex % OrbitPalette.PlanetColors.size], CircleShape))
                                    Spacer(Modifier.width(7.dp))
                                    Text(i18n("行星 %s", "Planet %s", scenario.planets.indexOf(selectedPlanet) + 1), style = MaterialTheme.typography.titleSmall)
                                }
                                OrbitNumberField(
                                    i18n("半径（直接输入）"), selectedPlanet.radius,
                                    onValueChange = { selectedPlanet.radius = it.coerceIn(0.5, 80.0); version++; dirty = true },
                                    onFocusStarted = { pushUndo() },
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OrbitNumberField("X", selectedPlanet.x, modifier = Modifier.weight(1f), onValueChange = { selectedPlanet.x = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                    OrbitNumberField("Y", selectedPlanet.y, modifier = Modifier.weight(1f), onValueChange = { selectedPlanet.y = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OrbitNumberField(i18n("初速度 VX"), selectedPlanet.vx, modifier = Modifier.weight(1f), onValueChange = { selectedPlanet.vx = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                    OrbitNumberField(i18n("初速度 VY"), selectedPlanet.vy, modifier = Modifier.weight(1f), onValueChange = { selectedPlanet.vy = it; version++; dirty = true }, onFocusStarted = { pushUndo() })
                                }
                                Text(i18n("行星之间不相撞、不互引；行星撞恒星会消失。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                TextButton(onClick = { AudioHub.play("click"); deleteBody(BodyKind.PLANET, selectedPlanet.id) }) { Text(i18n("删除行星"), color = OrbitPalette.Rose) }
                            }
                            Spacer(Modifier.height(6.dp))
                            EditorSection(i18n("场景参数"))
                            OrbitTextField(
                                i18n("场景名"), scenario.name,
                                onValueChange = { if (it.length <= 60) { scenario.name = it; version++; dirty = true } },
                                onFocusStarted = { pushUndo() },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OrbitNumberField(i18n("引力常数"), scenario.gravity, modifier = Modifier.weight(1f), onValueChange = { scenario.gravity = it.coerceAtLeast(0.0); version++; dirty = true }, onFocusStarted = { pushUndo() })
                                OrbitNumberField(i18n("恒星质量系数"), scenario.starMassScale, modifier = Modifier.weight(1f), onValueChange = { scenario.starMassScale = it.coerceAtLeast(0.001); version++; dirty = true }, onFocusStarted = { pushUndo() })
                            }
                            OrbitNumberField(i18n("恒星质量指数"), scenario.starMassExponent, onValueChange = { scenario.starMassExponent = it.coerceIn(0.1, 6.0); version++; dirty = true }, onFocusStarted = { pushUndo() })
                        } else {
                            Spacer(Modifier.height(6.dp))
                            Text(i18n("运行中只能在右侧选中/删除天体、切换恒星互引；位置与速度编辑请先“停止并编辑”。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
    }

    DisposableEffect(lifecycleOwner, running) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (running) { paused = true; runView?.setPaused(true) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (pendingReplace != null) {
        AlertDialog(
            onDismissRequest = { pendingReplace = null },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("载入并替换当前场景？"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("当前场景有未保存修改。继续会放弃这些修改并载入新场景。"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    val repl = pendingReplace
                    pendingReplace = null
                    if (repl != null) loadModel(repl)
                }) { Text(i18n("放弃并载入"), color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { pendingReplace = null }) { Text(i18n("取消")) } },
        )
    }
    if (showBackConfirm) {
        AlertDialog(
            onDismissRequest = { showBackConfirm = false },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("有未保存的修改"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("离开前要保存到“我的场景”吗？"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                Row {
                    TextButton(onClick = { showBackConfirm = false; onBack() }) { Text(i18n("放弃并返回"), color = OrbitPalette.Rose) }
                    TextButton(enabled = errors.isEmpty(), onClick = {
                        if (saveCurrent(showMessage = false)) { showBackConfirm = false; onBack() }
                    }) { Text(i18n("保存并返回")) }
                }
            },
            dismissButton = { TextButton(onClick = { showBackConfirm = false }) { Text(i18n("继续编辑")) } },
        )
    }
    if (showLibrary) {
        AlertDialog(
            onDismissRequest = { closeLibrary() },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("我的场景"), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 270.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorChip(i18n("新建空白"), false) { AudioHub.play("click"); requestReplace(store.newScenario()) }
                        EditorChip(i18n("导入特征码"), false) { AudioHub.play("click"); libraryFromMenu = false; showLibrary = false; showImport = true; importError = null }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (store.scenarios.isEmpty()) {
                        Text(i18n("还没有保存的场景。保存后，会出现在这里。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    } else {
                        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                            store.scenarios.forEach { sc ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                            .clickable { AudioHub.play("click"); requestReplace(sc.deepCopy()) }
                                            .padding(horizontal = 6.dp, vertical = 5.dp),
                                    ) {
                                        Text(sc.name, style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(i18n("%s 恒星 · %s 行星", "%s stars · %s planets", sc.stars.size, sc.planets.size), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                    }
                                    TextButton(onClick = { AudioHub.play("click"); requestReplace(sc.deepCopy()) }) { Text(i18n("载入"), style = MaterialTheme.typography.labelSmall) }
                                    TextButton(onClick = { AudioHub.play("click"); pendingDelete = sc.id }) { Text(i18n("删除"), color = OrbitPalette.Rose, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { closeLibrary() }) { Text(i18n("关闭")) } },
        )
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("导入场景特征码"), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    Text(i18n("粘贴 SC1.… 特征码，解析后会载入编辑器。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText, onValueChange = { importText = it; importError = null },
                        label = { Text(i18n("SC1. 特征码")) }, singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 120.dp),
                        textStyle = MaterialTheme.typography.bodySmall,
                    )
                    importError?.let { Text(it, color = OrbitPalette.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                        if (pasted.isNotBlank()) { importText = pasted; importError = null }
                    }) { Text(i18n("从剪贴板粘贴")) }
                    TextButton(onClick = { parseImport() }) { Text(i18n("解析导入")) }
                }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text(i18n("取消")) } },
        )
    }
    if (pendingDelete != null) {
        val id = pendingDelete!!
        val name = store.scenarios.firstOrNull { it.id == id }?.name ?: i18n("该场景")
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("删除“%s”？", "Delete “%s”?", name), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("删除前会自动备份全部数据，可在开发模式的备份中找回。"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteScenario(id)
                    pendingDelete = null
                    notice = i18n("已删除场景"); noticeSeq++
                }) { Text(i18n("删除"), color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(i18n("取消")) } },
        )
    }
}

private val CREATOR_TIME_SCALES = doubleArrayOf(0.25, 0.5, 1.0, 2.0, 5.0, 10.0)

private fun nextTimeScale(current: Double): Double {
    val index = CREATOR_TIME_SCALES.indexOfFirst { kotlin.math.abs(it - current) < 1e-6 }
    return CREATOR_TIME_SCALES[(index + 1).mod(CREATOR_TIME_SCALES.size)]
}

private fun formatSpeed(value: Double): String =
    if (value == value.toLong().toDouble()) "${value.toLong()}×" else "$value×"
