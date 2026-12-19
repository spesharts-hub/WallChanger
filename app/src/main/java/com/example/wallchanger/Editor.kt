package com.example.wallchanger

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect

data class EditState(
    val rotation: Int = 0,          // 0, 90, 180, 270
    val flipH: Boolean = false,
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.5..1.5
    val saturation: Float = 1f,     // 0..2
    val preset: Int = 0,            // индекс в PRESETS
    val zoom: Float = 1f,           // 1..3
    val panX: Float = 0.5f,         // 0..1
    val panY: Float = 0.5f          // 0..1
)

val PRESETS = listOf("Оригинал", "Ч/Б", "Сепия", "Тёплый", "Холодный")

object Editor {

    /** Рендерит результат правки сразу в размер экрана (outW x outH): поворот, кадр, цвет. */
    fun render(src: Bitmap, st: EditState, outW: Int, outH: Int): Bitmap {
        var b = src
        if (st.rotation != 0 || st.flipH) {
            val m = Matrix()
            if (st.flipH) m.postScale(-1f, 1f)
            m.postRotate(st.rotation.toFloat())
            b = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        }

        val targetRatio = outW.toFloat() / outH
        val baseW: Float
        val baseH: Float
        if (b.width.toFloat() / b.height > targetRatio) {
            baseH = b.height.toFloat()
            baseW = baseH * targetRatio
        } else {
            baseW = b.width.toFloat()
            baseH = baseW / targetRatio
        }
        val cropW = baseW / st.zoom
        val cropH = baseH / st.zoom
        val x = (b.width - cropW) * st.panX
        val y = (b.height - cropH) * st.panY

        val srcRect = Rect(
            x.toInt(),
            y.toInt(),
            (x + cropW).toInt().coerceAtMost(b.width),
            (y + cropH).toInt().coerceAtMost(b.height)
        )
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix(st))
        }
        Canvas(out).drawBitmap(b, srcRect, Rect(0, 0, outW, outH), paint)
        return out
    }

    private fun colorMatrix(st: EditState): ColorMatrix {
        val cm = ColorMatrix()
        cm.setSaturation(st.saturation)
        val c = st.contrast
        val t = (1f - c) * 128f + st.brightness
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        presetMatrix(st.preset)?.let { cm.postConcat(it) }
        return cm
    }

    private fun presetMatrix(preset: Int): ColorMatrix? = when (preset) {
        1 -> ColorMatrix().apply { setSaturation(0f) }
        2 -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        3 -> ColorMatrix(
            floatArrayOf(
                1.10f, 0f, 0f, 0f, 0f,
                0f, 1.00f, 0f, 0f, 0f,
                0f, 0f, 0.88f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        4 -> ColorMatrix(
            floatArrayOf(
                0.90f, 0f, 0f, 0f, 0f,
                0f, 1.00f, 0f, 0f, 0f,
                0f, 0f, 1.12f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        else -> null
    }
}
