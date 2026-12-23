package com.wmods.wppenhacer.xposed.features.customization

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.NinePatchDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.AbsListView
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.views.PlateDrawable
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.ViewHookDispatcher
import com.wmods.wppenhacer.xposed.core.components.FMessageWpp
import com.wmods.wppenhacer.xposed.features.listeners.ConversationItemListener
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Springs
import com.wmods.wppenhacer.xposed.utils.Utils
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * The look of Yologram on WhatsApp's own screens: chats are separate round cards, the tab bar, the search field and the
 * message field are pills, toolbar buttons are circles, and everything that can be tapped sinks on a spring.
 *
 * The views are found by their resource names. A name WhatsApp has dropped leaves that one place as it was.
 * Colours come from [CustomThemeV2], bubbles from [BubbleColors].
 */
class YologramStyle(loader: ClassLoader, preferences: SharedPreferences) : Feature(loader, preferences) {

    private val onAttach = HashMap<Int, (View) -> Unit>()
    private val backgrounds = HashMap<Int, (View, Drawable?) -> Drawable?>()
    private val missing = ArrayList<String>()

    private var toolbarId = 0

    /** With colours of the user's own only the shapes are ours, so plates take a neutral tone of the current theme. */
    private val palette: YologramPalette
        get() = DesignUtils.yologramPalette() ?: YologramPalette.of(DesignUtils.isNightMode())

    override fun doHook() {
        if (!DesignUtils.isYologramStyle(xprefs)) return

        styleHome()
        styleConversation()
        styleDialogs()
        if (missing.isNotEmpty()) log("Not in this WhatsApp: ${missing.joinToString()}")

        val infoCard = runCatching { classLoader.loadClass("com.whatsapp.ui.coreui.InfoCard") }.getOrNull()
        ViewHookDispatcher.onAttachedToWindow(this) { view ->
            onAttach[view.id]?.invoke(view)
            if (infoCard?.isInstance(view) == true) clip(view) { width, height, outline ->
                outline.setRoundRect(rowRect(view, width, height), dp(view, BUBBLE_RADIUS))
            }
            if (view is ImageButton && isToolbarButton(view)) applyBackground(view, ::circle)
        }
        hookBackgrounds()
        hookPresses()
        springNewMessages()
    }

    override fun getPluginName() = "Yologram Style"

    // Screens

    private fun styleHome() {
        toolbarId = id("toolbar")
        attach("menuitem_overflow") { if (isToolbarButton(it)) applyBackground(it, ::circle) }

        val row = id("contact_row_container")
        background("contact_row_container") { view, stock ->
            PlateDrawable(stock, palette.surfaceHigh, true, rowShape(view))
        }
        attach("contact_row_container") { view ->
            applyBackground(view, backgrounds.getValue(row))
            clip(view) { width, height, outline -> outline.setRoundRect(rowRect(view, width, height), dp(view, ROW_RADIUS)) }
            addPadding(view, start = 8f, end = 4f)
            enter(view)
        }

        background("search_bar_inner_layout") { view, stock ->
            PlateDrawable(stock, palette.surfaceHigh, false, pill(view))
        }

        for (name in arrayOf("fab", "extended_mini_fab")) attach(name) { view ->
            view.post { if (view.scaleX == 1f) Springs.popIn(view, 0.6f) }
        }

        if (!xprefs.getBoolean("floating_bottom_bar", false) &&
            !xprefs.getBoolean("native_floating_navigation", false)
        ) styleTabs()
    }

    private fun styleTabs() {
        val bar = id("bottom_nav")
        // The pill leaves out the padding under the tabs, which is where the system bar lies.
        background("bottom_nav") { view, stock ->
            PlateDrawable(stock, palette.surfaceHigh, false) { bounds, out ->
                out.set(bounds)
                out.inset(dp(view, 12f), 0f)
                out.top += dp(view, 4f)
                out.bottom -= max(dp(view, 4f), view.paddingBottom.toFloat())
                min(dp(view, 36f), out.height() / 2)
            }
        }
        attach("bottom_nav") { view ->
            applyBackground(view, backgrounds.getValue(bar))
            addPadding(view, start = 18f, end = 18f)
            colorSelectedTab(view)
        }
        attach("bottom_nav_divider") { it.alpha = 0f }
        background("nav_phoenix_rounded_background_container") { _, _ -> null }
    }

    private fun colorSelectedTab(bar: View) {
        if (DesignUtils.yologramPalette() == null) return
        runCatching {
            bar.javaClass.getMethod("setItemActiveIndicatorColor", ColorStateList::class.java)
                .invoke(bar, ColorStateList.valueOf(palette.secondaryContainer))
        }.onFailure { logDebug("Unable to color the selected tab", it) }
    }

