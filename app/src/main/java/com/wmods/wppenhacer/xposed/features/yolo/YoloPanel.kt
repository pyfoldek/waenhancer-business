package com.wmods.wppenhacer.xposed.features.yolo

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.wmods.wppenhacer.BuildConfig
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Utils
import com.wmods.wppenhacer.xposed.utils.YoloLook
import com.wmods.wppenhacer.xposed.utils.YologramPalette

/** The Yolo panel: the switches that used to crowd WhatsApp's header, and the look of the whole app. */
class YoloPanel(private val activity: Activity) {

    private var look = YoloLook.current
    private val states = HashMap<String, Boolean>()

    /** Drawn in the look that is being chosen, so every tap shows what it does. */
    private val sheet = YoloSheet(activity) {
        YoloUi(activity, YologramPalette.make(DesignUtils.isNightMode(), look.seed(), look.black), look.corners)
    }

    private fun string(id: Int) = activity.getString(id)
    private fun isOn(key: String) = states[key] ?: WppCore.getPrivBoolean(key, false)
    private fun changed() = look != YoloLook.current || states.any { (key, on) -> on != WppCore.getPrivBoolean(key, false) }

    fun home() = sheet.page("Yolo") { home(it) }

    fun LinearLayout.home(ui: YoloUi) {
        addView(statusCard(ui))
        addView(ui.gap(8f))
        addView(ui.pair(
            switchTile(ui, "ghostmode", R.drawable.ghost_enabled, R.string.yolo_ghost, R.string.yolo_status_ghost_sum),
            ui.tile(R.drawable.eye_disabled, string(R.string.yolo_blur), string(R.string.yolo_blur_sum), YoloBlur.on) {
                YoloBlur.toggle()
                home()
            }
        ))
        addView(ui.gap(8f))
        addView(ui.pair(
            switchTile(ui, "freezelastseen", R.drawable.yolo_contrast, R.string.yolo_freeze, R.string.yolo_freeze_sum),
            switchTile(ui, "dndmode", R.drawable.airplane_enabled, R.string.yolo_dnd, R.string.yolo_dnd_sum)
        ))
        addView(ui.gap(8f))
        addView(ui.group(
            ui.line(R.drawable.yolo_palette, string(R.string.yolo_look), string(R.string.yolo_look_sum)) { appearance() },
            ui.line(R.drawable.yolo_text_fields, string(R.string.yolo_templates), string(R.string.yolo_templates_sum)) {
                sheet.dialog.dismiss()
                YoloTemplates(activity).list()
            },
            ui.line(R.drawable.ic_round_settings_24, string(R.string.yolo_module), null) { openModule() },
            ui.line(R.drawable.yolo_restart_alt, string(R.string.yolo_restart), null) { apply() }
        ))
        applyButton(ui)
    }

