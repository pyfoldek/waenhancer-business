package com.wmods.wppenhacer.xposed.utils

import android.animation.ValueAnimator
import android.os.Looper
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import com.wmods.wppenhacer.R

/**
 * Yologram's touch and state springs. They keep their speed when the target changes half-way, so a quick second tap
 * never jumps. Everything stands still when animations are off in the system settings.
 */
object Springs {

    private val SCALE = object : FloatPropertyCompat<View>("scale") {
        override fun getValue(view: View) = view.scaleX
        override fun setValue(view: View, value: Float) {
            view.scaleX = value
            view.scaleY = value
        }
    }

    fun enabled() = ValueAnimator.areAnimatorsEnabled()

    fun isTracked(view: View) = view.getTag(R.id.yologram_spring) != null

    private fun scale(view: View): SpringAnimation =
        view.getTag(R.id.yologram_spring) as? SpringAnimation
            ?: SpringAnimation(view, SCALE, 1f).apply {
                minimumVisibleChange = 0.0005f
                view.setTag(R.id.yologram_spring, this)
            }

    /** Sinks a view under the finger by about 5dp on each side, whatever its width, and lets it bounce back. */
    fun press(view: View, pressed: Boolean) {
        if (!pressed && !isTracked(view)) return
        if (!enabled()) return
        val inset = 10f * view.resources.displayMetrics.density
        val sunk = (1f - inset / view.width.coerceAtLeast(1)).coerceIn(0.88f, 0.98f)
        val animation = scale(view)
        animation.spring.setStiffness(if (pressed) 900f else 420f).setDampingRatio(if (pressed) 1f else 0.5f)
        animation.animateToFinalPosition(if (pressed) sunk else 1f)
    }

    /** Grows a view from the given scale to its full size with a small overshoot. */
    fun popIn(view: View, from: Float) {
        if (!enabled()) return
        val animation = scale(view)
        animation.cancel()
        SCALE.setValue(view, from)
        animation.spring.setStiffness(420f).setDampingRatio(0.55f)
        animation.animateToFinalPosition(1f)
    }

    /** Fades a view in while it slides from the given offset to its place. */
    fun slideIn(view: View, fromX: Float, fromY: Float, delay: Long = 0) {
        // Rows can be prepared on other threads, where springs do not run.
        if (!enabled() || Looper.myLooper() != Looper.getMainLooper()) return
        view.translationX = fromX
        view.translationY = fromY
        view.alpha = 0f
        view.animate().alpha(1f).setStartDelay(delay).setDuration(180).start()
        val start = Runnable {
            settle(view, DynamicAnimation.TRANSLATION_X, fromX)
            settle(view, DynamicAnimation.TRANSLATION_Y, fromY)
        }
        if (delay == 0L) start.run() else view.postDelayed(start, delay)
    }

    private fun settle(view: View, property: DynamicAnimation.ViewProperty, from: Float) {
        if (from == 0f) return
        SpringAnimation(view, property, 0f).apply {
            spring.setStiffness(380f).setDampingRatio(0.72f)
            start()
        }
    }
}
