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
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.Validation
import com.shuangxingguidao.game.core.newId
import com.shuangxingguidao.game.core.starMass
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.data.ShareCodec
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LevelEditorScreen(store: OrbitStore, onBack: () -> Unit, openLibraryInitially: Boolean = false) {
    val context = LocalContext.current
    val dev = store.devConfig
    val revision = store.revision
    var level by remember { mutableStateOf(store.newCustomLevel()) }
    var version by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(EditorSelection()) }
    var tool by remember { mutableStateOf(EditorTool.SELECT) }
    var gridVisible by remember { mutableStateOf(store.profile.settings.gridDefault) }
    var snapEnabled by remember { mutableStateOf(level.snapToGrid) }
    var dirty by remember { mutableStateOf(false) }
    val undo = remember { mutableStateListOf<LevelDef>() }
    val redo = remember { mutableStateListOf<LevelDef>() }
    var fieldView by remember { mutableStateOf<EditorFieldView?>(null) }
    var playing by remember { mutableStateOf(false) }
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
    var pendingReplace by remember { mutableStateOf<LevelDef?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val errors = remember(version, dev.maxStars, dev.maxPlanetsPerLevel) {
        Validation.validateLevel(level, dev.maxStars, dev.maxPlanetsPerLevel)
    }
    val levelIndex = store.builtInIndex(level.id)
    val selectedStar = level.stars.firstOrNull { selected.kind == BodyKind.STAR && it.id == selected.id }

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
        undo.add(level.deepCopy())
        if (undo.size > 60) undo.removeAt(0)
        redo.clear()
    }

    fun loadModel(newLevel: LevelDef, clearHistory: Boolean = true) {
        level = newLevel.deepCopy()
        if (clearHistory) { undo.clear(); redo.clear() }
        libraryFromMenu = false
        selected = EditorSelection()
        tool = EditorTool.SELECT
        snapEnabled = level.snapToGrid
        fieldView?.setModel(level)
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

    fun requestReplace(newLevel: LevelDef) {
        if (dirty) {
            showLibrary = false
            pendingReplace = newLevel
        } else {
            showLibrary = false
            loadModel(newLevel)
        }
    }

    fun saveCurrent(showMessage: Boolean = true): Boolean {
        val errs = store.saveCustomLevel(level)
        if (errs.isEmpty()) {
            dirty = false
            if (showMessage) {
                notice = i18n("已保存，可在 沙盒 › 我的关卡 找到")
                noticeSeq++
            }
            return true
        }
        notice = errs.joinToString("；")
        noticeSeq++
        return false
    }

    fun requestBack() {
        if (dirty) showBackConfirm = true else onBack()
    }

    fun deleteSelectedStar() {
        val star = selectedStar ?: return
        pushUndo()
        level.stars.remove(star)
        selected = EditorSelection()
        fieldView?.setModel(level)
        fieldView?.clearSelection()
        version++
        dirty = true
    }

    fun selectStar(id: Int) {
        tool = EditorTool.SELECT
        fieldView?.selectById(BodyKind.STAR, id, center = true) ?: run { selected = EditorSelection(BodyKind.STAR, id) }
    }

    fun copyShareCode() {
        try {
            val code = ShareCodec.encodeLevel(level)
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(i18n("引力关卡"), code))
            Toast.makeText(context, i18n("关卡特征码已复制（%s 字符）", "Level code copied (%s characters)", code.length), Toast.LENGTH_SHORT).show()
            AudioHub.play("click")
        } catch (e: Exception) {
            notice = i18n("复制失败：%s", "Copy failed: %s", e.message ?: "")
            noticeSeq++
        }
    }

    fun parseImport() {
        try {
            val decoded = ShareCodec.decodeLevel(importText)
            decoded.builtIn = false
            if (store.customLevels.any { it.id == decoded.id } || store.builtInIndex(decoded.id) >= 0) {
                decoded.id = newId("level")
            }
            val errs = Validation.validateLevel(decoded, dev.maxStars, dev.maxPlanetsPerLevel)
            if (errs.isNotEmpty()) {
                importError = errs.joinToString("；")
                return
            }
            showImport = false
            importError = null
            notice = i18n("特征码解析成功")
            noticeSeq++
            requestReplace(decoded)
        } catch (e: Exception) {
            importError = e.message ?: i18n("无法解析特征码")
        }
    }

    BackHandler(enabled = !playing) {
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
            dirty -> showBackConfirm = true
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize().background(OrbitPalette.Paper)) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    EditorFieldView(
                        context = ctx,
                        dev = dev,
                        isScenario = false,
                        level = level,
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
                    view.setModel(level)
                    view.gravityFieldsVisible = store.profile.settings.showGravityFields
                },
            )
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
                        Text(i18n("制作关卡"), style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink, maxLines = 1)
                        Text(
                            level.name + if (dirty) i18n(" · 未保存") else "",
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
                    OrbitOutlinedButton(i18n("保存"), { if (saveCurrent()) AudioHub.play("click") }, enabled = errors.isEmpty())
                    OrbitPrimaryButton(
                        i18n("试玩"),
                        {
                            if (errors.isEmpty()) {
                                AudioHub.play("click")
                                playing = true
                            } else {
                                notice = errors.firstOrNull() ?: i18n("请先修正参数")
                                noticeSeq++
                            }
                        },
                        enabled = errors.isEmpty(),
                    )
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

            Column(
                Modifier.align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditorChip(i18n("选择"), tool == EditorTool.SELECT) { AudioHub.play("click"); tool = EditorTool.SELECT }
                EditorChip(i18n("加恒星"), tool == EditorTool.ADD_STAR) { AudioHub.play("click"); tool = EditorTool.ADD_STAR }
                EditorChip(i18n("网格"), gridVisible) { AudioHub.play("click"); gridVisible = !gridVisible }
                EditorChip(i18n("吸附"), snapEnabled) { AudioHub.play("click"); snapEnabled = !snapEnabled }
                EditorChip(i18n("适配"), false) { fieldView?.resetCamera() }
            }

            Row(
                Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorChip(i18n("属性"), panelOpen) { panelOpen = true }
                EditorChip(i18n("我的关卡"), false) {
                    AudioHub.play("click")
                    libraryFromMenu = false
                    showLibrary = true
                }
                EditorChip(i18n("复制"), false) { copyShareCode() }
                EditorChip(i18n("导入"), false) { AudioHub.play("click"); showImport = true; importError = null }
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
                        Text(i18n("属性"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                        Spacer(Modifier.weight(1f))
                        EditorChip(i18n("收起"), false) { panelOpen = false }
                    }
                    Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            EditorChip(i18n("选择"), tool == EditorTool.SELECT) {
                                AudioHub.play("click"); tool = EditorTool.SELECT
                            }
                            EditorChip(i18n("加恒星"), tool == EditorTool.ADD_STAR) {
                                AudioHub.play("click"); tool = EditorTool.ADD_STAR
                            }
                            Spacer(Modifier.weight(1f))
                            EditorChip(i18n("撤销"), false, undo.isNotEmpty()) {
                                if (undo.isNotEmpty()) {
                                    AudioHub.play("click")
                                    redo.add(level.deepCopy())
                                    val snap = undo.removeAt(undo.lastIndex)
                                    level = snap.deepCopy()
                                    fieldView?.setModel(level)
                                    fieldView?.clearSelection()
                                    selected = EditorSelection()
                                    snapEnabled = level.snapToGrid
                                    version++
                                    dirty = true
                                }
                            }
                            EditorChip(i18n("重做"), false, redo.isNotEmpty()) {
                                if (redo.isNotEmpty()) {
                                    AudioHub.play("click")
                                    undo.add(level.deepCopy())
                                    val snap = redo.removeAt(redo.lastIndex)
                                    level = snap.deepCopy()
                                    fieldView?.setModel(level)
                                    fieldView?.clearSelection()
                                    selected = EditorSelection()
                                    snapEnabled = level.snapToGrid
                                    version++
                                    dirty = true
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EditorChip(i18n("我的关卡"), false) {
                                AudioHub.play("click")
                                libraryFromMenu = false
                                showLibrary = true
                            }
                            EditorChip(i18n("复制特征码"), false) { copyShareCode() }
                            EditorChip(i18n("导入特征码"), false) { AudioHub.play("click"); showImport = true; importError = null }
                            Spacer(Modifier.weight(1f))
                            EditorChip(i18n("适配"), false) { fieldView?.resetCamera() }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(i18n("显示网格"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = gridVisible, onCheckedChange = { gridVisible = it },
                                colors = editorSwitchColors(),
                                modifier = Modifier.height(28.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(i18n("吸附网格"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = snapEnabled,
                                onCheckedChange = {
                                    pushUndo()
                                    level.snapToGrid = it
                                    snapEnabled = it
                                    version++; dirty = true
                                },
                                colors = editorSwitchColors(),
                                modifier = Modifier.height(28.dp),
                            )
                        }
                        if (errors.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OrbitPalette.Rose.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, OrbitPalette.Rose.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    errors.joinToString("；"),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Danger,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        EditorSection(i18n("选中的恒星"))
                        if (selectedStar == null) {
                            Text(i18n("点击画布上的恒星或从下方列表选择。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i18n("恒星 %s", "Star %s", level.stars.indexOf(selectedStar) + 1), style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.weight(1f))
                                Text(i18n("推导质量 %s", "Derived mass %s", String.format(Locale.US, "%.2f", starMass(selectedStar.radius, level.starMassScale, level.starMassExponent))), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                            }
                            OrbitNumberField(
                                i18n("半径（直接输入）"), selectedStar.radius,
                                onValueChange = {
                                    selectedStar.radius = it.coerceIn(0.1, 500.0)
                                    version++; dirty = true
                                },
                                onFocusStarted = { pushUndo() },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OrbitNumberField(
                                "X", selectedStar.x,
                                modifier = Modifier.weight(1f),
                                    onValueChange = { selectedStar.x = it; version++; dirty = true },
                                    onFocusStarted = { pushUndo() },
                                )
                                OrbitNumberField(
                                "Y", selectedStar.y,
                                modifier = Modifier.weight(1f),
                                    onValueChange = { selectedStar.y = it; version++; dirty = true },
                                    onFocusStarted = { pushUndo() },
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i18n("质量由半径自动推导，无需单独输入。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { AudioHub.play("click"); deleteSelectedStar() }) {
                                    Text(i18n("删除恒星"), color = OrbitPalette.Rose)
                                }
                            }
                        }
                        EditorSection(i18n("恒星列表"))
                        level.stars.forEachIndexed { index, star ->
                            val sel = selected.kind == BodyKind.STAR && selected.id == star.id
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) OrbitPalette.PaperShade else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { selectStar(star.id); AudioHub.play("click") }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(10.dp).background(OrbitPalette.Ink, CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text(i18n("恒星 %s", "Star %s", index + 1), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Ink)
                                Spacer(Modifier.weight(1f))
                                Text("r ${String.format(Locale.US, "%.1f", star.radius)}", style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        EditorSection(i18n("关卡参数"))
                        OrbitTextField(
                            i18n("关卡名"), level.name,
                            onValueChange = { if (it.length <= 60) { level.name = it; version++; dirty = true } },
                            onFocusStarted = { pushUndo() },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("地图宽"), level.mapW,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.mapW = it.coerceIn(200.0, Validation.MAX_MAP); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("地图高"), level.mapH,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.mapH = it.coerceIn(200.0, Validation.MAX_MAP); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("初始行星数"), level.planetCount.toDouble(),
                                modifier = Modifier.weight(1f), integer = true,
                                onValueChange = { level.planetCount = it.roundToInt().coerceIn(1, dev.maxPlanetsPerLevel); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("稳定秒数"), level.stableSeconds,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.stableSeconds = it.coerceIn(0.5, 30.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("引力常数"), level.gravity,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.gravity = it.coerceAtLeast(0.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("行星半径"), level.planetRadius,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.planetRadius = it.coerceIn(0.5, 80.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("恒星质量系数"), level.starMassScale,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.starMassScale = it.coerceAtLeast(0.001); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("质量指数"), level.starMassExponent,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.starMassExponent = it.coerceIn(0.1, 6.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("最小发射速度"), level.launchMin,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.launchMin = it.coerceAtLeast(0.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("最大发射速度"), level.launchMax,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.launchMax = it.coerceAtLeast(0.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrbitNumberField(
                                i18n("初始视野比例"), level.initialViewFraction,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.initialViewFraction = it.coerceIn(0.01, 1.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                            OrbitNumberField(
                                i18n("最大缩放倍数"), level.maxZoomMultiplier,
                                modifier = Modifier.weight(1f),
                                onValueChange = { level.maxZoomMultiplier = it.coerceIn(1.0, 12.0); version++; dirty = true },
                                onFocusStarted = { pushUndo() },
                            )
                        }
                        OrbitNumberField(
                            i18n("网格步长"), level.gridStep,
                            onValueChange = { level.gridStep = it.coerceIn(2.0, 2000.0); version++; dirty = true },
                            onFocusStarted = { pushUndo() },
                        )
                        Text(i18n("初始视野比例为 1/9 时，初始可见面积正好是地图总面积的九分之一。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        if (playing) {
            GamePlay(
                level = level,
                store = store,
                applyProgress = false,
                customPlaytest = true,
                exitLabel = i18n("返回编辑器"),
                onExit = { playing = false },
                onNext = null,
            )
        }
    }

    if (pendingReplace != null) {
        AlertDialog(
            onDismissRequest = { pendingReplace = null },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("载入并替换当前关卡？"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("当前编辑内容有未保存修改。继续会放弃这些修改并载入新关卡。"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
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
            text = { Text(i18n("离开前要保存到“我的关卡”吗？"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                Row {
                    TextButton(onClick = { showBackConfirm = false; onBack() }) { Text(i18n("放弃并返回"), color = OrbitPalette.Rose) }
                    TextButton(enabled = errors.isEmpty(), onClick = {
                        if (saveCurrent(showMessage = false)) {
                            showBackConfirm = false
                            onBack()
                        }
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
            title = { Text(i18n("我的关卡"), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 270.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditorChip(i18n("新建空白"), false) {
                            AudioHub.play("click")
                            requestReplace(store.newCustomLevel())
                        }
                        EditorChip(i18n("导入特征码"), false) {
                            AudioHub.play("click"); libraryFromMenu = false; showLibrary = false; showImport = true; importError = null
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (store.customLevels.isEmpty()) {
                        Text(i18n("还没有保存的关卡。保存当前关卡后，会出现在这里。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    } else {
                        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                            store.customLevels.forEach { lv ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                            .clickable { AudioHub.play("click"); requestReplace(lv.deepCopy()) }
                                            .padding(horizontal = 6.dp, vertical = 5.dp),
                                    ) {
                                        Text(lv.name, style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(i18n("%s 恒星 · %s 行星", "%s stars · %s planets", lv.stars.size, lv.planetCount), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                                    }
                                    TextButton(onClick = { AudioHub.play("click"); requestReplace(lv.deepCopy()) }) { Text(i18n("载入"), style = MaterialTheme.typography.labelSmall) }
                                    TextButton(onClick = { AudioHub.play("click"); pendingDelete = lv.id }) { Text(i18n("删除"), color = OrbitPalette.Rose, style = MaterialTheme.typography.labelSmall) }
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
            title = { Text(i18n("导入关卡特征码"), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    Text(i18n("把别人分享的 SX1.… 特征码粘贴到这里，解析后会载入编辑器。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText, onValueChange = { importText = it; importError = null },
                        label = { Text(i18n("SX1. 特征码")) }, singleLine = false,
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
        val name = store.customLevels.firstOrNull { it.id == id }?.name ?: i18n("该关卡")
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("删除“%s”？", "Delete “%s”?", name), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("删除前会自动备份全部数据，可在开发模式的备份中找回。"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteCustomLevel(id)
                    pendingDelete = null
                    notice = i18n("已删除关卡")
                    noticeSeq++
                }) { Text(i18n("删除"), color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(i18n("取消")) } },
        )
    }
}

@Composable
internal fun EditorSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = OrbitPalette.Ink,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
internal fun EditorChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) OrbitPalette.Ink else OrbitPalette.PaperShade,
        border = BorderStroke(1.dp, if (selected) OrbitPalette.Ink else OrbitPalette.Hairline),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) OrbitPalette.OnInk else if (enabled) OrbitPalette.Ink else OrbitPalette.Faint,
            maxLines = 1,
        )
    }
}

@Composable
internal fun editorSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = OrbitPalette.OnInk,
    checkedTrackColor = OrbitPalette.Ink,
    uncheckedThumbColor = OrbitPalette.Faint,
    uncheckedTrackColor = OrbitPalette.Hairline,
    uncheckedBorderColor = OrbitPalette.HairlineStrong,
)
