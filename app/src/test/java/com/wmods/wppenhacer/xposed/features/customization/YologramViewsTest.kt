package com.wmods.wppenhacer.xposed.features.customization

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.wmods.wppenhacer.views.PlateDrawable
import com.wmods.wppenhacer.views.TabBarDrawable
import com.wmods.wppenhacer.xposed.core.FeatureLoader
import com.wmods.wppenhacer.xposed.features.yolo.YoloPanel
import com.wmods.wppenhacer.xposed.features.yolo.YoloSheet
import com.wmods.wppenhacer.xposed.features.yolo.YoloTemplates
import com.wmods.wppenhacer.xposed.features.yolo.YoloUi
import com.wmods.wppenhacer.xposed.utils.YoloLook
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Styles a mock with the nesting and names of WhatsApp 2.26.38 and draws it into app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-w360dp-h780dp-xhdpi")
class YologramViewsTest {

    private val ids = HashMap<String, Int>()
    private val errors = ArrayList<Any>()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun id(name: String) = ids.getOrPut(name) { 0x7f100000 + ids.size }
    private fun dp(value: Int) = value * 2

    @Test
    fun homeScreen() {
        for (night in listOf(true, false)) {
            val palette = YologramPalette.of(night)
            val home = home(palette)
            show(home, palette, "home-${if (night) "dark" else "light"}")

            val row = home.findViewById<View>(id("contact_row_container"))
            assertTrue(row.background is PlateDrawable)
            val bar = home.findViewById<View>(id("bottom_nav"))
            assertTrue(bar.background is TabBarDrawable)
            // The pages reach the bottom of the screen, under the bar.
            val pages = home.findViewById<View>(id("pager_holder"))
            assertEquals(home.height, pages.bottom)
            assertTrue(home.findViewById<View>(id("list")).paddingBottom >= dp(92))
            assertEquals(emptyList<Any>(), errors)
        }
    }

    @Test
    fun panel() {
        FeatureLoader.mApp = activity.application
        for (night in listOf(true, false)) {
            val ui = YoloUi(activity, YologramPalette.of(night), 1f)
            val panel = YoloPanel(activity)
            val name = if (night) "dark" else "light"
            draw(YoloSheet(activity) { ui }.build(ui, "Yolo") { with(panel) { home(ui) } }, "panel-$name")
            draw(YoloSheet(activity) { ui }.build(ui, "Внешний вид") { with(panel) { appearance(ui) } }, "look-$name")
        }
        assertEquals("Аня, привет! 10:00", YoloTemplates.fill("{имя}, привет! {time}", "Аня", "10:00", ""))
    }

    @Test
    fun chatScreen() {
        for (night in listOf(true, false)) {
            val palette = YologramPalette.of(night)
            show(chat(palette), palette, "chat-${if (night) "dark" else "light"}")
            assertEquals(emptyList<Any>(), errors)
        }
    }

    private fun show(root: View, palette: YologramPalette, name: String) {
        val views = YologramViews({ palette }, true, true, true, YoloLook(), ::id) { errors += it }
        activity.setContentView(root)
        fun visit(view: View) {
            views.attached(view)
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        visit(root)
        draw(root, name)
    }

    private fun draw(root: View, name: String) {
        activity.setContentView(root)
        repeat(3) {
            root.measure(exactly(720), exactly(1560))
            root.layout(0, 0, 720, 1560)
            root.viewTreeObserver.dispatchOnPreDraw()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        }
        val bitmap = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val file = File("build/screens/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

    // WhatsApp's views

    private fun home(p: YologramPalette) = column("conversation_list_view_host") {
        background = ColorDrawable(p.surface)
        add(FrameLayout(activity), -1, 0, 1f) {
            add(FrameLayout(activity), -1, -1) {
                id = this@YologramViewsTest.id("pager_holder")
                add(LinearLayout(activity), -1, -1) {
                    orientation = LinearLayout.VERTICAL
                    background = ColorDrawable(p.surface)
                    id = this@YologramViewsTest.id("list")
                    setPadding(0, dp(92), 0, 0)
                    add(FrameLayout(activity), -1, dp(56)) {
                        setPadding(dp(12), dp(4), dp(12), dp(4))
                        add(row(), -1, -1) {
                            id = this@YologramViewsTest.id("search_bar_inner_layout")
                            background = GradientDrawable().apply { setColor(p.surfaceHigh) }
                            add(text("Поиск", 16f, p.onSurfaceVariant), -2, -2) { setPadding(dp(56), 0, 0, 0) }
                        }
                    }
                    for (i in 0 until 9) add(chatRow(p, i), -1, dp(76))
                }
            }
            add(row(), -1, dp(92)) {
                id = this@YologramViewsTest.id("header")
                background = ColorDrawable(p.surface)
                setPadding(dp(20), dp(24), 0, 0)
                add(text("WhatsApp", 22f, p.primary), -2, -2)
            }
            addView(ImageButton(activity).apply {
                id = this@YologramViewsTest.id("fab")
                background = GradientDrawable().apply { setColor(p.primary) }
                setImageDrawable(dot(p.surface, 22))
            }, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(16), dp(16)) })
        }
        add(FrameLayout(activity), -1, dp(80)) {
            id = this@YologramViewsTest.id("bottom_nav_container")
            background = ColorDrawable(p.surface)
            add(Bar(activity), -1, -1) {
                id = this@YologramViewsTest.id("bottom_nav")
                add(row(), -1, -1) {
                    for ((i, name) in listOf("Чаты", "Обновления", "Сообщества", "Звонки").withIndex()) {
                        add(LinearLayout(activity), 0, -1, 1f) {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            isSelected = i == 0
                            add(ImageView(activity), dp(24), dp(24)) { setImageDrawable(dot(p.onSurfaceVariant, 24)) }
                            add(text(name, 12f, p.onSurfaceVariant), -2, -2)
                        }
                    }
                }
            }
        }
    }

    private fun chatRow(p: YologramPalette, index: Int) = row().apply {
        id = this@YologramViewsTest.id("contact_row_container")
        add(FrameLayout(activity), dp(72), -1) {
            add(FrameLayout(activity), dp(72), dp(68)) {
                id = this@YologramViewsTest.id("contact_selector")
                addView(ImageView(activity).apply { setImageDrawable(dot(Color.HSVToColor(floatArrayOf(index * 40f, .5f, .8f)), 52)) }, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER))
            }
            (getChildAt(0).layoutParams as FrameLayout.LayoutParams).gravity = Gravity.CENTER
        }
        add(LinearLayout(activity), 0, -2, 1f) {
            orientation = LinearLayout.VERTICAL
            add(text("Собеседник $index", 17f, p.onSurface), -2, -2) { id = this@YologramViewsTest.id("conversations_row_contact_name") }
            add(text("Последнее сообщение", 14f, p.onSurfaceVariant), -2, -2) { id = this@YologramViewsTest.id("single_msg_tv") }
        }
        if (index == 1) add(View(activity), dp(12), dp(12)) { id = this@YologramViewsTest.id("pin_indicator") }
        if (index < 3) add(text("${index + 2}", 12f, p.surface), dp(24), dp(24)) {
            id = this@YologramViewsTest.id("conversations_row_message_count")
            (this as TextView).gravity = Gravity.CENTER
            background = GradientDrawable()
        }
        setPadding(0, 0, dp(16), 0)
    }

