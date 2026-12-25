package com.shuangxingguidao.game.ui

import com.shuangxingguidao.game.core.i18n

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.BuiltinLevels
import com.shuangxingguidao.game.core.AppLanguage
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.core.L10n
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.data.AppSettings
import com.shuangxingguidao.game.data.HintOrbitStyle
import com.shuangxingguidao.game.data.OrbitStore
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun HomeScreen(
    store: OrbitStore,
    onAdventure: () -> Unit,
    onSandbox: () -> Unit,
    onSettings: () -> Unit,
    onInfo: () -> Unit,
    onDev: () -> Unit,
) {
    val revision = store.revision
    val settings = store.profile.settings
    val dev = store.devConfig
    val tap = remember { TitleTapTracker() }
    val completed = BuiltinLevels.levels.count { store.profile.completed.contains(it.id) }
    Box(Modifier.fillMaxSize()) {
        StarChartBackground(
            Modifier.fillMaxSize(),
            starDensity = (dev.backgroundStarDensity * 0.6).toInt().coerceAtLeast(0),
            animationsEnabled = !(settings.reduceMotion || dev.reduceMotion),
        )
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            AiryHeader(
                title = i18n("引力"),
                subtitle = "GRAVITY",
                onBack = null,
                modifier = Modifier.fillMaxWidth().weight(0.25f),
                titleSize = 46,
                titleModifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        val now = SystemClock.uptimeMillis()
                        if (now - tap.last > 1500L) tap.count = 0
                        tap.last = now
                        tap.count += 1
                        if (tap.count >= 15) {
                            tap.count = 0
                            onDev()
                        }
                    })
                },
                trailing = {
                    Row(
                        Modifier.padding(end = 22.dp, top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SoftIconButton(Icons.Outlined.Info, i18n("软件信息"), onInfo, size = 36)
                        SoftIconButton(Icons.Outlined.Settings, i18n("设置"), onSettings, size = 36)
                    }
                },
            )
            Column(
                Modifier.fillMaxWidth().weight(0.75f).padding(horizontal = 28.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    CompactModeButton(
                        title = i18n("冒险 / ADVENTURE"),
                        subtitle = if (completed > 0) i18n("已通关 %s / 10", "Cleared %s / 10", completed) else i18n("十关 · 顺序解锁", "10 levels · in order"),
                        accent = OrbitPalette.Amber,
                        onClick = onAdventure,
                    )
                    CompactModeButton(
                        title = i18n("沙盒 / SANDBOX"),
                        subtitle = i18n("关卡 %s · 场景 %s", "Levels %s · Scenes %s", store.customLevels.size, store.scenarios.size),
                        accent = OrbitPalette.Azure,
                        onClick = onSandbox,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiryHeader(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    titleSize: Int = 34,
    titleModifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.displaySmall.copy(fontSize = titleSize.sp, letterSpacing = 2.sp),
                color = OrbitPalette.Ink,
                maxLines = 1,
                modifier = titleModifier,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 1)
            }
        }
        if (onBack != null) {
            SoftIconButton(
                Icons.AutoMirrored.Filled.ArrowBack, i18n("返回"), onBack,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 10.dp),
                size = 36,
            )
        }
        Box(Modifier.align(Alignment.TopEnd)) { trailing() }
    }
}

@Composable
private fun CompactModeButton(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.width(220.dp).height(64.dp),
        shape = RoundedCornerShape(22.dp),
        color = OrbitPalette.Card.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, OrbitPalette.HairlineStrong.copy(alpha = 0.7f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).background(accent, CircleShape))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = OrbitPalette.Ink, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompactLevelTile(
    index: Int,
    level: LevelDef,
    unlocked: Boolean,
    completed: Boolean,
    bestSeconds: Double?,
    longestSeconds: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusText = when {
        completed -> i18n("已通关")
        unlocked -> i18n("未通关")
        else -> i18n("未解锁")
    }
    val statusColor = when {
        completed -> OrbitPalette.Sage
        unlocked -> OrbitPalette.Amber
        else -> OrbitPalette.Faint
    }
    Surface(
        onClick = onClick,
        modifier = modifier.height(82.dp).alpha(if (unlocked) 1f else 0.55f),
        shape = RoundedCornerShape(17.dp),
        color = OrbitPalette.Card.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, if (unlocked) OrbitPalette.HairlineStrong.copy(alpha = 0.7f) else OrbitPalette.Hairline),
        shadowElevation = 0.dp,
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 11.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (index + 1).toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = OrbitPalette.Muted,
                )
                Spacer(Modifier.width(5.dp))
                Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusColor, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (completed) {
                    Icon(Icons.Filled.CheckCircle, i18n("已通关"), tint = OrbitPalette.Sage, modifier = Modifier.size(14.dp))
                } else if (!unlocked) {
                    Icon(Icons.Filled.Lock, i18n("未解锁"), tint = OrbitPalette.Faint, modifier = Modifier.size(13.dp))
                }
            }
            Text(
                level.name,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                color = OrbitPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (completed) {
                Text(
                    i18n("最短 %ss", "Best %ss", bestSeconds?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "--"),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = OrbitPalette.Muted, maxLines = 1,
                )
                Text(
                    i18n("最长 %ss", "Longest %ss", longestSeconds?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "--"),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = OrbitPalette.Muted, maxLines = 1,
                )
            } else if (unlocked) {
                Text(i18n("点击进入"), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = OrbitPalette.Muted)
            }
        }
    }
}

