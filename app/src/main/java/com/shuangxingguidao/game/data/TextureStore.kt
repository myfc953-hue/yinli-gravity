package com.shuangxingguidao.game.data

import com.shuangxingguidao.game.core.i18n

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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
        val temp = File.createTempFile("texture-import-", ".img", app.cacheDir)
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: error(i18n("无法读取图片"))
            if (temp.length() == 0L) error(i18n("图片为空"))

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            val decoded = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= kind.maxSize || bounds.outHeight / (sample * 2) >= kind.maxSize) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(temp.absolutePath, decodeOpts)
            } else {
                null
            }
            val bitmap = decoded ?: decodeWithImageDecoder(temp, kind.maxSize) ?: error(i18n("无法解码图片"))
            val cropSize = max(1, min(bitmap.width, bitmap.height))
            val cropped = Bitmap.createBitmap(
                bitmap, (bitmap.width - cropSize) / 2, (bitmap.height - cropSize) / 2, cropSize, cropSize,
            )
            if (cropped !== bitmap) bitmap.recycle()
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
        } finally {
            temp.delete()
        }
    }

    private fun decodeWithImageDecoder(file: File, maxSize: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < 28) return null
        return runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                if (width > 0 && height > 0) {
                    val limit = maxSize * 2
                    val scale = min(1.0, limit.toDouble() / maxOf(width, height))
                    if (scale < 1.0) {
                        decoder.setTargetSize(
                            max(1, (width * scale).roundToInt()),
                            max(1, (height * scale).roundToInt()),
                        )
                    }
                }
            }
        }.getOrNull()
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
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error(i18n("备份贴图无效"))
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