    private fun chat(p: YologramPalette) = column("conversation_root_layout") {
        background = ColorDrawable(p.surface)
        add(row(), -1, dp(64)) {
            id = this@YologramViewsTest.id("toolbar")
            background = ColorDrawable(p.surfaceContainer)
            add(row(), 0, -1, 1f) {
                id = this@YologramViewsTest.id("custom_view")
                add(FrameLayout(activity), dp(48), -1) {
                    id = this@YologramViewsTest.id("whatsapp_toolbar_home")
                    addView(View(activity).apply { background = dot(p.onSurface, 18) }, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
                }
                add(ImageView(activity), dp(40), dp(40)) { setImageDrawable(dot(Color.GRAY, 36)) }
                add(text("Собеседник", 18f, p.onSurface), -2, -2) { setPadding(dp(8), 0, 0, 0) }
            }
            repeat(2) { add(ImageButton(activity), dp(48), dp(48)) { background = null; setImageDrawable(dot(p.onSurface, 18)) } }
        }
        add(FrameLayout(activity), -1, 0, 1f) {
            addView(text("Сегодня", 13f, p.onSurfaceVariant).apply {
                id = this@YologramViewsTest.id("conversation_row_date_divider")
                background = GradientDrawable()
                setPadding(dp(14), dp(6), dp(14), dp(6))
            }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.TOP))
        }
        add(row(), -1, dp(60)) {
            add(row(), 0, dp(48), 1f) {
                id = this@YologramViewsTest.id("input_layout")
                background = GradientDrawable()
                add(ImageButton(activity), dp(48), dp(48)) { id = this@YologramViewsTest.id("emoji_picker_btn"); background = null; setImageDrawable(dot(Color.GRAY, 22)) }
                add(text("Сообщение", 17f, p.onSurfaceVariant), -2, -2)
            }
            add(FrameLayout(activity), dp(48), dp(48)) {
                id = this@YologramViewsTest.id("send_container")
                background = GradientDrawable()
                add(ImageButton(activity), -1, -1) { id = this@YologramViewsTest.id("send"); background = null; setImageDrawable(dot(Color.WHITE, 22)) }
            }
        }
    }

    class Bar(context: Context) : FrameLayout(context) {
        fun setItemActiveIndicatorColor(@Suppress("UNUSED_PARAMETER") color: ColorStateList?) = Unit
        fun setItemTextColor(@Suppress("UNUSED_PARAMETER") color: ColorStateList?) = Unit
    }

    private fun dot(color: Int, size: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setSize(dp(size), dp(size))
    }

    private fun text(value: String, size: Float, color: Int) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun row() = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }

    private fun column(name: String, fill: LinearLayout.() -> Unit) = LinearLayout(activity).apply {
        id = this@YologramViewsTest.id(name)
        orientation = LinearLayout.VERTICAL
        fill()
    }

    private fun <T : View> ViewGroup.add(view: T, width: Int, height: Int, weight: Float = 0f, fill: T.() -> Unit = {}) {
        addView(view, if (this is LinearLayout) LinearLayout.LayoutParams(width, height, weight) else FrameLayout.LayoutParams(width, height))
        view.fill()
    }
}
