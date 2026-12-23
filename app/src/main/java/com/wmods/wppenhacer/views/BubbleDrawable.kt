package com.wmods.wppenhacer.views

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import kotlin.math.min

/** A message bubble as in Yologram: big round corners, and a small one where WhatsApp has the tail. */
class BubbleDrawable(private val body: Body, color: Int, density: Float) : Drawable() {

    /** What WhatsApp's own bubble looks like: the room around its body and the side of its tail. */
    class Body(
        val insets: Rect,
        val padding: Rect?,
        val minWidth: Int,
        val minHeight: Int,
        val tailLeft: Boolean,
        val tailRight: Boolean
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val path = Path()
    private val rect = RectF()
    private val big = BIG_RADIUS_DP * density
    private val small = SMALL_RADIUS_DP * density

    override fun onBoundsChange(bounds: Rect) {
        rect.set(
            bounds.left + body.insets.left.toFloat(),
            bounds.top + body.insets.top.toFloat(),
            bounds.right - body.insets.right.toFloat(),
            bounds.bottom - body.insets.bottom.toFloat()
        )
        path.rewind()
        if (rect.width() <= 0 || rect.height() <= 0) return
        val round = min(big, min(rect.width(), rect.height()) / 2)
        val sharp = min(small, round)
        val topLeft = if (body.tailLeft) sharp else round
        val topRight = if (body.tailRight) sharp else round
        path.addRoundRect(
            rect,
            floatArrayOf(topLeft, topLeft, topRight, topRight, round, round, round, round),
            Path.Direction.CW
        )
    }

    override fun draw(canvas: Canvas) = canvas.drawPath(path, paint)

    override fun getPadding(padding: Rect): Boolean {
        padding.set(body.padding ?: return super.getPadding(padding))
        return true
    }

    override fun getIntrinsicWidth() = body.minWidth
    override fun getIntrinsicHeight() = body.minHeight

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        private const val BIG_RADIUS_DP = 24f
        private const val SMALL_RADIUS_DP = 6f

        /** Draws WhatsApp's bubble once and looks where its body ends; null when there is nothing to see. */
        fun measure(stock: Drawable, density: Float): Body? {
            val width = maxOf(stock.intrinsicWidth * 2, (96 * density).toInt())
            val height = maxOf(stock.intrinsicHeight * 2, (72 * density).toInt())
            val bitmap = createBitmap(width, height)
            val old = stock.copyBounds()
            val pixels = IntArray(width * height)
            try {
                stock.setBounds(0, 0, width, height)
                stock.draw(Canvas(bitmap))
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            } finally {
                stock.bounds = old
                bitmap.recycle()
            }

            // The shadow is lighter than this, so it does not count as the body.
            fun solid(x: Int, y: Int) = pixels[y * width + x] ushr 24 >= 128
            val middleX = width / 2
            val middleY = height / 2
            if (!solid(middleX, middleY)) return null
            val left = (0 until width).first { solid(it, middleY) }
            val right = (width - 1 downTo 0).first { solid(it, middleY) }
            val top = (0 until height).first { solid(middleX, it) }
            val bottom = (height - 1 downTo 0).first { solid(middleX, it) }

            val tailRows = top until min(height, top + (8 * density).toInt())
            val margin = (2 * density).toInt()
            val padding = Rect()
            return Body(
                insets = Rect(left, top, width - 1 - right, height - 1 - bottom),
                padding = padding.takeIf { stock.getPadding(it) },
                minWidth = stock.intrinsicWidth,
                minHeight = stock.intrinsicHeight,
                tailLeft = tailRows.any { y -> (0 until left - margin).any { solid(it, y) } },
                tailRight = tailRows.any { y -> (right + margin + 1 until width).any { solid(it, y) } }
            )
        }
    }
}