    private fun styleConversation() {
        background("input_layout") { view, stock ->
            PlateDrawable(stock, palette.surfaceContainer, false) { bounds, out ->
                out.set(bounds)
                min(dp(view, 26f), out.height() / 2)
            }
        }
        if (DesignUtils.yologramPalette() != null) {
            for (name in arrayOf("conversation_entry_action_button", "send_container")) background(name) { view, stock ->
                // The button consists of two views and only one of them has the circle.
                if (stock == null) null
                else PlateDrawable(stock, palette.primary, false, pill(view))
            }
            for (name in arrayOf("voice_note_btn", "send")) attach(name) { view ->
                // Without the circle behind it the dark icon would be lost on a dark panel.
                view.post { tint(view, if (liesOnPlate(view)) palette.onPrimary else palette.primary) }
            }
            for (name in arrayOf("emoji_picker_btn", "input_attach_button", "camera_btn")) attach(name) {
                tint(it, palette.onSurfaceVariant)
            }
        }
        background("conversation_row_date_divider") { view, stock ->
            if (stock == null) null
            else PlateDrawable(stock, palette.surfaceHighest, false) { bounds, out ->
                out.set(bounds)
                out.inset(0f, dp(view, 2f))
                out.height() / 2
            }
        }
        for (name in arrayOf("media_container", "media_container_wrapper")) attach(name) { view ->
            // A square photo would stick out of the round bubble; the full-screen viewer has no bubble.
            if (isInMessageList(view)) clip(view) { width, height, outline -> outline.setRoundRect(0, 0, width, height, dp(view, BUBBLE_RADIUS)) }
        }
    }

    private fun styleDialogs() {
        attach("design_bottom_sheet") { view ->
            clip(view) { width, height, outline ->
                val radius = dp(view, DIALOG_RADIUS)
                outline.setRoundRect(0, 0, width, height + radius.toInt(), radius)
            }
        }
        attach("parentPanel") { view ->
            val window = view.rootView
            (window.background as? InsetDrawable)?.drawable = rounded(palette.surfaceHigh, dp(view, DIALOG_RADIUS))
            Springs.popIn(window, 0.88f)
        }
        PopupWindow::class.java.resolve().firstMethod {
            name = "setBackgroundDrawable"
            parameters(Drawable::class)
        }.hook {
            before {
                val stock = args[0] as? Drawable ?: return@before
                if (stock !is NinePatchDrawable && stock !is GradientDrawable && stock !is InsetDrawable) return@before
                val radius = MENU_RADIUS * Utils.application.resources.displayMetrics.density
                args[0] = PlateDrawable(stock, palette.surfaceHigh, false) { bounds, out ->
                    out.set(bounds)
                    radius
                }
            }
        }
    }

    // Shapes

    private fun rowRect(view: View, width: Int, height: Int): Rect {
        val x = dp(view, 8f).toInt()
        val y = dp(view, 2f).toInt()
        return Rect(x, y, width - x, height - y)
    }

    private fun rowShape(view: View) = PlateDrawable.Shape { bounds, out ->
        out.set(rowRect(view, bounds.width(), bounds.height()))
        dp(view, ROW_RADIUS)
    }

    private fun pill(view: View) = PlateDrawable.Shape { bounds, out ->
        out.set(bounds)
        min(view.width, view.height) / 2f
    }

    /** A 40dp circle under the icon; a button that is wider than that gets a pill. */
    private fun circle(view: View, stock: Drawable?): Drawable? =
        PlateDrawable(stock, palette.surfaceHigh, true) { bounds, out ->
            val height = min(dp(view, 40f), min(bounds.width(), bounds.height()) - dp(view, 2f))
            val width = if (bounds.width() > dp(view, 56f)) bounds.width() - dp(view, 8f) else height
            circleRect(bounds, width, height, out)
            height / 2
        }