private class TitleTapTracker {
    var count = 0
    var last = 0L
}

@Composable
private fun HomeModeCard(
    modifier: Modifier,
    kicker: String,
    title: String,
    description: String,
    meta: String,
    accent: Color,
    onClick: () -> Unit,
    art: @Composable () -> Unit,
) {
    Surface(
        onClick = {
            onClick()
        },
        modifier = modifier,
        shape = RoundedCornerShape(30.dp),
        color = OrbitPalette.Card.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 4.dp,
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(accent, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(kicker, style = MaterialTheme.typography.labelLarge, color = OrbitPalette.Muted, letterSpacing = 1.sp)
            }
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp)) { art() }
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp),
                color = OrbitPalette.Ink,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                description, style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(meta, style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Muted)
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = OrbitPalette.Ink,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, null, tint = OrbitPalette.OnInk, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AdventureArt() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f; val cy = h * 0.5f
        val accent = OrbitPalette.Amber
        drawOval(
            color = OrbitPalette.HairlineStrong.copy(alpha = 0.50f),
            topLeft = Offset(w * 0.12f, h * 0.20f),
            size = Size(w * 0.76f, h * 0.62f),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawOval(
            color = OrbitPalette.HairlineStrong.copy(alpha = 0.30f),
            topLeft = Offset(w * 0.22f, h * 0.30f),
            size = Size(w * 0.56f, h * 0.42f),
            style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()))),
        )
        // two black stars
        drawCircle(OrbitPalette.Ink, radius = 15.dp.toPx(), center = Offset(cx, cy - h * 0.24f))
        drawCircle(OrbitPalette.Ink, radius = 12.dp.toPx(), center = Offset(cx, cy + h * 0.26f))
        // small orbiting planets
        for (i in 0 until 5) {
            val a = i * 1.13f - 0.55f
            val rx = w * 0.33f; val ry = h * 0.30f
            val p = Offset(cx + cos(a) * rx, cy + sin(a) * ry)
            drawCircle(OrbitPalette.PlanetColors[i % OrbitPalette.PlanetColors.size], radius = 4.2.dp.toPx(), center = p)
        }
        drawCircle(accent, radius = 2.8.dp.toPx(), center = Offset(w * 0.78f, h * 0.25f))
    }
}

@Composable
private fun SandboxArt() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val step = 22.dp.toPx()
        var x = 0f
        while (x < w) {
            drawLine(OrbitPalette.Hairline.copy(alpha = 0.62f), Offset(x, 0f), Offset(x, h), strokeWidth = 0.7.dp.toPx())
            x += step
        }
        var y = 0f
        while (y < h) {
            drawLine(OrbitPalette.Hairline.copy(alpha = 0.62f), Offset(0f, y), Offset(w, y), strokeWidth = 0.7.dp.toPx())
            y += step
        }
        val star = Offset(w * 0.35f, h * 0.46f)
        val star2 = Offset(w * 0.70f, h * 0.58f)
        drawCircle(OrbitPalette.Ink.copy(alpha = 0.07f), radius = 38.dp.toPx(), center = star)
        drawCircle(OrbitPalette.Ink, radius = 18.dp.toPx(), center = star)
        drawCircle(OrbitPalette.Ink.copy(alpha = 0.06f), radius = 25.dp.toPx(), center = star2)
        drawCircle(OrbitPalette.Ink, radius = 10.dp.toPx(), center = star2)
        drawLine(color = OrbitPalette.Amber, start = Offset(w * 0.20f, h * 0.74f), end = Offset(w * 0.48f, h * 0.64f), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
        drawCircle(OrbitPalette.Azure, radius = 6.dp.toPx(), center = Offset(w * 0.48f, h * 0.64f))
        drawCircle(OrbitPalette.Azure.copy(alpha = 0.15f), radius = 14.dp.toPx(), center = Offset(w * 0.82f, h * 0.28f))
        drawCircle(OrbitPalette.Azure, radius = 5.dp.toPx(), center = Offset(w * 0.82f, h * 0.28f))
    }
}

