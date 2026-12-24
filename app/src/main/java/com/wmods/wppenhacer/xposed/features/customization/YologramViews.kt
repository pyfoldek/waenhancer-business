package com.wmods.wppenhacer.xposed.features.customization

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.AbsListView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.children
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.views.PlateDrawable
import com.wmods.wppenhacer.views.TabBarDrawable
import com.wmods.wppenhacer.xposed.utils.Springs
import com.wmods.wppenhacer.xposed.utils.YoloLook
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import kotlin.math.min

/**
 * Turns WhatsApp's views into Yologram's. The views are found by their resource names; a name WhatsApp has dropped
 * leaves that one place as it was.
 *
 * @param colors false when the user has colours of their own: then only the shapes are ours
 * @param tabs false when another feature draws the tab bar
 */
class YologramViews(
    private val palette: () -> YologramPalette,
    private val colors: Boolean,
    private val tabs: Boolean,
    private val homeBackground: Boolean,
    private val look: YoloLook,
    private val resolveId: (String) -> Int,
    private val report: (Any) -> Unit
) {
    private val onAttach = HashMap<Int, (View) -> Unit>()
    private val backgrounds = HashMap<Int, (View, Drawable?) -> Drawable?>()
    val missing = ArrayList<String>()

    private val homeId = id("conversation_list_view_host")
    private val chatId = id("conversation_root_layout")
    private val toolbarId = id("toolbar")
    private val pinId = id("pin_indicator")
    private val rowId = id("contact_row_container")
    private val photoId = id("contact_selector")
    private val backId = id("whatsapp_toolbar_home")
    private val settingsIds = SETTINGS_ROWS.map(resolveId).filter { it > 0 }.toSet()

    init {
        home()
        rows()
        if (tabs) tabBar()
        chat()
        dialogs()
        settings()
    }

    private val cardRadius get() = 28f * look.corners
    private val dialogRadius get() = 28f * look.corners
    private val menuRadius get() = 20f * look.corners

    fun attached(view: View) {
        onAttach[view.id]?.invoke(view)
        when (view) {
            is ImageButton -> if (isChatToolbarButton(view)) applyBackground(view, ::circle)
            is ViewGroup -> if (colors && homeBackground) melt(view)
        }
    }

    /** What the view gets when WhatsApp gives it [stock]; it does so again on every bind and focus change. */
    fun background(view: View, stock: Drawable?): Drawable? {
        if (stock is PlateDrawable || stock is TabBarDrawable) return stock
        val style = backgrounds[view.id] ?: return stock
        return runCatching { style(view, stock) }.onFailure(report).getOrDefault(stock)
    }

    // Home

    private fun home() {
        if (colors && homeBackground) {
            for (name in arrayOf("root_view", "main_container", "conversation_list_view_host")) {
                background(name) { _, stock -> flat(stock, palette().surfaceContainer) }
            }
            for (name in arrayOf("header", "toolbar_container", "toolbar")) background(name) { view, stock ->
                when {
                    isInside(view, homeId) -> flat(stock, palette().surfaceContainer)
                    isInside(view, chatId) -> flat(stock, palette().surface)
                    else -> stock
                }
            }
            attach("toolbar_logo") { tint(it, palette().onSurface) }
        }
        background("search_bar_inner_layout") { view, stock ->
            PlateDrawable(stock, { palette().surfaceHigh }, false, pill(view))
        }
        background("fab") { view, stock ->
            if (!colors) stock else PlateDrawable(stock, { palette().primary }, false) { bounds, out ->
                out.set(bounds)
                dp(view, 18f)
            }
        }
        attach("fab") { view ->
            applyBackground(view)
            if (colors) tint(view, palette().onPrimary)
            popIn(view)
        }
        background("extended_mini_fab") { view, stock ->
            PlateDrawable(stock, { palette().surfaceContainer }, false, pill(view))
        }
        attach("extended_mini_fab") { view ->
            applyBackground(view)
            popIn(view)
        }
    }

    /** The home screen is one tone lighter than the rest of the app; its nested containers must not show their own. */
    private fun melt(view: ViewGroup) {
        val color = (view.background as? ColorDrawable)?.color ?: return
        if (color == palette().surface && isInside(view, homeId)) {
            view.background = flat(view.background, palette().surfaceContainer)
        }
    }

    private fun popIn(view: View) {
        view.post { if (view.scaleX == 1f) Springs.popIn(view, 0.6f) }
    }

    // Chat list

    private fun rows() {
        background("contact_row_container") { view, stock ->
            var pin: View? = null
            PlateDrawable(stock, {
                if (pin == null && pinId > 0) pin = view.findViewById(pinId)
                if (pin?.isShown == true) palette().secondaryContainer else palette().surfaceHigh
            }, true) { bounds, out ->
                out.set(rowRect(view, bounds.width(), bounds.height()))
                dp(view, cardRadius)
            }
        }
        attach("contact_row_container") { view ->
            applyBackground(view)
            clip(view) { width, height, out -> out.setRoundRect(rowRect(view, width, height), dp(view, cardRadius)) }
            addPadding(view, start = 8f, end = 6f)
            enlarge(view)
            enter(view)
        }
        attach("conversations_row_contact_name") { view ->
            if (view !is TextView) return@attach
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, look.rows.title)
            view.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        if (look.rows != YoloLook.Rows.NORMAL) {
            for (name in arrayOf("single_msg_tv", "msg_from_tv")) attach(name) { view ->
                if (inRow(view)) (view as? TextView)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, look.rows.message)
            }
            attach("conversations_row_date") { view ->
                if (inRow(view)) (view as? TextView)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, look.rows.date)
            }
        }
        if (colors) {
            background("conversations_row_message_count") { view, stock ->
                if (stock == null) null else PlateDrawable(stock, { palette().primary }, false, pill(view))
            }
            attach("conversations_row_message_count") { view ->
                applyBackground(view)
                (view as? TextView)?.setTextColor(palette().onPrimary)
            }
        }
    }

    private fun inRow(view: View) = isInside(view, rowId)

    /**
     * Makes the row as big as in Yologram. The photo draws itself at a size of its own, so it is scaled, and the
     * column around it gets the room for that.
     */
    private fun enlarge(row: View) {
        val rows = look.rows
        if (rows == YoloLook.Rows.NORMAL || row.getTag(R.id.yologram_enlarged) != null) return
        row.setTag(R.id.yologram_enlarged, true)
        val room = dp(row, rows.extra / 2).toInt()
        row.setPaddingRelative(row.paddingStart, row.paddingTop + room, row.paddingEnd, row.paddingBottom + room)
        row.layoutParams?.let { if (it.height > 0) it.height += 2 * room }

        val photo = row.findViewById<View>(photoId) ?: return
        photo.scaleX = rows.photo
        photo.scaleY = rows.photo
        val column = photo.parent as? ViewGroup ?: return
        if (column === row) return
        val side = dp(row, 52f * (rows.photo - 1f) / 2).toInt()
        column.setPaddingRelative(
            column.paddingStart + side, column.paddingTop, column.paddingEnd + side, column.paddingBottom
        )
        column.clipToPadding = false
        column.clipChildren = false
        column.layoutParams?.let { if (it.width > 0) it.width += 2 * side }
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

    // Tab bar

    private fun tabBar() {
        background("bottom_nav") { view, _ ->
            view.background as? TabBarDrawable
                ?: TabBarDrawable(view, palette().surfaceHigh, palette().secondaryContainer)
        }
        attach("bottom_nav") { view ->
            applyBackground(view)
            addPadding(view, start = 19f, end = 19f)
            styleTabs(view)
        }
        attach("bottom_nav_divider") { it.alpha = 0f }
        background("nav_phoenix_rounded_background_container") { _, _ -> null }
        // The chats fade out under the bar.
        background("bottom_nav_container") { _, _ ->
            val color = if (homeBackground) palette().surfaceContainer else Color.TRANSPARENT
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(color and 0xffffff, color and 0xffffff or (0xe6 shl 24))
            ).takeIf { homeBackground }
        }
        attach("bottom_nav_container") { view ->
            applyBackground(view)
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> view.post { floatOver(view) } }
        }
        val lists = listOf("list", "updates_list", "community_recycler_view").map(resolveId) + android.R.id.list
        for (id in lists.filter { it > 0 }.distinct()) onAttach[id] = { list -> guarded(id, list, ::padUnderTabs) }
    }

    private fun styleTabs(bar: View) {
        fun set(setter: String, value: ColorStateList) = runCatching {
            bar.javaClass.getMethod(setter, ColorStateList::class.java).invoke(bar, value)
        }.onFailure(report)
        // The bar's own pill lies under the icon only.
        set("setItemActiveIndicatorColor", ColorStateList.valueOf(Color.TRANSPARENT))
        if (!colors) return
        set(
            "setItemTextColor", ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(android.R.attr.state_selected), intArrayOf()),
                intArrayOf(palette().onSecondaryContainer, palette().onSecondaryContainer, palette().onSurfaceVariant)
            )
        )
    }

    /** Lets the pages run down under the bar. Everything else, such as the round button, keeps its place above it. */
    private fun floatOver(container: View) {
        val home = container.parent as? ViewGroup ?: return
        val pages = home.findViewById<View>(id("pager_holder")) ?: return
        val params = pages.layoutParams as? FrameLayout.LayoutParams ?: return
        if (container.height <= 0 || params.bottomMargin == -container.height) return
        params.bottomMargin = -container.height
        pages.layoutParams = params
        for (parent in parents(pages)) {
            (parent as? ViewGroup)?.clipChildren = false
            if (parent === home) break
        }
    }

    private fun padUnderTabs(list: View) {
        if (list !is ViewGroup || !isInside(list, homeId)) return
        if (list.getTag(R.id.yologram_padded) != null) return
        list.setTag(R.id.yologram_padded, true)
        val room = dp(list, TAB_ROOM).toInt()
        fun pad() {
            list.clipToPadding = false
            if (list.paddingBottom < room) {
                list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, list.paddingBottom + room)
            }
        }
        pad()
        // WhatsApp sets the padding for its header later on.
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (list.paddingBottom < room) list.post(::pad) }
    }

    // Chat

    private fun chat() {
        // The name and the photo share a pill next to the round back button.
        background("custom_view") { view, stock ->
            if (!isInside(view, chatId)) stock
            else PlateDrawable(stock, { palette().surfaceHigh }, true) { bounds, out ->
                val back = view.findViewById<View>(backId)?.width ?: 0
                val half = min(dp(view, 48f), bounds.height().toFloat()) / 2
                out.set(bounds)
                if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) out.right -= back else out.left += back
                out.top = bounds.exactCenterY() - half
                out.bottom = bounds.exactCenterY() + half
                half
            }
        }
        background("whatsapp_toolbar_home") { view, stock -> if (isInside(view, chatId)) circle(view, stock) else stock }
        attach("menuitem_overflow") { if (isChatToolbarButton(it)) applyBackground(it, ::circle) }
        background("input_layout") { view, stock ->
            PlateDrawable(stock, { palette().surfaceHigh }, false) { bounds, out ->
                out.set(bounds)
                min(dp(view, 24f), out.height() / 2)
            }
        }
        if (colors) {
            for (name in arrayOf("conversation_entry_action_button", "send_container")) background(name) { view, stock ->
                // The button consists of two views and only one of them has the circle.
                if (stock == null) null else PlateDrawable(stock, { palette().primary }, false, pill(view))
            }
            for (name in arrayOf("voice_note_btn", "send")) attach(name) { view ->
                // Without the circle behind it the dark icon would be lost on a dark panel.
                view.post { tint(view, if (liesOnPlate(view)) palette().onPrimary else palette().primary) }
            }
            for (name in arrayOf("emoji_picker_btn", "input_attach_button", "camera_btn")) attach(name) {
                tint(it, palette().onSurfaceVariant)
            }
        }
        background("conversation_row_date_divider") { view, stock ->
            if (stock == null) null
            else PlateDrawable(stock, { palette().surfaceHighest }, false) { bounds, out ->
                out.set(bounds)
                out.inset(0f, dp(view, 2f))
                out.height() / 2
            }
        }
        for (name in arrayOf("media_container", "media_container_wrapper")) attach(name) { view ->
            // A square photo would stick out of the round bubble; the full-screen viewer has no bubble.
            if (parents(view).take(10).any { it is AbsListView }) clip(view) { width, height, out ->
                out.setRoundRect(0, 0, width, height, dp(view, BUBBLE_RADIUS))
            }
        }
    }

    // Dialogs, cards and settings

    private fun dialogs() {
        attach("design_bottom_sheet") { view ->
            clip(view) { width, height, out ->
                val radius = dp(view, dialogRadius)
                out.setRoundRect(0, 0, width, height + radius.toInt(), radius)
            }
        }
        attach("parentPanel") { view ->
            val window = view.rootView
            (window.background as? InsetDrawable)?.drawable = GradientDrawable().apply {
                setColor(palette().surfaceHigh)
                cornerRadius = dp(view, dialogRadius)
            }
            Springs.popIn(window, 0.88f)
        }
    }

    fun menu(stock: Drawable, density: Float): Drawable = PlateDrawable(stock, { palette().surfaceHigh }, false) { bounds, out ->
        out.set(bounds)
        menuRadius * density
    }

    fun card(view: View) = clip(view) { width, height, out ->
        out.setRoundRect(rowRect(view, width, height), dp(view, cardRadius))
    }

    /** Yologram's settings have their icons on violet tiles. */
    private fun settings() {
        if (!colors) return
        attach("row_addon_start") { view ->
            if (parents(view).take(3).none { (it as? View)?.id in settingsIds }) return@attach
            val icon = firstImage(view) ?: return@attach
            view.background = PlateDrawable(view.background, { palette().primaryContainer }, false) { _, out ->
                val place = Rect(0, 0, icon.width, icon.height)
                (view as? ViewGroup)?.offsetDescendantRectToMyCoords(icon, place)
                val half = min(dp(view, 20f), min(view.width, view.height) / 2f)
                out.set(
                    place.exactCenterX() - half, place.exactCenterY() - half,
                    place.exactCenterX() + half, place.exactCenterY() + half
                )
                dp(view, 13f)
            }
            tint(icon, palette().onPrimaryContainer)
        }
    }

    private fun firstImage(view: View): ImageView? = when (view) {
        is ImageView -> view
        is ViewGroup -> view.children.firstNotNullOfOrNull(::firstImage)
        else -> null
    }

    // Shapes

    private fun flat(stock: Drawable?, color: Int) = PlateDrawable(stock, { color }, false) { bounds, out ->
        out.set(bounds)
        0f
    }

    private fun rowRect(view: View, width: Int, height: Int): Rect {
        val x = dp(view, 8f).toInt()
        val y = dp(view, 2f).toInt()
        return Rect(x, y, width - x, height - y)
    }

    private fun pill(view: View) = PlateDrawable.Shape { bounds, out ->
        out.set(bounds)
        min(view.width, view.height) / 2f
    }

    /** A 44dp circle under the icon; a button that is wider than that gets a pill. */
    private fun circle(view: View, stock: Drawable?): Drawable =
        PlateDrawable(stock, { palette().surfaceHigh }, true) { bounds, out ->
            val height = min(dp(view, 44f), min(bounds.width(), bounds.height()) - dp(view, 2f))
            val width = if (bounds.width() > dp(view, 56f)) bounds.width() - dp(view, 6f) else height
            out.set(
                bounds.exactCenterX() - width / 2, bounds.exactCenterY() - height / 2,
                bounds.exactCenterX() + width / 2, bounds.exactCenterY() + height / 2
            )
            height / 2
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

    // Lookup

    private fun applyBackground(view: View, style: (View, Drawable?) -> Drawable? = backgrounds.getValue(view.id)) {
        val stock = view.background
        if (stock is PlateDrawable || stock is TabBarDrawable) return
        val styled = style(view, stock)
        if (styled === stock) return
        view.background = styled
        // Leaving the view has cut the old background off from redraws, so the plate takes it over once more.
        if (styled is PlateDrawable) styled.drawable = stock
    }

    private fun parents(view: View) = generateSequence(view.parent) { it.parent }

    private fun isInside(view: View, id: Int) = id > 0 && parents(view).any { (it as? View)?.id == id }

    private fun isChatToolbarButton(view: View) =
        toolbarId > 0 && parents(view).take(4).any { (it as? View)?.id == toolbarId } && !isInside(view, homeId)

    private fun liesOnPlate(view: View) = parents(view).take(3).any { (it as? View)?.background is PlateDrawable }

    private fun id(name: String): Int = resolveId(name)

    private fun attach(name: String, action: (View) -> Unit) {
        val id = id(name)
        if (id > 0) onAttach[id] = { view -> guarded(id, view, action) } else missing += name
    }

    /** One broken place must not take the others down, nor fill the log on every attach. */
    private fun guarded(id: Int, view: View, action: (View) -> Unit) {
        runCatching { action(view) }.onFailure {
            onAttach.remove(id)
            report(it)
        }
    }

    private fun background(name: String, style: (View, Drawable?) -> Drawable?) {
        val id = id(name)
        if (id > 0) backgrounds[id] = style
        attach(name) { applyBackground(it, style) }
    }

    private fun dp(view: View, value: Float) = value * view.resources.displayMetrics.density

    private companion object {
        const val BUBBLE_RADIUS = 24f
        const val TAB_ROOM = 92f
        const val LIST_ENTRANCE_MS = 450L

        val SETTINGS_ROWS = listOf(
            "settings_linked_devices_row", "setting_payments", "business_tools", "settings_account_info",
            "privacy_preference", "settings_lists_inflated", "settings_favorites_inflated", "settings_chat",
            "settings_appearance", "settings_broadcasts", "settings_events", "settings_notifications",
            "settings_ai_agents", "settings_data_usage", "settings_linked_account", "settings_accessibility",
            "settings_language", "settings_help", "setting_tell_a_friend"
        )
    }
}
