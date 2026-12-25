package com.shuangxingguidao.game.ui

import com.shuangxingguidao.game.core.i18n

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.BuiltinLevels
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.LevelHints
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.data.HintOrbitStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.hypot

/**
 * Complete play surface for official levels and editor playtests. It has no failure state;
 * the only terminal result is "all planets stable for 5 seconds".
 */
@Composable
fun GamePlay(
    level: LevelDef,
    store: OrbitStore,
    applyProgress: Boolean,
    customPlaytest: Boolean,
    exitLabel: String = i18n("退出关卡"),
    onExit: () -> Unit,
    onNext: ((String) -> Unit)? = null,
    savedRun: EndlessSave? = null,
) {
    var attempt by remember(level.id) { mutableIntStateOf(0) }
    val activeSave = if (attempt == 0) savedRun else null
    val effectiveDev = remember(store.devConfig, store.profile.settings.reduceMotion) {
        store.devConfig.copy(reduceMotion = store.devConfig.reduceMotion || store.profile.settings.reduceMotion)
    }
    key(level.id, attempt) {
        GameAttempt(
            level = level,
            store = store,
            applyProgress = applyProgress,
            customPlaytest = customPlaytest,
            exitLabel = exitLabel,
            dev = effectiveDev,
            onExit = onExit,
            onNext = onNext,
            onRetry = { attempt++ },
            savedRun = activeSave,
        )
    }
}

