package com.wmods.wppenhacer.xposed.features.yolo

import android.app.Activity
import android.content.SharedPreferences
import android.view.Menu
import android.view.MenuItem
import android.view.View
import com.highcapable.kavaref.KavaRef.Companion.resolve
import com.highcapable.yukihookapi.extension.kavaref.hook
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.ViewHookDispatcher
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.core.WppCore.ActivityChangeState.ChangeType
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Utils

/** Hooks the Yolo panel, the blur, the templates and the notes into WhatsApp. */
class YoloTools(loader: ClassLoader, preferences: SharedPreferences) : Feature(loader, preferences) {

    override fun doHook() {
        if (!isOn(xprefs)) return
        hookBlur()
        hookEmojiButton()
        WppCore.addListenerActivity { activity, type ->
            if (type == ChangeType.RESUMED && activity.javaClass.simpleName == "Conversation") {
                activity.window.decorView.post { runCatching { YoloNotes(activity).show() }.onFailure(::log) }
            }
        }
        // Last: the only one that needs WhatsApp's obfuscated code.
        hookChatMenu()
    }

    override fun getPluginName() = "Yolo Tools"

    private fun hookBlur() {
        YoloBlur.load()
        ViewHookDispatcher.onAttachedToWindow(this) { YoloBlur.attached(it) }
        View::class.java.resolve().firstMethod {
            name = "setPressed"
            parameters(Boolean::class)
        }.hook {
            after { YoloBlur.pressed(instance as View, args[0] as Boolean) }
        }
    }

    private fun hookEmojiButton() {
        val emojiId = Utils.getID("emoji_picker_btn", "id")
        if (emojiId <= 0) return
        ViewHookDispatcher.onAttachedToWindow(this) { view ->
            if (view.id == emojiId) view.setOnLongClickListener {
                val activity = WppCore.getCurrentActivity() ?: return@setOnLongClickListener false
                YoloTemplates(activity).list()
                true
            }
        }
    }

    private fun hookChatMenu() {
        Unobfuscator.loadOnCreatedMenuConversation(classLoader).hook {
            after {
                val menu = args[0] as? Menu ?: return@after
                if (menu.findItem(R.string.yolo_note) != null) return@after
                fun item(title: Int, action: (Activity) -> Unit) {
                    menu.add(0, title, 0, title).setOnMenuItemClickListener {
                        WppCore.getCurrentActivity()?.let { runCatching { action(it) }.onFailure(::log) }
                        true
                    }
                }
                runCatching {
                    item(R.string.yolo_note) { YoloNotes(it).edit() }
                    item(R.string.yolo_templates) { YoloTemplates(it).list() }
                }.onFailure(::log)
            }
        }
    }

    companion object {
        fun isOn(prefs: SharedPreferences) = prefs.getBoolean("yolo_panel", true)

        fun addPanelButton(menu: Menu, activity: Activity) {
            val icon = activity.getDrawable(R.drawable.yolo_flower)?.mutate()
            icon?.setTint(DesignUtils.yologramPalette()?.primary ?: DesignUtils.getPrimaryTextColor())
            menu.add(0, 0, 0, R.string.yolo_panel).setIcon(icon).setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setOnMenuItemClickListener {
                    YoloPanel(activity).home()
                    true
                }
        }
    }
}
