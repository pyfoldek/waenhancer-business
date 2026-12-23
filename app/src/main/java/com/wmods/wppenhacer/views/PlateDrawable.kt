package com.wmods.wppenhacer.views

import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper

/**
 * A rounded plate behind (or instead of) the background a view had. The view keeps the padding, the ripple and the
 * selection colour that came with [stock].
 */
class PlateDrawable(
    stock: Drawable?,
    private val color: () -> Int,
    private val keepStock: Boolean,
    private val shape: Shape
) : DrawableWrapper(stock) {

    fun interface Shape {
        /** Puts the plate into [out] and returns its corner radius. */
        fun measure(bounds: Rect, out: RectF): Float
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val rounded = Rect()

    override fun draw(canvas: Canvas) {
        val radius = shape.measure(bounds, rect)
        paint.color = color()
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (keepStock) super.draw(canvas)
    }

    override fun getOutline(outline: Outline) {
        val radius = shape.measure(bounds, rect)
        rect.round(rounded)
        outline.setRoundRect(rounded, radius)
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