@Composable
fun AdventureScreen(
    store: OrbitStore,
    onBack: () -> Unit,
    onPlayLevel: (String, EndlessSave?) -> Unit,
) {
    val revision = store.revision
    val completed = BuiltinLevels.levels.count { store.profile.completed.contains(it.id) }
    val unlocked = store.profile.unlockedCount
    val context = LocalContext.current
    val settings = store.profile.settings
    val dev = store.devConfig
    var menuLevel by remember { mutableStateOf<LevelDef?>(null) }
    Box(Modifier.fillMaxSize()) {
        StarChartBackground(
            Modifier.fillMaxSize(),
            starDensity = (dev.backgroundStarDensity * 0.6).toInt().coerceAtLeast(0),
            animationsEnabled = !(settings.reduceMotion || dev.reduceMotion),
        )
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            AiryHeader(
                title = i18n("冒险"),
                subtitle = i18n("已通关 %s / 10 · 已解锁 %s / 10", "Cleared %s / 10 · Unlocked %s / 10", completed, unlocked),
                onBack = onBack,
                modifier = Modifier.fillMaxWidth().weight(0.25f),
            )
            Box(
                Modifier.fillMaxWidth().weight(0.75f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (row in 0 until 2) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (col in 0 until 5) {
                                val index = row * 5 + col
                                val level = BuiltinLevels.levels.getOrNull(index)
                                if (level == null) {
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    val isUnlocked = index < unlocked
                                    CompactLevelTile(
                                        index = index,
                                        level = level,
                                        unlocked = isUnlocked,
                                        completed = store.profile.completed.contains(level.id),
                                        bestSeconds = store.profile.bestTimes[level.id],
                                        longestSeconds = store.profile.longestStableTimes[level.id],
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (isUnlocked) {
                                                AudioHub.play("click")
                                                menuLevel = level
                                            } else {
                                                AudioHub.play("invalid")
                                                Toast.makeText(context, i18n("先完成上一关"), Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val menu = menuLevel
    if (menu != null) {
        val index = BuiltinLevels.levels.indexOfFirst { it.id == menu.id }
        val saves = store.endlessSavesFor(menu.id)
        AlertDialog(
            onDismissRequest = { menuLevel = null },
            containerColor = OrbitPalette.Card,
            title = {
                Text(
                    if (index >= 0) i18n("第 %s 关 · %s", "Level %s · %s", index + 1, menu.name) else menu.name,
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        i18n("选择继续某个无尽存档，或重新开始。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = OrbitPalette.Muted,
                    )
                    Text(
                        i18n("每关最多保留 5 份，最长连续稳定的一份会优先保留；重新开始不会删除已有存档。"),
                        style = MaterialTheme.typography.labelSmall,
                        color = OrbitPalette.Faint,
                    )
                    Spacer(Modifier.height(10.dp))
                    if (saves.isEmpty()) {
                        Text(
                            i18n("还没有无尽存档。进入无尽模式后点“保存”即可记录当前行星。"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OrbitPalette.Muted,
                        )
                    } else {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            saves.forEachIndexed { saveIndex, save ->
                                val date = java.text.SimpleDateFormat(
                                    "MM-dd HH:mm", java.util.Locale.getDefault(),
                                ).format(java.util.Date(save.savedAt))
                                Surface(
                                    onClick = {
                                        AudioHub.play("click")
                                        menuLevel = null
                                        onPlayLevel(menu.id, save)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = OrbitPalette.PaperShade,
                                    border = BorderStroke(1.dp, OrbitPalette.Hairline),
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                i18n("连续稳定 %.1fs", "Stable %.1fs", save.longestStableSeconds),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = OrbitPalette.Ink,
                                            )
                                            if (saveIndex == 0) {
                                                Spacer(Modifier.width(8.dp))
                                                PillLabel(i18n("最长"), OrbitPalette.Amber)
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            i18n("总用时 %.1fs · 在轨 %s 颗 · 待发射 %s 颗", "Total %.1fs · In orbit %s · Queued %s", save.elapsedTime, save.planets.size, save.hand + (if (save.ready != null) 1 else 0)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OrbitPalette.Muted,
                                            maxLines = 2,
                                        )
                                        Text(
                                            i18n("保存于 %s", "Saved %s", date),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OrbitPalette.Faint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AudioHub.play("click")
                    menuLevel = null
                    onPlayLevel(menu.id, null)
                }) { Text(i18n("重新开始")) }
            },
            dismissButton = {
                TextButton(onClick = { menuLevel = null }) { Text(i18n("取消")) }
            },
        )
    }
}

@Composable
private fun LevelCard(
    index: Int,
    level: LevelDef,
    unlocked: Boolean,
    completed: Boolean,
    bestSeconds: Double?,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.width(226.dp).fillMaxHeight().alpha(if (unlocked) 1f else 0.64f),
        shape = RoundedCornerShape(26.dp),
        color = OrbitPalette.Card,
        border = BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "LEVEL ${(index + 1).toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, letterSpacing = 1.5.sp,
                )
                Spacer(Modifier.weight(1f))
                if (completed) {
                    Icon(Icons.Filled.CheckCircle, i18n("已通关"), tint = OrbitPalette.Sage, modifier = Modifier.size(18.dp))
                } else if (!unlocked) {
                    Icon(Icons.Filled.Lock, i18n("未解锁"), tint = OrbitPalette.Faint, modifier = Modifier.size(17.dp))
                } else {
                    PillLabel("NEW", OrbitPalette.Amber)
                }
            }
            Spacer(Modifier.height(12.dp))
            LevelMiniMap(level, unlocked, Modifier.fillMaxWidth().weight(1f))
            Spacer(Modifier.height(12.dp))
            Text(level.name, style = MaterialTheme.typography.headlineMedium, color = OrbitPalette.Ink)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PillLabel(i18n("%s 恒星", "%s stars", level.stars.size), OrbitPalette.Violet)
                PillLabel(i18n("%s 行星", "%s planets", level.planetCount), OrbitPalette.Azure)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (!unlocked) i18n("完成上一关后解锁", "Clear previous level") else if (completed) i18n("最佳 %s 秒", "Best %s s", bestSeconds?.let { "%.1f".format(java.util.Locale.US, it) } ?: "--") else i18n("点击进入关卡", "Tap to play"),
                style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Muted, maxLines = 1,
            )
        }
    }
}

@Composable
fun LevelMiniMap(level: LevelDef, active: Boolean = true, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val pad = 10.dp.toPx()
        val scale = min((w - pad * 2) / level.mapW.toFloat(), (h - pad * 2) / level.mapH.toFloat())
        val cw = (level.mapW * scale).toFloat(); val ch = (level.mapH * scale).toFloat()
        val ox = (w - cw) / 2f; val oy = (h - ch) / 2f
        drawRoundRect(
            color = OrbitPalette.PaperShade,
            topLeft = Offset(ox, oy),
            size = Size(cw, ch),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
        )
        drawRoundRect(
            color = OrbitPalette.Hairline,
            topLeft = Offset(ox, oy),
            size = Size(cw, ch),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
        )
        for (s in level.stars) {
            val x = ox + (s.x + level.mapW / 2).toFloat() * scale
            val y = oy + (s.y + level.mapH / 2).toFloat() * scale
            val radius = max(2.2.dp.toPx(), (s.radius * scale).toFloat())
            if (active) {
                drawCircle(OrbitPalette.Ink.copy(alpha = 0.05f), radius = radius * 2.8f, center = Offset(x, y))
                drawCircle(OrbitPalette.Ink, radius = radius, center = Offset(x, y))
            } else {
                drawCircle(OrbitPalette.Muted.copy(alpha = 0.35f), radius = radius, center = Offset(x, y))
            }
        }
        if (active) {
            for (i in 0 until 4) {
                val a = i * 1.7f + 0.4f
                val px = ox + cw * (0.5f + 0.31f * cos(a))
                val py = oy + ch * (0.5f + 0.29f * sin(a))
                drawCircle(OrbitPalette.PlanetColors[i % OrbitPalette.PlanetColors.size], radius = 2.4.dp.toPx(), center = Offset(px, py))
            }
        }
    }
}

@Composable
fun SandboxScreen(
    store: OrbitStore,
    onBack: () -> Unit,
    onLevelEditor: () -> Unit,
    onCreator: () -> Unit,
    onLevelLibrary: () -> Unit,
    onSceneLibrary: () -> Unit,
) {
    val revision = store.revision
    val settings = store.profile.settings
    val dev = store.devConfig
    Box(Modifier.fillMaxSize()) {
        StarChartBackground(
            Modifier.fillMaxSize(),
            starDensity = (dev.backgroundStarDensity * 0.6).toInt().coerceAtLeast(0),
            animationsEnabled = !(settings.reduceMotion || dev.reduceMotion),
        )
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            AiryHeader(
                title = i18n("沙盒"),
                subtitle = i18n("选择一种方式摆弄引力"),
                onBack = onBack,
                modifier = Modifier.fillMaxWidth().weight(0.25f),
            )
            Column(
                Modifier.fillMaxWidth().weight(0.75f).padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    CompactModeButton(
                        title = i18n("制作关卡"),
                        subtitle = i18n("编辑恒星与行星"),
                        accent = OrbitPalette.Sage,
                        onClick = { AudioHub.play("click"); onLevelEditor() },
                    )
                    CompactModeButton(
                        title = i18n("创造模式"),
                        subtitle = i18n("给天体初速度并运行"),
                        accent = OrbitPalette.Violet,
                        onClick = { AudioHub.play("click"); onCreator() },
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(i18n("我的作品"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Faint, letterSpacing = 1.sp)
                    LibraryLink(i18n("我的关卡"), store.customLevels.size) { onLevelLibrary() }
                    LibraryLink(i18n("我的场景"), store.scenarios.size) { onSceneLibrary() }
                }
            }
        }
    }
}

@Composable
private fun LibraryLink(label: String, count: Int, onClick: () -> Unit) {
    Surface(
        onClick = { AudioHub.play("click"); onClick() },
        shape = RoundedCornerShape(16.dp),
        color = OrbitPalette.Card.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, OrbitPalette.Hairline),
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Ink)
            Spacer(Modifier.width(6.dp))
            Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
        }
    }
}

@Composable
private fun SandboxCard(
    modifier: Modifier,
    title: String,
    description: String,
    accent: Color,
    art: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(30.dp),
        color = OrbitPalette.Card.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, OrbitPalette.Hairline),
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.fillMaxSize().padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(accent, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text("SANDBOX", style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, letterSpacing = 1.5.sp)
            }
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) { art() }
            Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp), color = OrbitPalette.Ink)
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(i18n("打开编辑器"), style = MaterialTheme.typography.labelLarge, color = OrbitPalette.Ink)
                Spacer(Modifier.weight(1f))
                Surface(shape = CircleShape, color = OrbitPalette.Ink, modifier = Modifier.size(34.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, null, tint = OrbitPalette.OnInk, modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SandboxLevelArt() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        // grid
        val step = 26.dp.toPx()
        var x = 0f
        while (x < w) { drawLine(OrbitPalette.Hairline.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, h), strokeWidth = 0.7.dp.toPx()); x += step }
        var y = 0f
        while (y < h) { drawLine(OrbitPalette.Hairline.copy(alpha = 0.7f), Offset(0f, y), Offset(w, y), strokeWidth = 0.7.dp.toPx()); y += step }
        val sx = w * 0.38f; val sy = h * 0.45f
        drawCircle(OrbitPalette.Ink.copy(alpha = 0.07f), radius = 36.dp.toPx(), center = Offset(sx, sy))
        drawCircle(OrbitPalette.Ink, radius = 18.dp.toPx(), center = Offset(sx, sy))
        val sx2 = w * 0.72f; val sy2 = h * 0.62f
        drawCircle(OrbitPalette.Ink, radius = 10.dp.toPx(), center = Offset(sx2, sy2))
        // selection and measure line
        drawLine(OrbitPalette.Sage, start = Offset(sx + 22.dp.toPx(), sy - 20.dp.toPx()), end = Offset(sx + 36.dp.toPx(), sy - 30.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        drawCircle(OrbitPalette.Sage, radius = 3.dp.toPx(), center = Offset(sx + 36.dp.toPx(), sy - 30.dp.toPx()))
        drawTextInCanvas("r 26", Offset(sx + 40.dp.toPx(), sy - 27.dp.toPx()))
    }
}

@Composable
private fun SandboxCreatorArt() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val s1 = Offset(w * 0.40f, h * 0.48f); val s2 = Offset(w * 0.72f, h * 0.42f)
        drawCircle(OrbitPalette.Ink.copy(alpha = 0.07f), radius = 32.dp.toPx(), center = s1)
        drawCircle(OrbitPalette.Ink, radius = 16.dp.toPx(), center = s1)
        drawCircle(OrbitPalette.Ink, radius = 11.dp.toPx(), center = s2)
        // velocity arrows
        drawArrow(s1, s1 + Offset(62.dp.toPx(), -14.dp.toPx()), OrbitPalette.Amber, 2.dp.toPx())
        drawArrow(s2, s2 + Offset(50.dp.toPx(), 28.dp.toPx()), OrbitPalette.Azure, 2.dp.toPx())
        // planet with arrow
        val p = Offset(w * 0.23f, h * 0.74f)
        drawCircle(OrbitPalette.Violet, radius = 6.dp.toPx(), center = p)
        drawCircle(OrbitPalette.Violet.copy(alpha = 0.14f), radius = 15.dp.toPx(), center = p)
        drawArrow(p, p + Offset(42.dp.toPx(), -22.dp.toPx()), OrbitPalette.Violet, 1.5.dp.toPx())
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrow(
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
) {
    drawLine(color = color, start = start, end = end, strokeWidth = width)
    val angle = kotlin.math.atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
    val len = 9.dp.toPx()
    for (dir in doubleArrayOf(-0.55, 0.55)) {
        val a = angle + dir
        drawLine(
            color = color,
            start = end,
            end = Offset(end.x - cos(a).toFloat() * len, end.y - sin(a).toFloat() * len),
            strokeWidth = width,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTextInCanvas(text: String, at: Offset) {
    drawContext.canvas.nativeCanvas.drawText(
        text, at.x, at.y,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(170, 70, 61, 46); textSize = 10.dp.toPx()
        },
    )
}

@Composable
fun SettingsScreen(store: OrbitStore, onBack: () -> Unit, onInfo: () -> Unit) {
    var settings by remember { mutableStateOf(store.profile.settings) }
    var dev by remember { mutableStateOf(store.devConfig.copy()) }
    var confirmReset by remember { mutableStateOf(false) }
    fun apply(newSettings: AppSettings) {
        settings = newSettings
        store.profile.settings = newSettings
        store.saveProfile()
        L10n.setLanguage(newSettings.language)
        OrbitPalette.setDarkMode(newSettings.darkTheme)
        AudioHub.update(newSettings, store.devConfig)
    }
    fun saveDev() {
        store.updateDevConfig(dev)
        AudioHub.update(settings, dev)
    }
    fun applyDev(newDev: DevConfig) {
        dev = newDev
        saveDev()
    }
    Box(Modifier.fillMaxSize()) {
        StarChartBackground(
            Modifier.fillMaxSize(),
            starDensity = 38,
            animationsEnabled = !(settings.reduceMotion || dev.reduceMotion),
        )
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 30.dp, vertical = 8.dp),
        ) {
            AiryHeader(
                title = i18n("设置"),
                subtitle = i18n("偏好与本地数据"),
                onBack = onBack,
                modifier = Modifier.fillMaxWidth().weight(0.25f),
            )
            Row(
                Modifier.fillMaxWidth().weight(0.75f),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 2.dp),
                ) {
                    SettingsSectionTitle(i18n("操作手感与拖尾"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            SettingSwitch(
                                i18n("反向弹弓"),
                                i18n("开启：向反方向拉、朝反方向发射"),
                                dev.reverseSlingshot,
                            ) { applyDev(dev.copy(reverseSlingshot = it)) }
                            ThinDivider()
                            SettingSlider(
                                title = i18n("摇杆灵敏度"),
                                description = i18n("越小越细腻；满速需要拉得更远"),
                                value = dev.launchSensitivity,
                                minValue = 0.25,
                                maxValue = 2.0,
                                valueText = String.format(java.util.Locale.US, "%.2f", dev.launchSensitivity),
                                onValueChange = { dev = dev.copy(launchSensitivity = it) },
                                onValueChangeFinished = { saveDev() },
                            )
                            ThinDivider()
                            SettingSlider(
                                title = i18n("发射功率曲线"),
                                description = i18n("越大，中低速段越细腻"),
                                value = dev.launchPowerCurve,
                                minValue = 0.2,
                                maxValue = 4.0,
                                valueText = String.format(java.util.Locale.US, "%.2f", dev.launchPowerCurve),
                                onValueChange = { dev = dev.copy(launchPowerCurve = it) },
                                onValueChangeFinished = { saveDev() },
                            )
                            ThinDivider()
                            SettingSlider(
                                title = i18n("摇杆死区"),
                                description = i18n("小于该幅度的拉动不发射"),
                                value = dev.launchDeadzone,
                                minValue = 0.0,
                                maxValue = 0.8,
                                valueText = String.format(java.util.Locale.US, "%.2f", dev.launchDeadzone),
                                onValueChange = { dev = dev.copy(launchDeadzone = it) },
                                onValueChangeFinished = { saveDev() },
                            )
                            ThinDivider()
                            SettingSlider(
                                title = i18n("摇杆半径"),
                                description = i18n("左下摇杆可拖动的最大半径"),
                                value = dev.joystickRadiusDp,
                                minValue = 24.0,
                                maxValue = 200.0,
                                valueText = String.format(java.util.Locale.US, "%.0f dp", dev.joystickRadiusDp),
                                onValueChange = { dev = dev.copy(joystickRadiusDp = it) },
                                onValueChangeFinished = { saveDev() },
                            )
                            ThinDivider()
                            SettingSlider(
                                title = i18n("拖尾时长"),
                                description = i18n("行星拖尾与创造模式恒星拖尾共用的显示时间"),
                                value = settings.trailSeconds,
                                minValue = 0.5,
                                maxValue = 10.0,
                                valueText = String.format(java.util.Locale.US, i18n("%.1f 秒"), settings.trailSeconds),
                                onValueChange = { settings = settings.copy(trailSeconds = it) },
                                onValueChangeFinished = { apply(settings) },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingsSectionTitle(i18n("编辑器"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            SettingSwitch(i18n("关卡编辑器默认显示网格"), i18n("进入制作关卡时默认打开网格"), settings.gridDefault) {
                                apply(settings.copy(gridDefault = it))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingsSectionTitle(i18n("数据与关于"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    AudioHub.play("click"); confirmReset = true
                                }.padding(vertical = 12.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Refresh, null, tint = OrbitPalette.Rose)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(i18n("重置冒险进度"), style = MaterialTheme.typography.titleSmall)
                                    Text(i18n("清空通关、最短通关、最长运行、无尽存档与解锁进度，不影响作品、贴图和编辑设置"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                                }
                            }
                            ThinDivider()
                            Row(
                                Modifier.fillMaxWidth().clickable { AudioHub.play("click"); onInfo() }.padding(vertical = 12.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Info, null, tint = OrbitPalette.Azure)
                                Spacer(Modifier.width(12.dp))
                                Text(i18n("玩法说明与软件信息"), style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.weight(1f))
                                Text(i18n("查看"), style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(i18n("引力 · 版本 2.4.5 · 原生 Android"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Faint)
                    Spacer(Modifier.height(16.dp))
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 2.dp),
                ) {
                    SettingsSectionTitle(i18n("语言"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(i18n("界面语言"), style = MaterialTheme.typography.titleSmall)
                                Text(i18n("切换后立即生效"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                EditorChip(i18n("中文"), settings.language == AppLanguage.ZH) {
                                    apply(settings.copy(language = AppLanguage.ZH))
                                }
                                EditorChip("English", settings.language == AppLanguage.EN) {
                                    apply(settings.copy(language = AppLanguage.EN))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingsSectionTitle(i18n("声音与动效"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            SettingSwitch(i18n("背景音乐"), i18n("轻柔的原创循环音乐；切到后台自动暂停"), settings.musicOn) {
                                apply(settings.copy(musicOn = it))
                            }
                            ThinDivider()
                            SettingSwitch(i18n("音效"), i18n("点击、放置、发射、回收和通关提示音"), settings.sfxOn) {
                                apply(settings.copy(sfxOn = it))
                            }
                            ThinDivider()
                            SettingSwitch(i18n("减少动效"), i18n("关闭首页星尘和部分背景动画"), settings.reduceMotion) {
                                apply(settings.copy(reduceMotion = it))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingsSectionTitle(i18n("外观与提示"))
                    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            SettingSwitch(
                                i18n("深色模式"),
                                i18n("切换深浅外观；行星、恒星、地图和编辑器颜色同步适配"),
                                settings.darkTheme,
                            ) {
                                apply(settings.copy(darkTheme = it))
                            }
                            ThinDivider()
                            SettingSwitch(
                                i18n("引力场线条"),
                                i18n("在恒星周围绘制克制的引力井等高线和透镜光环"),
                                settings.showGravityFields,
                            ) {
                                apply(settings.copy(showGravityFields = it))
                            }
                            ThinDivider()
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(i18n("提示轨道"), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        i18n("圆周轨道显示完整稳定绕行；预览轨迹使用旧版短预览提示。"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OrbitPalette.Muted,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    EditorChip(i18n("圆周轨道"), settings.hintOrbitStyle == HintOrbitStyle.ORBIT) {
                                        apply(settings.copy(hintOrbitStyle = HintOrbitStyle.ORBIT))
                                    }
                                    EditorChip(i18n("预览轨迹"), settings.hintOrbitStyle == HintOrbitStyle.PREVIEW) {
                                        apply(settings.copy(hintOrbitStyle = HintOrbitStyle.PREVIEW))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingsSectionTitle(i18n("天体贴图"))
                    TextureSettingsSection(store, settings) { apply(it) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("重置冒险进度？"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("将清空 10 个内置关卡的已通关、最短通关、最长运行记录、无尽存档与解锁进度；关卡作品、贴图和编辑设置不受影响。"), style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    AudioHub.play("click")
                    store.resetProgress()
                    confirmReset = false
                }) { Text(i18n("重置"), color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(i18n("取消")) } },
        )
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = OrbitPalette.Muted,
        modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingSlider(
    title: String,
    description: String,
    value: Double,
    minValue: Double,
    maxValue: Double,
    valueText: String,
    onValueChange: (Double) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
            }
            Spacer(Modifier.width(8.dp))
            Text(valueText, style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toDouble()) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = minValue.toFloat()..maxValue.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = OrbitPalette.Ink,
                activeTrackColor = OrbitPalette.Ink,
                inactiveTrackColor = OrbitPalette.Hairline,
                activeTickColor = OrbitPalette.OnInk,
                inactiveTickColor = OrbitPalette.Faint,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = { AudioHub.play("click"); onChange(it) },
            colors = SwitchDefaults.colors(
            checkedThumbColor = OrbitPalette.OnInk,
                checkedTrackColor = OrbitPalette.Ink,
                uncheckedThumbColor = OrbitPalette.Faint,
                uncheckedTrackColor = OrbitPalette.Hairline,
                uncheckedBorderColor = OrbitPalette.HairlineStrong,
            ),
        )
    }
}

@Composable
fun InfoScreen(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        StarChartBackground(Modifier.fillMaxSize(), starDensity = 44)
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 30.dp, vertical = 8.dp),
        ) {
            AiryHeader(
                title = i18n("软件信息"),
                subtitle = i18n("引力 · 2.4.5"),
                onBack = onBack,
                modifier = Modifier.fillMaxWidth().weight(0.25f),
            )
            Column(Modifier.fillMaxWidth().weight(0.75f).verticalScroll(rememberScrollState()).padding(top = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = OrbitPalette.Card, border = BorderStroke(1.dp, OrbitPalette.Hairline), modifier = Modifier.size(64.dp), shadowElevation = 2.dp) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width; val h = size.height
                            drawCircle(OrbitPalette.Ink, radius = 11.dp.toPx(), center = Offset(w * 0.5f, h * 0.32f))
                            drawCircle(OrbitPalette.Ink, radius = 11.dp.toPx(), center = Offset(w * 0.5f, h * 0.68f))
                            drawOval(OrbitPalette.Amber.copy(alpha = 0.8f), topLeft = Offset(w * 0.16f, h * 0.24f), size = Size(w * 0.68f, h * 0.52f), style = Stroke(width = 1.3.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(i18n("引力"), style = MaterialTheme.typography.headlineLarge)
                        Text(i18n("Version 2.4.5 · 原生 Android"), style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    }
                }
                Spacer(Modifier.height(16.dp))
                PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                    Column(Modifier.padding(14.dp)) {
                        InfoHeading(i18n("玩法"))
                        InfoBody(i18n("冒险：点击地图放置行星；拖动左下角摇杆反方向蓄力发射，蓄力时顶部会显示当前初速。未发射行星存在时物理暂停，全部发射后连续稳定 5 秒过关。行星撞恒星或飞出边界会被回收并返还到手中，没有失败。通关后可继续游玩，行星回收会清零连续计时，并记录最长连续稳定时间。每关可确认后显示参考提示；提示轨道可在设置中切换为稳定圆周轨道或旧版短预览；无尽模式中可保存当前全部行星状态，之后从关卡二级菜单读取存档或重新开始。"))
                        Spacer(Modifier.height(10.dp))
                        InfoHeading(i18n("操作"))
                        InfoBody(i18n("双指缩放和平移地图。蓄力时显示预测轨迹。关卡编辑器为整屏画布，工具和属性以可收起的胶囊浮层呈现；可放置恒星、直接输入半径、切换网格、试玩、撤销/重做，并通过特征码分享。"))
                        Spacer(Modifier.height(10.dp))
                        InfoHeading(i18n("创造模式"))
                        InfoBody(i18n("为恒星和行星设置初速度后运行；行星之间没有引力也不碰撞，撞恒星会消失，恒星互撞一起消失。属性/天体胶囊面板可选中、删除和跟踪天体，并可切换恒星互引与 0.25×–10× 时间流速。"))
                    }
                }
                Spacer(Modifier.height(14.dp))
                PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
                    Column(Modifier.padding(14.dp)) {
                        InfoHeading(i18n("隐私与离线"))
                        InfoBody(i18n("本应用完全离线运行，不申请网络、存储或振动权限，不上传任何数据。进度、自建关卡、场景和自选贴图只保存在本机应用私有目录；自选贴图通过系统文件选择器读取，分享时由你主动复制特征码。"))
                        Spacer(Modifier.height(10.dp))
                        InfoBody(i18n("背景音乐和音效为本地合成的原创音频。"))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(i18n("© 2026 引力"), style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Faint)
            }
        }
    }
}

@Composable
private fun InfoHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
    Spacer(Modifier.height(3.dp))
}

@Composable
private fun InfoBody(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted, lineHeight = 17.sp)
}
