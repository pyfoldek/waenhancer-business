package com.wmods.wppenhacer.xposed.features.yolo

import android.app.Activity
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.utils.Utils
import org.json.JSONObject

/** A private note on a chat, shown on a pill under the chat's header. */
class YoloNotes(private val activity: Activity) {

    private fun chat(): String? = WppCore.getCurrentUserJid()?.let { it.userRawString ?: it.phoneRawString }

    fun edit() {
        val chat = chat() ?: return
        val notes = WppCore.getPrivJSON(KEY, JSONObject())
        val sheet = yoloSheet(activity)
        sheet.page(activity.getString(R.string.yolo_note)) { ui ->
            val field = ui.field(notes.optString(chat), activity.getString(R.string.yolo_note_hint))
            addView(field)
            addView(ui.text(activity.getString(R.string.yolo_note_sum), 14f, ui.palette.onSurfaceVariant).apply {
                setPadding(ui.dp(16f), ui.dp(12f), ui.dp(16f), ui.dp(14f))
            })
            addView(ui.button(activity.getString(R.string.yolo_save)) {
                val text = field.text.toString().trim()
                if (text.isEmpty()) notes.remove(chat) else notes.put(chat, text)
                WppCore.setPrivJSON(KEY, notes)
                sheet.dialog.dismiss()
                show()
            })
        }
    }

    /** Puts the pill where it belongs, or takes it away. */
    fun show() {
        val content = activity.findViewById<ViewGroup>(android.R.id.content) as? FrameLayout ?: return
        val old = content.findViewById<TextView>(R.id.yolo_note)
        val note = chat()?.let { WppCore.getPrivJSON(KEY, JSONObject()).optString(it) }.orEmpty()
        if (note.isEmpty()) {
            old?.let(content::removeView)
            return
        }
        if (old != null) {
            old.text = note
            return
        }
        val toolbar = activity.findViewById<View>(Utils.getID("toolbar", "id")) ?: return
        content.post {
            if (toolbar.height <= 0 || content.findViewById<View>(R.id.yolo_note) != null) return@post
            val ui = yoloUi(activity)
            val place = IntArray(2).also(toolbar::getLocationInWindow)
            val origin = IntArray(2).also(content::getLocationInWindow)
            val pill = ui.text(note, 14f, ui.palette.onSecondaryContainer, true).apply {
                id = R.id.yolo_note
                maxLines = 2
                maxWidth = ui.dp(220f)
                ellipsize = TextUtils.TruncateAt.END
                background = ui.plate(ui.palette.secondaryContainer, 18f)
                setPadding(ui.dp(14f), ui.dp(8f), ui.dp(14f), ui.dp(8f))
                ui.press(this) { edit() }
            }
            content.addView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = place[1] - origin[1] + toolbar.height + ui.dp(6f)
                marginEnd = ui.dp(10f)
            })
        }
    }

    private companion object {
        const val KEY = "yolo_notes"
    }
}
