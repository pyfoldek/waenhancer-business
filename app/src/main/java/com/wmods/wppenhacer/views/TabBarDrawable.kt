package com.wmods.wppenhacer.views

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.core.view.children
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.wmods.wppenhacer.xposed.utils.Springs
import kotlin.math.abs
import kotlin.math.max

/** Yologram's tab bar: a floating pill and a second one that stretches over to the chosen tab, icon and label together. */
class TabBarDrawable(private val bar: View, color: Int, selectedColor: Int) : Drawable(),
    ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {

    private val density = bar.resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = selectedColor }
    private val pill = RectF()
    private val left = Edge()
    private val right = Edge()

    init {
        bar.addOnAttachStateChangeListener(this)
        if (bar.isAttachedToWindow) onViewAttachedToWindow(bar)
    }

    override fun onViewAttachedToWindow(view: View) = view.viewTreeObserver.addOnPreDrawListener(this)

    override fun onViewDetachedFromWindow(view: View) = view.viewTreeObserver.removeOnPreDrawListener(this)

    override fun onPreDraw(): Boolean {
        val tab = selectedTab() ?: return true
        var start = 0f
        var parent: View? = tab
        while (parent != null && parent !== bar) {
            start += parent.left
            parent = parent.parent as? View
        }
        val end = start + tab.width
        if (end <= start || (start == left.target && end == right.target)) return true
        // The edge in front runs ahead of the one behind, so the pill stretches on its way.
        val forward = start > left.target
        left.moveTo(start, if (forward) SLOW else FAST)
        right.moveTo(end, if (forward) FAST else SLOW)
        bar.invalidate()
        return true
    }

    private fun selectedTab(): View? {
        val tabs = (bar as? ViewGroup)?.children?.firstOrNull { it is ViewGroup && it.childCount > 1 } as? ViewGroup
        return tabs?.children?.firstOrNull { it.isSelected && it.visibility == View.VISIBLE }
    }

    private fun measurePill() {
        pill.set(bounds)
        pill.inset(SIDE * density, GAP * density)
        // The padding under the tabs is where the system bar lies.
        pill.bottom = bounds.bottom - max(GAP * density, bar.paddingBottom.toFloat())
    }

    override fun draw(canvas: Canvas) {
        measurePill()
        canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, barPaint)
        if (right.value <= left.value) return
        val inset = INNER * density
        val radius = pill.height() / 2 - inset
        canvas.drawRoundRect(
            max(left.value, pill.left + inset), pill.top + inset,
            minOf(right.value, pill.right - inset), pill.bottom - inset, radius, radius, selectedPaint
        )
    }

    override fun getOutline(outline: Outline) {
        measurePill()
        outline.setRoundRect(
            pill.left.toInt(), pill.top.toInt(), pill.right.toInt(), pill.bottom.toInt(), pill.height() / 2
        )
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private inner class Edge {
        var target = -1f
        var value = 0f
        private val spring = SpringAnimation(FloatValueHolder()).apply {
            minimumVisibleChange = 0.5f
            spring = SpringForce().setDampingRatio(0.72f)
            addUpdateListener { _, current, _ ->
                value = current
                bar.invalidate()
            }
        }

        fun moveTo(next: Float, stiffness: Float) {
            val first = target < 0f
            target = next
            if (first || !Springs.enabled()) {
                spring.cancel()
                value = next
                return
            }
            if (!spring.isRunning && abs(value - next) > 0f) spring.setStartValue(value)
            spring.spring.stiffness = stiffness
            spring.animateToFinalPosition(next)
        }
    }

    private companion object {
        const val SIDE = 15f
        const val GAP = 6f
        const val INNER = 4f
        const val FAST = 620f
        const val SLOW = 300f
    }
}
