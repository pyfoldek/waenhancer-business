package com.wmods.wppenhacer.xposed.features.yolo

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.wmods.wppenhacer.xposed.utils.Springs
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The parts of the Yolo apps (their `design` module: Badge, Tile, Line, Chip, BigButton, Field) built from plain views. */
class YoloUi(val activity: Activity, val palette: YologramPalette, private val corners: Float) {

    fun dp(value: Float) = (value * activity.resources.displayMetrics.density).toInt()

    fun plate(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius * corners).toFloat()
    }

    fun text(value: CharSequence, size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    fun row() = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }

    fun icon(id: Int, color: Int) = ImageView(activity).apply {
        setImageDrawable(activity.getDrawable(id)?.mutate())
        imageTintList = ColorStateList.valueOf(color)
    }

    /** An icon in its rounded square. */
    fun badge(id: Int, size: Float = 44f, color: Int = palette.primaryContainer, ink: Int = palette.onPrimaryContainer) =
        FrameLayout(activity).apply {
            background = plate(color, size * 0.32f)
            val inner = dp(size * 0.55f)
            addView(icon(id, ink), FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
            minimumWidth = dp(size)
            minimumHeight = dp(size)
        }

    /** One of a pair of tiles; it lights up when it is on. */
    fun tile(id: Int, title: String, sub: String, on: Boolean, action: () -> Unit) = column().apply {
        val ink = if (on) palette.onPrimary else palette.onSurface
        background = plate(if (on) palette.primary else palette.surfaceHigh, 28f)
        setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        addView(
            if (on) badge(id, 44f, palette.onPrimary, palette.primary) else badge(id),
            LinearLayout.LayoutParams(dp(44f), dp(44f))
        )
        addView(text(title, 18f, ink, true).apply { setPadding(0, dp(12f), 0, 0) })
        addView(text(sub, 13.5f, if (on) palette.onPrimary else palette.onSurfaceVariant).apply {
            maxLines = 2
            minLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        contentDescription = "$title. $sub"
        press(this, action)
    }

    /** A row of a group: an icon on its square, a title and a line under it. */
    fun line(id: Int, title: String, sub: String?, end: View? = null, action: (() -> Unit)?) = row().apply {
        minimumHeight = dp(72f)
        setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
        addView(badge(id), LinearLayout.LayoutParams(dp(44f), dp(44f)))
        addView(column().apply {
            setPadding(dp(16f), 0, dp(8f), 0)
            addView(text(title, 17f, palette.onSurface, true).apply {
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            })
            if (sub != null) addView(text(sub, 14f, palette.onSurfaceVariant))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (end != null) addView(end)
        if (action != null) press(this, action)
    }

    /** Rows that belong together on one large card. */
    fun group(vararg rows: View) = column().apply {
        background = plate(palette.surfaceHigh, 28f)
        setPadding(0, dp(6f), 0, dp(6f))
        for (row in rows) addView(row)
    }

    fun heading(value: String) = text(value, 15f, palette.primary, true).apply {
        setPadding(dp(16f), dp(20f), 0, dp(8f))
    }

    fun chips(names: List<String>, chosen: Int, action: (Int) -> Unit) = row().apply {
        for ((i, name) in names.withIndex()) {
            val on = i == chosen
            addView(text(name, 14.5f, if (on) palette.onPrimary else palette.onSurface, true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minHeight = dp(52f)
                setPadding(dp(6f), 0, dp(6f), 0)
                // What is chosen becomes rounder.
                background = plate(if (on) palette.primary else palette.surfaceHigh, if (on) 26f else 16f)
                isSelected = on
                press(this) { action(i) }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(6f) })
        }
    }

    fun switch(on: Boolean): View = object : View(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val h = height.toFloat()
            paint.color = if (on) palette.primary else palette.surfaceHighest
            canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, paint)
            paint.color = if (on) palette.onPrimary else palette.outline
            canvas.drawCircle(if (on) width - h / 2 else h / 2, h / 2, h * if (on) 0.38f else 0.29f, paint)
        }
    }.apply { layoutParams = LinearLayout.LayoutParams(dp(54f), dp(34f)) }

    fun button(title: String, quiet: Boolean = false, action: () -> Unit) =
        text(title, 16f, if (quiet) palette.onSecondaryContainer else palette.onPrimary, true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(60f)
            background = plate(if (quiet) palette.secondaryContainer else palette.primary, 24f)
            press(this, action)
        }

    fun field(value: String, hintText: String) = EditText(activity).apply {
        setText(value)
        setSelection(value.length)
        hint = hintText
        textSize = 17f
        minLines = 3
        maxLines = 8
        gravity = Gravity.TOP
        setTextColor(palette.onSurface)
        setHintTextColor(palette.onSurfaceVariant)
        background = plate(palette.surfaceHigh, 22f)
        setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
    }

    /** Gives way under the finger and springs back. */
    fun press(view: View, action: () -> Unit) {
        view.isClickable = true
        view.isFocusable = true
        view.setOnClickListener { action() }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> Springs.press(v, true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> Springs.press(v, false)
            }
            false
        }
    }

    fun gap(height: Float) = View(activity).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(height)) }

    fun pair(first: View, second: View) = LinearLayout(activity).apply {
        addView(first, LinearLayout.LayoutParams(0, -1, 1f))
        addView(second, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(8f) })
    }

    /** The flower the Yolo apps have on their status cards. */
    class Flower(private val color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()

        override fun draw(canvas: Canvas) {
            val radius = min(bounds.width(), bounds.height()) / 2f
            path.rewind()
            for (i in 0..STEPS) {
                val angle = 2 * PI * i / STEPS
                val r = radius * (0.9 + 0.1 * cos(8 * angle))
                val x = bounds.exactCenterX() + (r * cos(angle)).toFloat()
                val y = bounds.exactCenterY() + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT

        private companion object {
            const val STEPS = 240
        }
    }
}

/** A sheet from the bottom edge. Its pages take each other's place; Back leads to the first one. */
class YoloSheet(val activity: Activity, private val makeUi: () -> YoloUi) {

    val dialog = object : Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar) {
        @Deprecated("Deprecated in Java")
        override fun onBackPressed() {
            val back = onBack
            if (back != null) back() else dismiss()
        }
    }
    var onBack: (() -> Unit)? = null
    private var shown = false

    fun page(title: String, back: (() -> Unit)? = null, fill: LinearLayout.(YoloUi) -> Unit) {
        onBack = back
        dialog.setContentView(build(makeUi(), title, fill).also { it.post(it::requestApplyInsets) })
        if (shown) return
        shown = true
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(-1, -1)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.5f)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
    }

    fun build(ui: YoloUi, title: String, fill: LinearLayout.(YoloUi) -> Unit): View {
        val content = ui.column().apply {
            setPadding(ui.dp(16f), ui.dp(12f), ui.dp(16f), ui.dp(20f))
            addView(View(activity).apply { background = ui.plate(ui.palette.outline, 2f) },
                LinearLayout.LayoutParams(ui.dp(36f), ui.dp(4f)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(ui.text(title, 32f, ui.palette.onSurface, true).apply {
                setPadding(ui.dp(4f), ui.dp(16f), 0, ui.dp(14f))
            })
            fill(ui)
        }
        val sheet = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            background = ui.plate(ui.palette.surfaceContainer, 32f).apply {
                val r = cornerRadius
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            clipToOutline = true
            isClickable = true
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        return FrameLayout(activity).apply {
            addView(sheet, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { topMargin = ui.dp(56f) })
            setOnClickListener { dialog.dismiss() }
            setOnApplyWindowInsetsListener { _, insets ->
                @Suppress("DEPRECATION")
                content.setPadding(
                    content.paddingLeft, content.paddingTop, content.paddingRight,
                    ui.dp(20f) + insets.systemWindowInsetBottom
                )
                insets
            }
            if (!shown) Springs.slideIn(sheet, 0f, ui.dp(260f).toFloat())
        }
    }
}
