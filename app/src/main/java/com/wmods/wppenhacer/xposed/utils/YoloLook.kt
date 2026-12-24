package com.wmods.wppenhacer.xposed.utils

import android.os.Build
import com.wmods.wppenhacer.xposed.core.WppCore
import org.json.JSONObject

/** What the user has chosen on the Appearance page of the Yolo panel. It lives in WhatsApp's own storage. */
data class YoloLook(
    val rows: Rows = Rows.BIG,
    /** A hue in degrees, or one of the two constants below. */
    val hue: Int = HUE_YOLO,
    val black: Boolean = false,
    val corners: Float = 1f
) {
    /** Sizes of a chat row: room added to its height in dp, scale of the photo, texts in sp. */
    enum class Rows(val extra: Float, val photo: Float, val title: Float, val message: Float, val date: Float) {
        NORMAL(0f, 1f, 18f, 14f, 12f),
        BIG(20f, 1.27f, 20f, 16.5f, 13.5f),
        HUGE(36f, 1.5f, 22f, 18f, 14.5f)
    }

    fun seed(): Int = when (hue) {
        HUE_YOLO -> YologramPalette.SEED
        HUE_SYSTEM -> systemSeed()
        else -> YologramPalette.hued(hue)
    }

    private fun systemSeed(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return YologramPalette.SEED
        return Utils.application.getColor(android.R.color.system_accent1_500)
    }

    fun save() = WppCore.setPrivJSON(
        KEY, JSONObject().put("rows", rows.name).put("hue", hue).put("black", black).put("corners", corners.toDouble())
    )

    companion object {
        const val HUE_YOLO = -1
        const val HUE_SYSTEM = -2
        private const val KEY = "yolo_look"

        @Volatile
        var current = YoloLook()
            private set

        /** Reads the saved look and builds the palette from it. */
        fun apply() {
            runCatching {
                val saved = WppCore.getPrivJSON(KEY, JSONObject())
                current = YoloLook(
                    Rows.entries.firstOrNull { it.name == saved.optString("rows") } ?: Rows.BIG,
                    saved.optInt("hue", HUE_YOLO),
                    saved.optBoolean("black", false),
                    saved.optDouble("corners", 1.0).toFloat()
                )
                YologramPalette.configure(current.seed(), current.black)
            }.onFailure { YukiLog.log(it) }
        }
    }
}
