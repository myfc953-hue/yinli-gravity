package com.shuangxingguidao.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.DevConfig
import com.shuangxingguidao.game.data.BackupInfo
import com.shuangxingguidao.game.data.OrbitStore
import org.json.JSONObject
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun DevModeScreen(store: OrbitStore, onBack: () -> Unit) {
    var draft by remember { mutableStateOf(store.devConfig.copy()) }
    var formGeneration by remember { mutableIntStateOf(0) }
    var backupsNonce by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var confirmRestore by remember { mutableStateOf<BackupInfo?>(null) }
    var confirmDefault by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showJson by remember { mutableStateOf(false) }
    var jsonText by remember { mutableStateOf("") }
    var jsonError by remember { mutableStateOf<String?>(null) }
    val revision = store.revision
    val backups = remember(revision, backupsNonce) { store.listBackups() }

    fun syncFromStore() {
        draft = store.devConfig.copy()
        formGeneration++
        backupsNonce++
    }

    fun applyConfig(cfg: DevConfig, reason: String) {
        draft = cfg
        val errs = store.applyDevConfig(cfg, reason)
        if (errs.isNotEmpty()) {
            errors = errs
            message = null
            return
        }
        errors = emptyList()
        message = "已应用并自动备份。参数将在新的关卡/模拟中生效。"
        store.confirmSoon()
        backupsNonce++
        formGeneration++
        AudioHub.update(store.profile.settings, store.devConfig)
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(3500)
            message = null
        }
    }

    BackHandler(enabled = true) {
        when {
            showJson -> showJson = false
            confirmRestore != null -> confirmRestore = null
            confirmDefault -> confirmDefault = false
            confirmDiscard -> confirmDiscard = false
            draft != store.devConfig -> confirmDiscard = true
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        StarChartBackground(Modifier.fillMaxSize(), starDensity = 36, animationsEnabled = false)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 8.dp)) {
            OrbitTopBar(
                title = "开发者模式",
                subtitle = "参数、特征码与回退 · 修改前自动备份",
                onBack = { if (draft != store.devConfig) confirmDiscard = true else onBack() },
                actions = {
                    if (draft != store.devConfig) {
                        OrbitOutlinedButton("放弃", { syncFromStore(); errors = emptyList() })
                        Spacer(Modifier.width(8.dp))
                    }
                    OrbitPrimaryButton("应用", { applyConfig(draft.copy(), "应用开发参数") })
                },
            )
            if (message != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OrbitPalette.Sage.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, OrbitPalette.Sage.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Text(message ?: "", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Ink)
                }
            }
            if (errors.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OrbitPalette.Rose.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, OrbitPalette.Rose.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Text(
                        errors.joinToString("；"),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Danger,
                    )
                }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(end = 4.dp)) {
                    key(formGeneration) {
                        DevGroup("物理与关卡") {
                            DevNumberField("引力倍率", draft.gravityMultiplier) { draft = draft.copy(gravityMultiplier = it ?: 1.0) }
                            DevNumberField("恒星质量倍率", draft.starMassScaleMultiplier) { draft = draft.copy(starMassScaleMultiplier = it ?: 1.0) }
                            DevNullableNumberField("恒星质量指数（留空 = 关卡值）", draft.starMassExponentOverride) { draft = draft.copy(starMassExponentOverride = it) }
                            DevNullableNumberField("稳定秒数覆盖（留空 = 关卡值）", draft.stableSecondsOverride) { draft = draft.copy(stableSecondsOverride = it) }
                            DevNumberField("行星半径倍率", draft.planetRadiusScale) { draft = draft.copy(planetRadiusScale = it ?: 1.0) }
                            DevNumberField("发射速度倍率", draft.launchSpeedScale) { draft = draft.copy(launchSpeedScale = it ?: 1.0) }
                            DevNumberField("物理步长（秒）", draft.physicsStep) { draft = draft.copy(physicsStep = it ?: draft.physicsStep) }
                            DevIntField("每帧最大子步数", draft.maxSubSteps) { draft = draft.copy(maxSubSteps = it ?: draft.maxSubSteps) }
                            DevIntField("最大恒星数", draft.maxStars) { draft = draft.copy(maxStars = it ?: draft.maxStars) }
                            DevIntField("每关最大行星数", draft.maxPlanetsPerLevel) { draft = draft.copy(maxPlanetsPerLevel = it ?: draft.maxPlanetsPerLevel) }
                            DevIntField("创造模式最大天体数", draft.maxCreatorBodies) { draft = draft.copy(maxCreatorBodies = it ?: draft.maxCreatorBodies) }
                        }
                        DevGroup("操作、镜头与预测") {
                            DevSwitch("预测轨迹", "蓄力时显示引力轨迹预览", draft.predictionEnabled) { draft = draft.copy(predictionEnabled = it) }
                            DevSwitch("反向弹弓", "开启：向反方向拉、朝反方向发射", draft.reverseSlingshot) { draft = draft.copy(reverseSlingshot = it) }
                            DevSwitch("创造模式默认恒星互引", "新建创造场景时的默认开关", draft.starStarGravityDefault) { draft = draft.copy(starStarGravityDefault = it) }
                            DevNumberField("摇杆灵敏度倍率（越小越细腻，满速需拉得更远）", draft.launchSensitivity) { draft = draft.copy(launchSensitivity = it ?: draft.launchSensitivity) }
                            DevNumberField("摇杆功率曲线（越大中低速越细腻）", draft.launchPowerCurve) { draft = draft.copy(launchPowerCurve = it ?: draft.launchPowerCurve) }
                            DevNumberField("摇杆死区 0–0.8", draft.launchDeadzone) { draft = draft.copy(launchDeadzone = it ?: draft.launchDeadzone) }
                            DevNumberField("摇杆半径（dp）", draft.joystickRadiusDp) { draft = draft.copy(joystickRadiusDp = it ?: draft.joystickRadiusDp) }
                            DevNullableNumberField("初始视野比例覆盖（留空 = 关卡值，推荐 1/9）", draft.initialViewFractionOverride) { draft = draft.copy(initialViewFractionOverride = it) }
                            DevNullableNumberField("最大缩放倍数覆盖（留空 = 关卡值）", draft.maxZoomMultiplierOverride) { draft = draft.copy(maxZoomMultiplierOverride = it) }
                            DevNumberField("轨迹预览时长（秒）", draft.trajectoryPreviewSeconds) { draft = draft.copy(trajectoryPreviewSeconds = it ?: draft.trajectoryPreviewSeconds) }
                            DevIntField("预测点数量", draft.trajectoryPreviewSamples) { draft = draft.copy(trajectoryPreviewSamples = it ?: draft.trajectoryPreviewSamples) }
                        }
                        DevGroup("外观、音频与调试") {
                            DevNumberField("背景星点密度", draft.backgroundStarDensity) { draft = draft.copy(backgroundStarDensity = it ?: draft.backgroundStarDensity) }
                            DevNumberField("轨迹保留秒数", draft.trailSeconds) { draft = draft.copy(trailSeconds = it ?: draft.trailSeconds) }
                            DevNumberField("轨迹线宽", draft.trailLineWidth) { draft = draft.copy(trailLineWidth = it ?: draft.trailLineWidth) }
                            DevNumberField("音乐音量 0–1", draft.musicVolume) { draft = draft.copy(musicVolume = it ?: draft.musicVolume) }
                            DevNumberField("音效音量 0–1", draft.sfxVolume) { draft = draft.copy(sfxVolume = it ?: draft.sfxVolume) }
                            DevSwitch("显示恒星质量", "在恒星下方显示推导质量", draft.showStarMassLabels) { draft = draft.copy(showStarMassLabels = it) }
                            DevSwitch("显示 FPS", "调试帧率与天体数量", draft.showFps) { draft = draft.copy(showFps = it) }
                            DevSwitch("显示碰撞圆", "显示天体的实际碰撞半径", draft.showHitboxes) { draft = draft.copy(showHitboxes = it) }
                            DevSwitch("减少动效", "降低部分背景动画", draft.reduceMotion) { draft = draft.copy(reduceMotion = it) }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                Column(Modifier.width(290.dp).verticalScroll(rememberScrollState())) {
                    DevButtonRow {
                        OrbitOutlinedButton("备份开发参数", {
                            store.backupConfig("手动备份开发参数")
                            backupsNonce++
                            message = "已备份当前开发参数"
                        })
                    }
                    DevButtonRow {
                        OrbitOutlinedButton("备份全部数据", {
                            store.backupData("手动备份全部数据（进度/关卡/场景/设置）")
                            backupsNonce++
                            message = "已备份全部数据"
                        })
                    }
                    DevButtonRow {
                        OrbitOutlinedButton("编辑原始 JSON", { jsonText = draft.toJson().toString(2); jsonError = null; showJson = true })
                    }
                    DevButtonRow {
                        OrbitOutlinedButton("恢复默认参数", { confirmDefault = true })
                    }
                    DevButtonRow {
                        OrbitOutlinedButton("解锁全部冒险关卡", {
                            store.unlockAllLevels()
                            message = "已解锁全部关卡"
                        })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("备份与回退", style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
                    Text("配置备份和全量数据可互相回退；恢复前会再次确认。", style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
                    Spacer(Modifier.height(6.dp))
                    if (backups.isEmpty()) {
                        Text("还没有备份。应用参数时会自动创建配置备份。", style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        for (b in backups.take(24)) {
                            BackupRow(b) { confirmRestore = b }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    if (confirmDefault) {
        AlertDialog(
            onDismissRequest = { confirmDefault = false },
            containerColor = OrbitPalette.Card,
            title = { Text("恢复默认开发参数？", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("当前开发参数会先被自动备份，再恢复为当前版本的默认值。", style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    applyConfig(DevConfig(), "恢复默认开发参数")
                    confirmDefault = false
                }) { Text("恢复", color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { confirmDefault = false }) { Text("取消") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = OrbitPalette.Card,
            title = { Text("放弃未应用的修改？", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("当前表单里还有未应用到本机的参数。", style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; syncFromStore(); onBack() }) { Text("放弃并返回", color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") } },
        )
    }
    confirmRestore?.let { info ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            containerColor = OrbitPalette.Card,
            title = { Text(if (info.kind == "data") "恢复全量数据备份？" else "恢复配置备份？", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("将回到 ${formatTimestamp(info.timestamp)} 的${if (info.kind == "data") "进度、关卡、场景、设置和开发配置" else "开发配置"}。恢复前会自动备份当前数据。", style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    val result = store.restoreBackup(info)
                    confirmRestore = null
                    result.onSuccess {
                        syncFromStore()
                        applyConfig(store.devConfig.copy(), "恢复备份")
                        errors = emptyList()
                        message = "已恢复备份"
                    }.onFailure { e ->
                        errors = listOf(e.message ?: "恢复备份失败")
                        message = null
                    }
                }) { Text("恢复", color = OrbitPalette.Rose) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("取消") } },
        )
    }
    if (showJson) {
        AlertDialog(
            onDismissRequest = { showJson = false },
            containerColor = OrbitPalette.Card,
            title = { Text("原始参数 JSON", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    Text("直接编辑完整 DevConfig。应用前会做范围校验并自动备份。", style = MaterialTheme.typography.bodySmall, color = OrbitPalette.Muted)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = jsonText, onValueChange = { jsonText = it; jsonError = null },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp, max = 250.dp),
                        textStyle = TextStyle(fontSize = 11.sp), label = { Text("JSON") },
                    )
                    jsonError?.let { Text(it, color = OrbitPalette.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val obj = JSONObject(jsonText)
                        val cfg = DevConfig.fromJson(obj)
                        applyConfig(cfg, "应用原始 JSON 开发参数")
                        if (errors.isEmpty()) showJson = false else jsonError = errors.joinToString("；")
                    } catch (e: Exception) {
                        jsonError = "JSON 解析失败：${e.message}"
                    }
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { showJson = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun DevGroup(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun DevNumberField(label: String, value: Double, onChange: (Double?) -> Unit) {
    var text by remember { mutableStateOf(formatNumber(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            it.trim().toDoubleOrNull()?.let { v -> onChange(v) }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
}

@Composable
private fun DevNullableNumberField(label: String, value: Double?, onChange: (Double?) -> Unit) {
    var text by remember { mutableStateOf(value?.let { formatNumber(it) } ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            val trimmed = it.trim()
            if (trimmed.isEmpty()) onChange(null) else trimmed.toDoubleOrNull()?.let { v -> onChange(v) }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
}

@Composable
private fun DevIntField(label: String, value: Int, onChange: (Int?) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            it.trim().toIntOrNull()?.let { v -> onChange(v) }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
}

@Composable
private fun DevSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = { onChange(it) },
            colors = SwitchDefaults.colors(
                checkedThumbColor = OrbitPalette.OnInk, checkedTrackColor = OrbitPalette.Ink,
                uncheckedThumbColor = OrbitPalette.Faint, uncheckedTrackColor = OrbitPalette.Hairline,
                uncheckedBorderColor = OrbitPalette.HairlineStrong,
            ),
        )
    }
}

@Composable
private fun DevButtonRow(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { content() }
}

@Composable
private fun BackupRow(info: BackupInfo, onRestore: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OrbitPalette.Card,
        border = BorderStroke(1.dp, OrbitPalette.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (info.kind == "data") "全量数据" else "开发配置") + " · " + formatTimestamp(info.timestamp),
                    style = MaterialTheme.typography.labelMedium, color = OrbitPalette.Ink,
                )
                Text(info.reason, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 2)
            }
            TextButton(onClick = { AudioHub.play("click"); onRestore() }) { Text("恢复", color = OrbitPalette.Amber) }
        }
    }
}

private fun formatNumber(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return v.toString()
    val bd = BigDecimal.valueOf(v).stripTrailingZeros()
    return bd.toPlainString()
}

private fun formatTimestamp(ms: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
