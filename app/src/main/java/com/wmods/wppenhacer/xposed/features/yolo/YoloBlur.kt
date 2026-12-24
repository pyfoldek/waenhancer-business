package com.wmods.wppenhacer.xposed.features.yolo

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.utils.Utils
import java.util.Collections
import java.util.WeakHashMap

/** Blurs names, photos and messages, so that nobody reads along. A chat row clears while a finger is on it. */
object YoloBlur {
    private const val KEY = "yolo_blur"
    private val NAMES = listOf(
        "conversations_row_contact_name", "single_msg_tv", "msg_from_tv", "contact_photo", "parent_stack_photo",
        "message_text", "conversation_contact_name", "conversation_contact_photo"
    )

    private val ids by lazy { NAMES.map { Utils.getID(it, "id") }.filter { it > 0 }.toSet() }
    private val rowId by lazy { Utils.getID("contact_row_container", "id") }
    private val views: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    var on = false
        private set

    fun load() {
        on = WppCore.getPrivBoolean(KEY, false)
    }

    fun attached(view: View) {
        if (view.id !in ids) return
        views += view
        if (on) set(view, true)
    }

    fun toggle() {
        on = !on
        WppCore.setPrivBoolean(KEY, on)
        for (view in views.toList()) set(view, on)
    }

    fun pressed(row: View, pressed: Boolean) {
        if (!on || rowId <= 0 || row.id != rowId) return
        if (pressed) visit(row, false) else row.postDelayed({ visit(row, on) }, 700)
    }

    private fun visit(view: View, blurred: Boolean) {
        if (view.id in ids) set(view, blurred)
        if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i), blurred)
    }

    private fun set(view: View, blurred: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = (if (view is TextView) 7f else 12f) * view.resources.displayMetrics.density
            view.setRenderEffect(if (blurred) RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL) else null)
        } else {
            view.alpha = if (blurred) 0.04f else 1f
        }
    }
}