@Composable
private fun GameAttempt(
    level: LevelDef,
    store: OrbitStore,
    applyProgress: Boolean,
    customPlaytest: Boolean,
    exitLabel: String,
    dev: com.shuangxingguidao.game.core.DevConfig,
    onExit: () -> Unit,
    onNext: ((String) -> Unit)?,
    onRetry: () -> Unit,
    savedRun: EndlessSave? = null,
) {
    val stabilitySeconds = (store.devConfig.stableSecondsOverride ?: level.stableSeconds).coerceAtLeast(0.5)
    val initialUi = if (savedRun == null) {
        GameUiState(
            hand = level.planetCount, alive = 0, total = level.planetCount,
            ready = false, stableTime = 0.0, stableSeconds = stabilitySeconds,
            won = false, recoverCount = 0, elapsedTime = 0.0,
        )
    } else {
        GameUiState(
            hand = savedRun.hand,
            alive = savedRun.planets.size,
            total = level.planetCount,
            ready = savedRun.ready != null,
            stableTime = savedRun.stableTime,
            stableSeconds = stabilitySeconds,
            won = true,
            endless = true,
            longestStableTime = maxOf(savedRun.longestStableSeconds, savedRun.stableTime),
            recoverCount = savedRun.recoverCount,
            elapsedTime = savedRun.elapsedTime,
        )
    }
    var state by remember {
        mutableStateOf(initialUi)
    }
    var fieldView by remember { mutableStateOf<GameFieldView?>(null) }
    var paused by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(false) }
    var continuing by remember { mutableStateOf(savedRun != null) }
    var wonTime by remember { mutableStateOf(0.0) }
    var wonRecovers by remember { mutableStateOf(0) }
    var showHintDialog by remember { mutableStateOf(false) }
    var advisoryVisible by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var hintSeq by remember { mutableIntStateOf(0) }
    var tutorialVisible by remember { mutableStateOf(savedRun == null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(hintSeq) {
        if (hint != null) {
            delay(2200)
            hint = null
        }
    }
    LaunchedEffect(Unit) {
        delay(6500)
        tutorialVisible = false
    }
    LaunchedEffect(state.ready, state.alive) {
        if (state.alive > 0 || state.ready) tutorialVisible = false
    }
    LaunchedEffect(continuing) {
        if (!continuing) return@LaunchedEffect
        while (isActive) {
            delay(1000)
            if (level.builtIn) {
                if (savedRun != null) {
                    store.recordLoadedEndlessLongest(level.id, savedRun.id, state.longestStableTime)
                } else {
                    store.recordLongestStable(level.id, state.longestStableTime)
                }
            }
        }
    }
    LaunchedEffect(continuing, state.hand) {
        if (continuing && state.hand > 0 && level.builtIn) {
            // A recycled planet ends the current stable streak; save the max before the
            // next periodic tick could fire.
            if (savedRun != null) {
                store.recordLoadedEndlessLongest(level.id, savedRun.id, state.longestStableTime)
            } else {
                store.recordLongestStable(level.id, state.longestStableTime)
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (!won) paused = true
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isOfficial = applyProgress && BuiltinLevels.levels.any { it.id == level.id }
    val builtInIndex = BuiltinLevels.levels.indexOfFirst { it.id == level.id }
    val nextLevel = if (builtInIndex >= 0) BuiltinLevels.levels.getOrNull(builtInIndex + 1) else null
    val hintIsPreview = store.profile.settings.hintOrbitStyle == HintOrbitStyle.PREVIEW
    val levelHint = if (isOfficial) {
        if (hintIsPreview) LevelHints.previewForLevel(level.id) else LevelHints.forLevel(level.id)
    } else null
    val title = when {
        customPlaytest -> i18n("试玩 · %s", "Playtest · %s", level.name)
        builtInIndex >= 0 -> i18n("第 %s 关 · %s", "Level %s · %s", builtInIndex + 1, level.name)
        else -> level.name
    }

    BackHandler(enabled = true) {
        when {
            showHintDialog -> showHintDialog = false
            won -> onExit()
            advisoryVisible -> {
                advisoryVisible = false
                fieldView?.setHintVisible(false)
            }
            paused -> paused = false
            else -> paused = true
        }
    }

    Box(Modifier.fillMaxSize().background(OrbitPalette.Paper)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GameFieldView(
                    context = ctx,
                    level = level,
                    dev = dev,
                    onUiState = { state = it },
                    onWin = { time, recoveries ->
                        wonTime = time
                        wonRecovers = recoveries
                        won = true
                        if (applyProgress) store.markCompleted(level, time)
                    },
                    onSound = { AudioHub.play(it) },
                    onHint = { hint = it; hintSeq++ },
                    hint = levelHint,
                    gravityFieldsVisible = store.profile.settings.showGravityFields,
                    hintPreviewMode = hintIsPreview,
                    trailSeconds = store.profile.settings.trailSeconds,
                    restore = savedRun,
                ).also { fieldView = it }
            },
            update = { view ->
                view.setExternallyPaused(paused || won || showHintDialog)
            },
        )

        // Top HUD.
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SoftIconButton(Icons.Filled.Pause, i18n("暂停"), { if (!won) paused = true })
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = OrbitPalette.Ink, maxLines = 1)
                Text(
            if (state.ready) i18n("放置中 · 世界暂停") else i18n("点击放置 · 摇杆反向发射"),
                    style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 1,
                )
            }
            if (continuing) {
                EndlessIndicator(
                    stableTime = state.stableTime,
                    longest = maxOf(state.longestStableTime, store.profile.longestStableTimes[level.id] ?: 0.0),
                )
                Spacer(Modifier.width(8.dp))
            } else if (state.hand == 0 && !state.ready) {
                StabilityIndicator(state.stableTime, stabilitySeconds)
                Spacer(Modifier.width(8.dp))
            }
            if (isOfficial && state.charging) {
                HudPill(i18n("初速 %.0f", "Speed %.0f", state.preparedSpeed))
                Spacer(Modifier.width(8.dp))
            }
            HudPill(i18n("手中 %s", "Hand %s", state.hand))
            Spacer(Modifier.width(8.dp))
            HudPill(i18n("场上 %s/%s", "Field %s/%s", state.alive, state.total))
            Spacer(Modifier.width(8.dp))
            SoftIconButton(Icons.Filled.Refresh, i18n("复位视角"), { fieldView?.resetCamera() })
        }

        // The dynamic hint sits just above the bottom edge, clear of the joystick.
        Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val live = hint
            val dynamicText = when {
                live != null -> live
                won -> null
                state.ready -> i18n("已暂停 · 拖动左下摇杆反向蓄力，松手发射")
                continuing && state.hand == 0 && !state.ready ->
                    i18n("无尽模式 · 连续稳定 %.1f 秒 · 最长 %.1f 秒", "Endless · stable %.1f s · best %.1f s", state.stableTime, maxOf(state.longestStableTime, store.profile.longestStableTimes[level.id] ?: 0.0))
                state.hand == 0 && !state.ready -> i18n("稳定计时 %.1f / %.1f 秒", "Stable %.1f / %.1f s", state.stableTime, stabilitySeconds)
                state.hand > 0 -> i18n("点击地图放置行星")
                else -> null
            }
            if (dynamicText != null) {
                HintChip(dynamicText)
            }
            if (tutorialVisible && !state.ready && state.alive == 0) {
                Spacer(Modifier.height(8.dp))
                TutorialHint()
            }
        }

        if (levelHint != null || continuing) {
            Row(
                Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 16.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (continuing) {
                    HudActionPill(i18n("保存")) {
                        AudioHub.play("click")
                        val snapshot = fieldView?.snapshotEndless()
                        if (snapshot != null) {
                            store.saveEndlessRun(level, snapshot)
                            hint = i18n("已保存 · 连续稳定 %.1f 秒", "Saved · stable %.1f s", snapshot.longestStableSeconds)
                            hintSeq++
                        }
                    }
                }
                if (levelHint != null) {
                    HudActionPill(if (advisoryVisible) i18n("隐藏提示") else i18n("提示")) {
                        AudioHub.play("click")
                        if (advisoryVisible) {
                            advisoryVisible = false
                            fieldView?.setHintVisible(false)
                        } else {
                            showHintDialog = true
                        }
                    }
                }
            }
        }

        if (showHintDialog && levelHint != null) {
            AlertDialog(
                onDismissRequest = { showHintDialog = false },
                containerColor = OrbitPalette.Card,
                title = {
                    Text(
                        if (hintIsPreview) i18n("查看本关预览提示？") else i18n("查看本关参考轨道？"),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                text = {
                    val referenceSpeed = String.format(Locale.US, "%.0f", hypot(levelHint.vx, levelHint.vy))
                    Text(
                        if (hintIsPreview) {
                            i18n("会显示一颗参考行星的虚影，以及原来那段短预览轨迹（参考初速约 %s）。这是旧版五秒快速通关参考，不会自动发射或改变进度。提示轨道样式可在设置中切换为圆周轨道或预览轨迹。", "Shows a ghost of a reference planet and the original short preview trajectory (reference initial speed about %s). This is a legacy five-second quick-clear reference; it will not launch automatically or change progress. The hint orbit style can be switched between circular orbit and preview trajectory in Settings.", referenceSpeed)
                        } else {
                            i18n("会显示一颗参考行星的虚影，以及一条%s的参考轨道（参考初速约 %s）；已按实际物理验证连续稳定运行约 %s 秒。每颗行星都可以重复使用这条轨道，不会自动发射或改变进度。提示轨道样式可在设置中切换为圆周轨道或预览轨迹。", "Shows a ghost of a reference planet and a reference orbit: %s (reference initial speed about %s); verified against real physics to run stably for about %s seconds. Every planet can reuse this orbit; it will not launch automatically or change progress. The hint orbit style can be switched between circular orbit and preview trajectory in Settings.", i18n(levelHint.orbitLabel), referenceSpeed, levelHint.verifiedSeconds.toInt())
                        },
                        style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        AudioHub.play("click")
                        showHintDialog = false
                        advisoryVisible = true
                        fieldView?.setHintVisible(true)
                    }) { Text(i18n("显示提示")) }
                },
                dismissButton = { TextButton(onClick = { showHintDialog = false }) { Text(i18n("取消")) } },
            )
        }

        if (paused && !won) {
            Scrim()
            PauseOverlay(
                onResume = { paused = false },
                onRetry = { AudioHub.play("click"); paused = false; onRetry() },
                onExit = { AudioHub.play("click"); onExit() },
                exitLabel = exitLabel,
            )
        }
        if (won) {
            Scrim()
            WinOverlay(
                level = level,
                time = wonTime,
                recoveries = wonRecovers,
                total = level.planetCount,
                stabilitySeconds = stabilitySeconds,
                isOfficial = isOfficial,
                customPlaytest = customPlaytest,
                allLevelsDone = isOfficial && builtInIndex == BuiltinLevels.levels.lastIndex,
                nextLevelName = nextLevel?.name,
                onNext = { nextLevel?.let { n -> AudioHub.play("click"); onNext?.invoke(n.id) } },
                onContinue = if (isOfficial) {
                    {
                        if (fieldView?.continueAfterWin() == true) {
                            AudioHub.play("click")
                            won = false
                            continuing = true
                            paused = false
                        }
                    }
                } else null,
                onRetry = { AudioHub.play("click"); onRetry() },
                onExit = { AudioHub.play("click"); onExit() },
                exitLabel = exitLabel,
            )
        }
    }
}

