package com.shuangxingguidao.game.ui

import com.shuangxingguidao.game.core.i18n

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shuangxingguidao.game.data.AppSettings
import com.shuangxingguidao.game.data.OrbitStore
import com.shuangxingguidao.game.data.OrbitTextureKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TextureSettingsSection(
    store: OrbitStore,
    settings: AppSettings,
    apply: (AppSettings) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val starBitmap by produceState<Bitmap?>(initialValue = null, settings.starTextureFile, store.revision) {
        value = withContext(Dispatchers.IO) { store.textures.load(OrbitTextureKind.STAR) }
    }
    val planetBitmap by produceState<Bitmap?>(initialValue = null, settings.planetTextureFile, store.revision) {
        value = withContext(Dispatchers.IO) { store.textures.load(OrbitTextureKind.PLANET) }
    }

    fun handlePicked(uri: android.net.Uri, kind: OrbitTextureKind) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { store.textures.import(kind, uri) }
            result.onSuccess {
                val next = store.profile.settings.copy(
                    starTextureFile = if (kind == OrbitTextureKind.STAR) kind.fileName else store.profile.settings.starTextureFile,
                    planetTextureFile = if (kind == OrbitTextureKind.PLANET) kind.fileName else store.profile.settings.planetTextureFile,
                )
                apply(next)
                Toast.makeText(context, i18n("贴图已压缩并应用"), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, i18n("图片无法读取，已保留原贴图"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val starPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePicked(uri, OrbitTextureKind.STAR)
    }
    val planetPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePicked(uri, OrbitTextureKind.PLANET)
    }

    PaperPanel(Modifier.fillMaxWidth(), padding = 8) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            TextureRow(
                kind = OrbitTextureKind.STAR,
                title = i18n("恒星贴图"),
                description = i18n("所有恒星共用 · 自动裁剪并压缩为 512×512"),
                bitmap = starBitmap,
                onPick = { starPicker.launch("image/*") },
                onReset = {
                    store.textures.clear(OrbitTextureKind.STAR)
                    apply(store.profile.settings.copy(starTextureFile = null))
                },
            )
            ThinDivider()
            TextureRow(
                kind = OrbitTextureKind.PLANET,
                title = i18n("行星贴图"),
                description = i18n("所有行星共用 · 自动裁剪并压缩为 256×256"),
                bitmap = planetBitmap,
                onPick = { planetPicker.launch("image/*") },
                onReset = {
                    store.textures.clear(OrbitTextureKind.PLANET)
                    apply(store.profile.settings.copy(planetTextureFile = null))
                },
            )
        }
    }
}

@Composable
private fun TextureRow(
    kind: OrbitTextureKind,
    title: String,
    description: String,
    bitmap: Bitmap?,
    onPick: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(OrbitPalette.PaperShade),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (kind == OrbitTextureKind.STAR) OrbitPalette.Star else OrbitPalette.PlanetColors[0]),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OrbitPalette.Ink)
            Text(description, style = MaterialTheme.typography.labelSmall, color = OrbitPalette.Muted, maxLines = 2)
        }
        TextButton(onClick = onPick) { Text(i18n("选择")) }
        if (bitmap != null) {
            TextButton(onClick = onReset) { Text(i18n("恢复默认"), color = OrbitPalette.Rose) }
        }
    }
}
