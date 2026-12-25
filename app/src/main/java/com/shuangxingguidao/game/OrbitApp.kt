package com.shuangxingguidao.game

import com.shuangxingguidao.game.core.i18n

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.BuiltinLevels
import com.shuangxingguidao.game.core.EndlessSave
import com.shuangxingguidao.game.core.L10n
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.ui.AdventureScreen
import com.shuangxingguidao.game.ui.CreatorScreen
import com.shuangxingguidao.game.ui.DevModeScreen
import com.shuangxingguidao.game.ui.GamePlay
import com.shuangxingguidao.game.ui.HomeScreen
import com.shuangxingguidao.game.ui.InfoScreen
import com.shuangxingguidao.game.ui.LevelEditorScreen
import com.shuangxingguidao.game.ui.OrbitPalette
import com.shuangxingguidao.game.ui.SandboxScreen
import com.shuangxingguidao.game.ui.SettingsScreen

sealed interface OrbitScreen {
    data object Home : OrbitScreen
    data object Adventure : OrbitScreen
    data object Sandbox : OrbitScreen
    data object Settings : OrbitScreen
    data object Info : OrbitScreen
    data class Game(val levelId: String, val savedRun: EndlessSave? = null) : OrbitScreen
    data object LevelEditor : OrbitScreen
    data object Creator : OrbitScreen
    data object LevelLibrary : OrbitScreen
    data object SceneLibrary : OrbitScreen
    data object Dev : OrbitScreen
}

@Composable
fun OrbitApp(store: OrbitStore) {
    val stack = remember { mutableStateListOf<OrbitScreen>(OrbitScreen.Home) }
    val current = stack.lastOrNull() ?: OrbitScreen.Home
    val revision = store.revision
    var bootWarning by remember { mutableStateOf(store.bootWarning) }
    var showSafeModeInfo by remember { mutableStateOf(false) }

    LaunchedEffect(revision) {
        AudioHub.update(store.profile.settings, store.devConfig)
        OrbitPalette.setDarkMode(store.profile.settings.darkTheme)
        L10n.setLanguage(store.profile.settings.language)
    }
    LaunchedEffect(Unit) {
        if (store.pendingConfigConfirm) store.confirmSoon()
    }

    fun push(screen: OrbitScreen) { stack.add(screen) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) { pop() }

    when (current) {
        OrbitScreen.Home -> HomeScreen(
            store = store,
            onAdventure = { AudioHub.play("click"); push(OrbitScreen.Adventure) },
            onSandbox = { AudioHub.play("click"); push(OrbitScreen.Sandbox) },
            onSettings = { AudioHub.play("click"); push(OrbitScreen.Settings) },
            onInfo = { AudioHub.play("click"); push(OrbitScreen.Info) },
            onDev = { AudioHub.play("click"); push(OrbitScreen.Dev) },
        )
        OrbitScreen.Adventure -> AdventureScreen(
            store = store,
            onBack = { pop() },
            onPlayLevel = { id, save -> push(OrbitScreen.Game(id, save)) },
        )
        OrbitScreen.Sandbox -> SandboxScreen(
            store = store,
            onBack = { pop() },
            onLevelEditor = { push(OrbitScreen.LevelEditor) },
            onCreator = { push(OrbitScreen.Creator) },
            onLevelLibrary = { push(OrbitScreen.LevelLibrary) },
            onSceneLibrary = { push(OrbitScreen.SceneLibrary) },
        )
        OrbitScreen.Settings -> SettingsScreen(
            store = store,
            onBack = { pop() },
            onInfo = { push(OrbitScreen.Info) },
        )
        OrbitScreen.Info -> InfoScreen(onBack = { pop() })
        is OrbitScreen.Game -> {
            val level = BuiltinLevels.byId(current.levelId)
            if (level == null) {
                HomeScreen(
                    store = store,
                    onAdventure = { pop() }, onSandbox = { pop() },
                    onSettings = {}, onInfo = {}, onDev = {},
                )
            } else {
                GamePlay(
                    level = level,
                    store = store,
                    applyProgress = true,
                    customPlaytest = false,
                    exitLabel = i18n("返回关卡"),
                    onExit = { pop() },
                    onNext = { nextId ->
                        if (stack.isNotEmpty()) stack[stack.lastIndex] = OrbitScreen.Game(nextId)
                    },
                    savedRun = current.savedRun,
                )
            }
        }
        OrbitScreen.LevelEditor -> LevelEditorScreen(store = store, onBack = { pop() })
        OrbitScreen.Creator -> CreatorScreen(store = store, onBack = { pop() })
        OrbitScreen.LevelLibrary -> LevelEditorScreen(store = store, onBack = { pop() }, openLibraryInitially = true)
        OrbitScreen.SceneLibrary -> CreatorScreen(store = store, onBack = { pop() }, openLibraryInitially = true)
        OrbitScreen.Dev -> DevModeScreen(store = store, onBack = { pop() })
    }

    if (bootWarning != null) {
        AlertDialog(
            onDismissRequest = { bootWarning = null },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("启动提示"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(bootWarning ?: "", style = MaterialTheme.typography.bodyMedium, color = OrbitPalette.Muted) },
            confirmButton = { TextButton(onClick = { bootWarning = null }) { Text(i18n("知道了")) } },
        )
    }
    if (showSafeModeInfo) {
        AlertDialog(
            onDismissRequest = { showSafeModeInfo = false },
            containerColor = OrbitPalette.Card,
            title = { Text(i18n("安全模式"), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(i18n("开发参数未通过启动确认，已自动恢复。"), color = OrbitPalette.Muted) },
            confirmButton = { TextButton(onClick = { showSafeModeInfo = false }) { Text(i18n("好")) } },
        )
    }
}
