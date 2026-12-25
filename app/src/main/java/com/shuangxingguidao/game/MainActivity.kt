package com.shuangxingguidao.game

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.shuangxingguidao.game.audio.AudioHub
import com.shuangxingguidao.game.core.L10n
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.ui.OrbitTheme
import com.shuangxingguidao.game.ui.OrbitPalette

class MainActivity : ComponentActivity() {
    private var store: OrbitStore? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        AudioHub.init(applicationContext)
        val orbitStore = OrbitStore(applicationContext)
        L10n.setLanguage(orbitStore.profile.settings.language)
        store = orbitStore
        OrbitPalette.setDarkMode(orbitStore.profile.settings.darkTheme)
        AudioHub.update(orbitStore.profile.settings, orbitStore.devConfig)
        hideSystemBars()
        setContent {
            OrbitTheme {
                OrbitApp(remember { orbitStore })
            }
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        AudioHub.onResume()
        store?.let { AudioHub.update(it.profile.settings, it.devConfig) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        AudioHub.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) AudioHub.onDestroy()
        super.onDestroy()
    }
}
