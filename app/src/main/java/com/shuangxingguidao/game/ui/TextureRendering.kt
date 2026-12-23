package com.shuangxingguidao.game.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import com.shuangxingguidao.game.data.OrbitTextureKind
import com.shuangxingguidao.game.data.TextureStore

internal fun loadTexture(context: Context, kind: OrbitTextureKind): Bitmap? =
    TextureStore(context).load(kind)

/** A shader paint for drawing an image cropped to a celestial body's circular radius. */
internal class BodyTexturePaint(bitmap: Bitmap?) {
    private val bitmap: Bitmap? = bitmap
    private val paint: Paint? = bitmap?.let {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    }

    fun draw(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Float = 1f): Boolean {
        val bmp = bitmap ?: return false
        val p = paint ?: return false
        val shader = p.shader ?: return false
        val scale = radius * 2f / bmp.width
        val matrix = Matrix().apply {
            setScale(scale, radius * 2f / bmp.height)
            postTranslate(cx - radius, cy - radius)
        }
        shader.setLocalMatrix(matrix)
        p.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawCircle(cx, cy, radius, p)
        return true
    }
}
