package com.shuangxingguidao.game.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

enum class OrbitTextureKind(val fileName: String, val maxSize: Int) {
    STAR("star.png", 512),
    PLANET("planet.png", 256),
}

/**
 * Stores user-supplied star/planet images. Images are center-cropped to squares and downscaled
 * before being saved; game physics and collision radii never read these files.
 */
class TextureStore(context: Context) {
    private val app = context.applicationContext
    private val dir = File(app.filesDir, "textures")
    private val resolver = app.contentResolver

    private fun fileFor(kind: OrbitTextureKind): File {
        dir.mkdirs()
        return File(dir, kind.fileName)
    }

    fun load(kind: OrbitTextureKind): Bitmap? {
        val file = fileFor(kind)
        return try {
            if (!file.exists()) null else BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Throwable) {
            null
        }
    }

    fun has(kind: OrbitTextureKind): Boolean = fileFor(kind).exists()

    fun import(kind: OrbitTextureKind, uri: Uri): Result<Unit> = runCatching {
        dir.mkdirs()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("无法读取图片")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("不是有效图片")

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= kind.maxSize || bounds.outHeight / (sample * 2) >= kind.maxSize) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: error("无法解码图片")
        val cropSize = max(1, minOf(decoded.width, decoded.height))
        val cropped = Bitmap.createBitmap(
            decoded, (decoded.width - cropSize) / 2, (decoded.height - cropSize) / 2, cropSize, cropSize,
        )
        if (cropped !== decoded) decoded.recycle()
        val scaled = Bitmap.createScaledBitmap(cropped, kind.maxSize, kind.maxSize, true)
        if (scaled !== cropped) cropped.recycle()
        try {
            val tmp = File(dir, kind.fileName + ".tmp")
            FileOutputStream(tmp).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val target = fileFor(kind)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (!scaled.isRecycled) scaled.recycle()
        }
    }

    fun clear(kind: OrbitTextureKind) {
        fileFor(kind).let { if (it.exists()) it.delete() }
    }

    fun encodeBase64(kind: OrbitTextureKind): String? {
        val file = fileFor(kind)
        if (!file.exists()) return null
        return runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
    }

    fun restoreFromBase64(kind: OrbitTextureKind, text: String): Result<Unit> = runCatching {
        dir.mkdirs()
        val bytes = Base64.decode(text, Base64.DEFAULT)
        // Validate before persisting, then keep the compressed bytes already supplied by a backup.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("备份贴图无效")
        val target = fileFor(kind)
        val tmp = File(dir, kind.fileName + ".restore.tmp")
        tmp.writeBytes(bytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }
}
