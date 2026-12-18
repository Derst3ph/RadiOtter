package com.ounben.amaradio.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Station artwork for the car display. Android Auto fixes the layout, but it takes the screen
 * background from the artwork, so a RadiOtter backdrop colours the whole player.
 */
object CarArtwork {
    private const val SIZE = 480
    private const val CENTER = SIZE / 2f

    /** [waves] adds the broadcast arcs of the RadiOtter logo; leave them out on small tiles. */
    fun style(logo: Bitmap, waves: Boolean): Bitmap {
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val size = SIZE.toFloat()

        paint.shader = LinearGradient(0f, 0f, 0f, size,
            Color.rgb(48, 30, 120), Color.rgb(11, 9, 32), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size, size, paint)
        glow(canvas, size, 0f, Color.argb(150, 123, 77, 255))
        glow(canvas, 0f, size, Color.argb(90, 76, 224, 255))
        glow(canvas, size, size, Color.argb(70, 255, 184, 28))

        val half = if (waves) 140f else 196f
        val plate = RectF(CENTER - half, CENTER - half, CENTER + half, CENTER + half)
        val radius = half * 0.22f

        // Soft shadow, then the logo clipped to rounded corners, then a glass edge.
        paint.shader = null
        paint.color = Color.WHITE
        paint.setShadowLayer(28f, 0f, 14f, Color.argb(170, 0, 0, 0))
        canvas.drawRoundRect(plate, radius, radius, paint)
        paint.clearShadowLayer()

        val inner = RectF(plate).apply { inset(10f, 10f) }
        val scale = minOf(inner.width() / logo.width, inner.height() / logo.height)
        val width = logo.width * scale
        val height = logo.height * scale
        canvas.drawBitmap(logo, null,
            RectF(CENTER - width / 2, CENTER - height / 2, CENTER + width / 2, CENTER + height / 2), paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.argb(150, 255, 255, 255)
        canvas.drawRoundRect(plate, radius, radius, paint)

        if (waves) {
            paint.strokeWidth = 12f
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = Color.rgb(76, 224, 255)
            for (arc in floatArrayOf(178f, 214f)) {
                val oval = RectF(CENTER - arc, CENTER - arc, CENTER + arc, CENTER + arc)
                canvas.drawArc(oval, -32f, 64f, false, paint)
                canvas.drawArc(oval, 148f, 64f, false, paint)
            }
        }
        return result
    }

    private fun glow(canvas: Canvas, x: Float, y: Float, color: Int) {
        val paint = Paint()
        paint.shader = RadialGradient(x, y, SIZE * 0.75f, color, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
    }
}