@Composable
private fun HudPill(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OrbitPalette.Card.copy(alpha = 0.90f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 1.dp,
    ) {
        Text(
            text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Ink,
        )
    }
}

@Composable
private fun HudActionPill(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = OrbitPalette.Card.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.HairlineStrong),
        shadowElevation = 2.dp,
    ) {
        Text(
            text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Ink, fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun EndlessIndicator(stableTime: Double, longest: Double) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = OrbitPalette.Card.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 1.dp,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(i18n("无尽"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Amber, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(7.dp))
            Column {
                Text(i18n("连续稳定 %.1fs", "Stable %.1fs", stableTime), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Ink)
                Text(i18n("最长 %.1fs", "Best %.1fs", longest), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
            }
        }
    }
}

@Composable
private fun HintChip(text: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = OrbitPalette.Card.copy(alpha = 0.93f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 2.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelMedium,
            color = OrbitPalette.Ink,
        )
    }
}

@Composable
private fun TutorialHint() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OrbitPalette.Card.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
    ) {
        Text(
            i18n("先点地图放置行星，再拖左下摇杆的反方向蓄力"),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = OrbitPalette.Ink,
        )
    }
}

@Composable
private fun StabilityIndicator(stableTime: Double, stableSeconds: Double) {
    val fraction = (stableTime / stableSeconds).coerceIn(0.0, 1.0)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = OrbitPalette.Card.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 1.dp,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(32.dp)) {
                val stroke = 3.dp.toPx()
                drawArc(
                    color = OrbitPalette.Hairline,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                )
                drawArc(
                    color = OrbitPalette.Amber,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction.toFloat(),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                )
            }
            Spacer(Modifier.width(5.dp))
            Column {
                Text(i18n("稳定"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                Text(
                    "${String.format(Locale.US, "%.1f", stableTime)}/${String.format(Locale.US, "%.1f", stableSeconds)}s",
                    style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Ink, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun Scrim() {
    Box(
        Modifier.fillMaxSize().background(Color(0x5A17140F))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
    )
}

@Composable
private fun PauseOverlay(
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    exitLabel: String,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PaperPanel(Modifier.width(390.dp), padding = 24) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(i18n("已暂停"), style = MaterialTheme.typography.headlineLarge, color = OrbitPalette.Ink)
                Spacer(Modifier.height(4.dp))
                Text(i18n("放置和蓄力时，系统会自动暂停。"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                Spacer(Modifier.height(16.dp))
                OrbitPrimaryButton(i18n("继续"), onResume, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OrbitOutlinedButton(i18n("重新开始本关"), onRetry, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OrbitOutlinedButton(exitLabel, onExit, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WinOverlay(
    level: LevelDef,
    time: Double,
    recoveries: Int,
    total: Int,
    stabilitySeconds: Double,
    isOfficial: Boolean,
    customPlaytest: Boolean,
    allLevelsDone: Boolean,
    nextLevelName: String?,
    onNext: () -> Unit,
    onContinue: (() -> Unit)?,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    exitLabel: String,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PaperPanel(Modifier.width(480.dp), padding = 24) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (customPlaytest) i18n("试玩完成") else if (allLevelsDone) i18n("全部星图完成") else i18n("轨道稳定"),
                    style = MaterialTheme.typography.headlineLarge,
                    color = OrbitPalette.Ink,
                )
                Spacer(Modifier.height(4.dp))
                Text(level.name, style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Muted)
                Spacer(Modifier.height(10.dp))
                Text(
                    i18n("所有 %s 颗行星连续稳定 %.1f 秒", "All %s planets stable for %.1f s", total, stabilitySeconds),
                    style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WinStat(i18n("用时"), String.format(Locale.US, "%.1f s", time))
                    WinStat(i18n("回收", "Recycled"), i18n("%s 次", "%s times", recoveries))
                    WinStat(i18n("行星", "Planets"), i18n("%s 颗", "%s", total))
                }
                Spacer(Modifier.height(18.dp))
                if (customPlaytest) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OrbitOutlinedButton(i18n("返回编辑器"), onExit)
                        OrbitPrimaryButton(i18n("再试一次"), onRetry)
                    }
                } else if (onContinue != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OrbitPrimaryButton(i18n("继续游玩"), onContinue)
                        if (nextLevelName != null) {
                            OrbitOutlinedButton(i18n("下一关 · %s", "Next · %s", nextLevelName), onNext)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OrbitOutlinedButton(exitLabel, onExit)
                        OrbitOutlinedButton(i18n("再玩一次"), onRetry)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OrbitOutlinedButton(exitLabel, onExit)
                        if (!isOfficial) OrbitPrimaryButton(i18n("返回"), onExit)
                        OrbitOutlinedButton(i18n("再玩一次"), onRetry)
                    }
                }
                if (isOfficial && nextLevelName == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(i18n("冒险十关已全部稳定。"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Amber)
                }
            }
        }
    }
}

@Composable
private fun WinStat(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OrbitPalette.PaperShade,
        border = androidx.compose.foundation.BorderStroke(1.dp, OrbitPalette.Hairline),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
            Text(value, style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
        }
    }
}