    private fun statusCard(ui: YoloUi): View {
        val ghost = isOn("ghostmode")
        val p = ui.palette
        return ui.row().apply {
            background = ui.plate(p.primaryContainer, 32f)
            setPadding(ui.dp(18f), ui.dp(20f), ui.dp(18f), ui.dp(20f))
            addView(FrameLayout(activity).apply {
                background = YoloUi.Flower(p.primary)
                addView(
                    ui.icon(if (ghost) R.drawable.ghost_enabled else R.drawable.eye_enabled, p.onPrimary),
                    FrameLayout.LayoutParams(ui.dp(34f), ui.dp(34f), Gravity.CENTER)
                )
            }, LinearLayout.LayoutParams(ui.dp(76f), ui.dp(76f)))
            addView(ui.column().apply {
                setPadding(ui.dp(16f), 0, 0, 0)
                addView(ui.text(
                    string(if (ghost) R.string.yolo_status_ghost else R.string.yolo_status_open), 22f, p.onPrimaryContainer, true
                ))
                addView(ui.text(
                    string(if (ghost) R.string.yolo_status_ghost_sum else R.string.yolo_status_open_sum), 14.5f,
                    p.onPrimaryContainer
                ))
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun switchTile(ui: YoloUi, key: String, icon: Int, title: Int, sub: Int) =
        ui.tile(icon, string(title), string(sub), isOn(key)) {
            states[key] = !isOn(key)
            home()
        }

    fun appearance() = sheet.page(string(R.string.yolo_look), { home() }) { appearance(it) }

    fun LinearLayout.appearance(ui: YoloUi) {
        fun choose(next: YoloLook) {
            look = next
            appearance()
        }

        addView(ui.heading(string(R.string.yolo_size)))
        addView(ui.chips(
            listOf(R.string.yolo_size_normal, R.string.yolo_size_big, R.string.yolo_size_huge).map(::string), look.rows.ordinal
        ) { choose(look.copy(rows = YoloLook.Rows.entries[it])) })

        addView(ui.heading(string(R.string.yolo_color)))
        if (DesignUtils.yologramPalette() == null) addView(ui.text(
            string(R.string.yolo_custom_colors), 14f, ui.palette.onSurfaceVariant
        ).apply { setPadding(ui.dp(16f), 0, ui.dp(16f), ui.dp(10f)) })
        val hues = listOf(YoloLook.HUE_YOLO) + (0 until 11).map { (it * 360 / 11 + 20) % 360 }
        for (line in hues.chunked(6)) {
            addView(ui.row().apply {
                for (hue in line) addView(FrameLayout(activity).apply {
                    val color = YologramPalette.make(DesignUtils.isNightMode(), look.copy(hue = hue).seed(), false).primary
                    addView(dot(ui, color, hue == look.hue), FrameLayout.LayoutParams(ui.dp(46f), ui.dp(46f), Gravity.CENTER))
                    contentDescription = "${string(R.string.yolo_color)} ${hues.indexOf(hue) + 1}"
                    ui.press(this) { choose(look.copy(hue = hue)) }
                }, LinearLayout.LayoutParams(0, ui.dp(56f), 1f))
            })
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addView(ui.gap(6f))
            addView(ui.chips(listOf(string(R.string.yolo_color_system)), if (look.hue == YoloLook.HUE_SYSTEM) 0 else -1) {
                choose(look.copy(hue = YoloLook.HUE_SYSTEM))
            })
        }
        addView(ui.gap(12f))
        addView(ui.group(ui.line(
            R.drawable.yolo_contrast, string(R.string.yolo_black), string(R.string.yolo_black_sum), ui.switch(look.black)
        ) { choose(look.copy(black = !look.black)) }))

        addView(ui.heading(string(R.string.yolo_corners)))
        val steps = listOf(0.6f, 1f, 1.35f)
        addView(ui.chips(
            listOf(R.string.yolo_corners_less, R.string.yolo_corners_normal, R.string.yolo_corners_more).map(::string),
            steps.indexOf(look.corners)
        ) { choose(look.copy(corners = steps[it])) })
        applyButton(ui)
    }

    private fun dot(ui: YoloUi, color: Int, chosen: Boolean) = View(activity).apply {
        background = if (chosen) YoloUi.Flower(color) else GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(ui.dp(5f), ui.palette.surfaceContainer)
        }
    }

    private fun LinearLayout.applyButton(ui: YoloUi) {
        if (!changed()) return
        addView(ui.gap(14f))
        addView(ui.button(string(R.string.yolo_apply)) { apply() })
        addView(ui.text(string(R.string.yolo_apply_sum), 13.5f, ui.palette.onSurfaceVariant).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(8f), 0, 0)
        })
    }

    private fun apply() {
        look.save()
        for ((key, on) in states) WppCore.setPrivBoolean(key, on)
        Utils.doRestart(activity)
    }

    private fun openModule() {
        val intent = activity.packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID) ?: return
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