    private fun circleRect(bounds: Rect, width: Float, height: Float, out: RectF) {
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        out.set(x - width / 2, y - height / 2, x + width / 2, y + height / 2)
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun clip(view: View, outline: (width: Int, height: Int, out: Outline) -> Unit) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, out: Outline) = outline(view.width, view.height, out)
        }
        view.clipToOutline = true
    }

    private fun addPadding(view: View, start: Float, end: Float) {
        if (view.getTag(R.id.yologram_padded) != null) return
        view.setTag(R.id.yologram_padded, true)
        view.setPaddingRelative(
            view.paddingStart + dp(view, start).toInt(), view.paddingTop,
            view.paddingEnd + dp(view, end).toInt(), view.paddingBottom
        )
    }

    private fun tint(view: View, color: Int) {
        (view as? ImageView)?.imageTintList = ColorStateList.valueOf(color)
    }

    private fun parents(view: View) = generateSequence(view.parent) { it.parent }

    private fun isInMessageList(view: View) = parents(view).take(10).any { it is AbsListView }

    private fun liesOnPlate(view: View) = parents(view).take(3).any { (it as? View)?.background is PlateDrawable }

    private fun isToolbarButton(view: View) =
        toolbarId > 0 && parents(view).take(4).any { (it as? View)?.id == toolbarId }

    // Backgrounds: WhatsApp sets them again whenever it binds a row or moves the focus.

    private fun applyBackground(view: View, style: (View, Drawable?) -> Drawable?) {
        val stock = view.background
        if (stock is PlateDrawable) return
        val styled = style(view, stock)
        view.background = styled
        // Leaving the view has cut the old background off from redraws, so the plate takes it over once more.
        if (styled is PlateDrawable) styled.drawable = stock
    }

    private fun hookBackgrounds() {
        View::class.java.resolve().firstMethod {
            name = "setBackgroundDrawable"
            parameters(Drawable::class)
        }.hook {
            before {
                val view = instance as View
                val style = backgrounds[view.id] ?: return@before
                val stock = args[0] as? Drawable
                if (stock is PlateDrawable) return@before
                runCatching { style(view, stock) }.onSuccess { args[0] = it }.onFailure { logDebug(it) }
            }
        }
    }

    // Springs

    private fun hookPresses() {
        View::class.java.resolve().firstMethod {
            name = "setPressed"
            parameters(Boolean::class)
        }.hook {
            after {
                val view = instance as View
                val pressed = args[0] as Boolean
                if (!pressed || canSink(view)) Springs.press(view, pressed)
            }
        }
    }

    private fun canSink(view: View): Boolean {
        if (!view.isClickable || view.width <= 0 || view.height > dp(view, 160f)) return false
        if (view is EditText || view is SeekBar || view.parent is AbsListView) return false
        // Text with links reports a press for every tap on it.
        if (view is TextView && view.movementMethod != null) return false
        // Somebody else is scaling it already.
        return view.scaleX == 1f || Springs.isTracked(view)
    }

    /** The first screenful of a list rises into place, one row after another. */
    private fun enter(row: View) {
        val list = row.parent as? ViewGroup ?: return
        val now = SystemClock.uptimeMillis()
        val shown = list.getTag(R.id.yologram_list_shown) as? Long
            ?: now.also { list.setTag(R.id.yologram_list_shown, it) }
        if (now - shown > LIST_ENTRANCE_MS) return
        Springs.slideIn(row, 0f, dp(row, 40f), delay = 28L * list.indexOfChild(row).coerceIn(0, 10))
    }

    private fun springNewMessages() {
        val seen = ConcurrentHashMap.newKeySet<String>()
        ConversationItemListener.addListener(object : ConversationItemListener.OnConversationItemListener {
            override fun onItemBind(fMessage: FMessageWpp, viewGroup: ViewGroup) {
                if (System.currentTimeMillis() - fMessage.timeStamp !in 0..NEW_MESSAGE_MS) return
                val key = fMessage.key
                if (!seen.add(key.messageID)) return
                val side = if (key.isFromMe) 1 else -1
                Springs.slideIn(viewGroup, side * dp(viewGroup, 48f), dp(viewGroup, 24f))
            }

            // A tick or a reaction is not a new message.
            override fun onItemUpdate(fMessage: FMessageWpp, viewGroup: ViewGroup, updateType: Int) = Unit
        })
    }

    // Lookup

    private fun id(name: String): Int = Utils.getID(name, "id")

    private fun attach(name: String, action: (View) -> Unit) {
        val id = id(name)
        if (id > 0) onAttach[id] = { view ->
            runCatching { action(view) }.onFailure {
                // One broken place must not take the others down, nor fill the log on every attach.
                onAttach[id] = {}
                log(it)
            }
        } else missing += name
    }

    private fun background(name: String, style: (View, Drawable?) -> Drawable?) {
        val id = id(name)
        if (id <= 0) {
            missing += name
            return
        }
        backgrounds[id] = style
        if (id !in onAttach) attach(name) { applyBackground(it, style) }
    }

    private fun dp(view: View, value: Float) = value * view.resources.displayMetrics.density

    private companion object {
        const val ROW_RADIUS = 22f
        const val BUBBLE_RADIUS = 24f
        const val DIALOG_RADIUS = 28f
        const val MENU_RADIUS = 20f
        const val LIST_ENTRANCE_MS = 450L
        const val NEW_MESSAGE_MS = 5000L
    }
}
