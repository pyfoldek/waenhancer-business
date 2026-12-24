package com.wmods.wppenhacer.xposed.features.customization

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.NinePatchDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.EditText
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.ViewHookDispatcher
import com.wmods.wppenhacer.xposed.core.components.FMessageWpp
import com.wmods.wppenhacer.xposed.features.listeners.ConversationItemListener
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Springs
import com.wmods.wppenhacer.xposed.utils.Utils
import com.wmods.wppenhacer.xposed.utils.YoloLook
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import java.util.concurrent.ConcurrentHashMap

/**
 * The look of Yologram on WhatsApp's own screens. [YologramViews] knows what each view turns into, this class tells it
 * about the views and adds the springs. Colours come from [CustomThemeV2], bubbles from [BubbleColors].
 */
class YologramStyle(loader: ClassLoader, preferences: SharedPreferences) : Feature(loader, preferences) {

    override fun doHook() {
        if (!DesignUtils.isYologramStyle(xprefs)) return

        val views = YologramViews(
            palette = { DesignUtils.yologramPalette() ?: YologramPalette.of(DesignUtils.isNightMode()) },
            colors = DesignUtils.yologramPalette() != null,
            tabs = !xprefs.getBoolean("floating_bottom_bar", false) &&
                    !xprefs.getBoolean("native_floating_navigation", false),
            homeBackground = !xprefs.getBoolean("wallpaper", false),
            look = YoloLook.current,
            resolveId = { Utils.getID(it, "id") },
            report = ::log
        )
        if (views.missing.isNotEmpty()) log("Not in this WhatsApp: ${views.missing.distinct().joinToString()}")

        val infoCard = runCatching { classLoader.loadClass("com.whatsapp.ui.coreui.InfoCard") }.getOrNull()
        ViewHookDispatcher.onAttachedToWindow(this) { view ->
            views.attached(view)
            if (infoCard?.isInstance(view) == true) views.card(view)
        }
        hookBackgrounds(views)
        if (DesignUtils.yologramPalette() != null) hookTicks()
        hookPresses()
        springNewMessages()
    }

    override fun getPluginName() = "Yologram Style"

    private fun hookBackgrounds(views: YologramViews) {
        View::class.java.resolve().firstMethod {
            name = "setBackgroundDrawable"
            parameters(Drawable::class)
        }.hook {
            before {
                val stock = args[0] as? Drawable
                val styled = views.background(instance as View, stock)
                if (styled !== stock) args[0] = styled
            }
        }
        PopupWindow::class.java.resolve().firstMethod {
            name = "setBackgroundDrawable"
            parameters(Drawable::class)
        }.hook {
            before {
                val stock = args[0] as? Drawable ?: return@before
                if (stock !is NinePatchDrawable && stock !is GradientDrawable && stock !is InsetDrawable) return@before
                args[0] = views.menu(stock, Utils.application.resources.displayMetrics.density)
            }
        }
    }

    /** Read ticks are blue in WhatsApp and take the accent in Yologram. */
    private fun hookTicks() {
        val statusId = Utils.getID("status", "id")
        if (statusId <= 0) return
        fun accent(color: Int): Int? = DesignUtils.yologramPalette()?.primary.takeIf { color in READ_TICKS }

        ImageView::class.java.resolve().firstMethod {
            name = "setImageTintList"
            parameters(ColorStateList::class)
        }.hook {
            before {
                if ((instance as View).id != statusId) return@before
                val color = (args[0] as? ColorStateList)?.defaultColor ?: return@before
                accent(color)?.let { args[0] = ColorStateList.valueOf(it) }
            }
        }
        ImageView::class.java.resolve().firstMethod {
            name = "setColorFilter"
            parameters(Int::class, PorterDuff.Mode::class)
        }.hook {
            before {
                if ((instance as View).id == statusId) accent(args[0] as Int)?.let { args[0] = it }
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
        if (!view.isClickable || view.width <= 0 || view.height > 160 * view.resources.displayMetrics.density) return false
        if (view is EditText || view is SeekBar || view.parent is AbsListView) return false
        // Text with links reports a press for every tap on it.
        if (view is TextView && view.movementMethod != null) return false
        // Somebody else is scaling it already.
        return view.scaleX == 1f || Springs.isTracked(view)
    }

    private fun springNewMessages() {
        val seen = ConcurrentHashMap.newKeySet<String>()
        ConversationItemListener.addListener(object : ConversationItemListener.OnConversationItemListener {
            override fun onItemBind(fMessage: FMessageWpp, viewGroup: ViewGroup) {
                if (System.currentTimeMillis() - fMessage.timeStamp !in 0..NEW_MESSAGE_MS) return
                val key = fMessage.key
                if (!seen.add(key.messageID)) return
                val density = viewGroup.resources.displayMetrics.density
                Springs.slideIn(viewGroup, (if (key.isFromMe) 48f else -48f) * density, 24f * density)
            }

            // A tick or a reaction is not a new message.
            override fun onItemUpdate(fMessage: FMessageWpp, viewGroup: ViewGroup, updateType: Int) = Unit
        })
    }

    private companion object {
        const val NEW_MESSAGE_MS = 5000L
        val READ_TICKS = setOf(0xff53bdeb.toInt(), 0xff34b7f1.toInt(), 0xff5eb9f0.toInt(), 0xff68c8f5.toInt())
    }
}
