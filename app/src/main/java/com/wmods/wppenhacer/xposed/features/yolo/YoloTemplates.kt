package com.wmods.wppenhacer.xposed.features.yolo

import android.app.Activity
import android.widget.EditText
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Utils
import com.wmods.wppenhacer.xposed.utils.YoloLook
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date

internal fun yoloUi(activity: Activity) =
    YoloUi(activity, YologramPalette.of(DesignUtils.isNightMode()), YoloLook.current.corners)

internal fun yoloSheet(activity: Activity) = YoloSheet(activity) { yoloUi(activity) }

/** Ready answers that go into the message field. */
class YoloTemplates(private val activity: Activity) {

    private val sheet = yoloSheet(activity)
    private fun string(id: Int) = activity.getString(id)

    private fun load(): MutableList<String> {
        val saved = WppCore.getPrivString(KEY, null)
            ?: return mutableListOf(R.string.yolo_template_1, R.string.yolo_template_2, R.string.yolo_template_3)
                .map(::string).toMutableList()
        val array = runCatching { JSONArray(saved) }.getOrDefault(JSONArray())
        return MutableList(array.length()) { array.optString(it) }
    }

    fun list() = sheet.page(string(R.string.yolo_templates)) { ui ->
        val all = load()
        if (all.isNotEmpty()) addView(ui.group(*all.mapIndexed { i, template ->
            ui.line(R.drawable.yolo_text_fields, template, null) { insert(template) }.apply {
                setOnLongClickListener {
                    edit(i)
                    true
                }
            }
        }.toTypedArray()))
        addView(ui.text(string(R.string.yolo_template_help), 14f, ui.palette.onSurfaceVariant).apply {
            setPadding(ui.dp(16f), ui.dp(12f), ui.dp(16f), ui.dp(14f))
        })
        addView(ui.button(string(R.string.yolo_template_new)) { edit(-1) })
    }

    private fun edit(index: Int) {
        val all = load()
        sheet.page(string(R.string.yolo_template_new).takeIf { index < 0 } ?: string(R.string.yolo_templates), { list() }) { ui ->
            val field = ui.field(all.getOrNull(index).orEmpty(), string(R.string.yolo_template_hint))
            addView(field)
            addView(ui.gap(10f))
            fun save() {
                WppCore.setPrivString(KEY, JSONArray(all as List<*>).toString())
                list()
            }
            addView(ui.button(string(R.string.yolo_save)) {
                val text = field.text.toString().trim()
                if (text.isNotEmpty()) {
                    if (index < 0) all += text else all[index] = text
                    save()
                }
            })
            if (index >= 0) {
                addView(ui.gap(8f))
                addView(ui.button(string(R.string.yolo_delete), quiet = true) {
                    all.removeAt(index)
                    save()
                })
            }
        }
    }

    private fun insert(template: String) {
        val id = Utils.getID("entry", "id")
        val entry = if (id > 0) activity.findViewById<EditText>(id) else null
        if (entry == null) {
            Utils.showToast(string(R.string.yolo_template_no_chat))
            return
        }
        val now = Date()
        val text = fill(
            template, WppCore.getCurrentChatTitle().orEmpty(),
            DateFormat.getTimeInstance(DateFormat.SHORT).format(now), DateFormat.getDateInstance(DateFormat.MEDIUM).format(now)
        )
        val start = entry.selectionStart.coerceAtLeast(0)
        val end = entry.selectionEnd.coerceAtLeast(start)
        entry.text.replace(minOf(start, end), maxOf(start, end), text)
        sheet.dialog.dismiss()
        entry.requestFocus()
    }

    companion object {
        private const val KEY = "yolo_templates"

        fun fill(template: String, name: String, time: String, date: String) = template
            .replace("{имя}", name).replace("{name}", name)
            .replace("{время}", time).replace("{time}", time)
            .replace("{дата}", date).replace("{date}", date)
    }
}
