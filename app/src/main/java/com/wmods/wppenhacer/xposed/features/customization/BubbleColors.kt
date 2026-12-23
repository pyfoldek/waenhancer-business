package com.wmods.wppenhacer.xposed.features.customization

import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.toColorInt
import com.wmods.wppenhacer.views.BubbleDrawable
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator.loadBallonBorderDrawable
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator.loadBallonDateDrawable
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator.loadBubbleDrawableMethod
import com.wmods.wppenhacer.xposed.utils.DesignUtils
import com.wmods.wppenhacer.xposed.utils.Utils
import com.wmods.wppenhacer.xposed.utils.YologramPalette
import java.util.concurrent.ConcurrentHashMap


class BubbleColors(loader: ClassLoader, preferences: SharedPreferences) :
    Feature(loader, preferences) {

    override fun doHook() {
        val properties = Utils.getProperties(xprefs, "custom_css", "custom_filters")

        val bubbleColor = xprefs.getBoolean("bubble_color", false)

        val monetEnabled = DesignUtils.shouldUseMonetColors(xprefs)
        val customColors = bubbleColor || properties.getProperty("bubble_colors") == "true"
        val yologramColors = !customColors && DesignUtils.yologramPalette() != null
        val yologramShape = DesignUtils.isYologramStyle(xprefs)
        if (!customColors && !monetEnabled && !yologramColors && !yologramShape) return

        val manualColors = if (bubbleColor) BubbleColorSettings.Colors(
            xprefs.getInt("bubble_left", 0), xprefs.getInt("bubble_right", 0)
        ) else null
        val palettes = HashMap<Boolean, BubbleColorSettings.Colors>()
        fun currentColors(): BubbleColorSettings.Colors {
            val nightMode = DesignUtils.isNightMode()
            return palettes.getOrPut(nightMode) {
                if (yologramColors) return@getOrPut YologramPalette.of(nightMode).let {
                    BubbleColorSettings.Colors(it.surfaceHigh, it.primaryContainer)
                }
                BubbleColorSettings.resolve(
                    manualColors, properties, monetEnabled, nightMode
                ) { color ->
                    val resolved = DesignUtils.checkSystemColor(color)
                    if (DesignUtils.isValidColor(resolved)) resolved.toColorInt() else 0
                } ?: BubbleColorSettings.Colors(0, 0)
            }
        }

        val dateWrapper = loadBallonDateDrawable(classLoader)

        dateWrapper.hook {
            after {
                val drawable = result as? Drawable? ?: return@after
                val (bubbleLeftColor, bubbleRightColor) = currentColors()
                val position = args[0] as Int
                if (position == 3) {
                    if (bubbleRightColor == 0) return@after
                    drawable.colorFilter = PorterDuffColorFilter(
                        bubbleRightColor,
                        PorterDuff.Mode.SRC_IN
                    )
                } else {
                    if (bubbleLeftColor == 0) return@after
                    drawable.colorFilter = PorterDuffColorFilter(
                        bubbleLeftColor,
                        PorterDuff.Mode.SRC_IN
                    )
                }
            }
        }

        val babblon = loadBallonBorderDrawable(classLoader)
        babblon.hook {
            after {
                val drawable = result as? Drawable? ?: return@after
                val (bubbleLeftColor, bubbleRightColor) = currentColors()
                val position = args[1] as Int
                if (position == 3) {
                    if (bubbleRightColor == 0) return@after
                    drawable.colorFilter = PorterDuffColorFilter(
                        bubbleRightColor,
                        PorterDuff.Mode.SRC_IN
                    )
                } else {
                    if (bubbleLeftColor == 0) return@after
                    drawable.colorFilter = PorterDuffColorFilter(
                        bubbleLeftColor,
                        PorterDuff.Mode.SRC_IN
                    )
                }
            }
        }


        val bubbleDrawableMethod = loadBubbleDrawableMethod(classLoader)

        bubbleDrawableMethod.hook {
            after {
                val position = args[0] as Int
                val draw = result as Drawable
                val (bubbleLeftColor, bubbleRightColor) = currentColors()
                val right = position == 3
                if (yologramShape) {
                    val rounded = roundBubble(draw, args, if (right) bubbleRightColor else bubbleLeftColor)
                    if (rounded != null) {
                        result = rounded
                        return@after
                    }
                }
                if (right) {
                    if (bubbleRightColor == 0) return@after
                    draw.colorFilter = PorterDuffColorFilter(
                        bubbleRightColor,
                        PorterDuff.Mode.SRC_IN
                    )
                } else {
                    if (bubbleLeftColor == 0) return@after
                    draw.colorFilter = PorterDuffColorFilter(
                        bubbleLeftColor,
                        PorterDuff.Mode.SRC_IN
                    )
                }
            }
        }
    }

    private val bubbleBodies = ConcurrentHashMap<List<Any?>, BubbleDrawable.Body>()

    @Volatile
    private var shapeFailed = false

    /** Yologram's bubble in place of WhatsApp's; null keeps the stock one. Runs on the threads that prepare rows too. */
    private fun roundBubble(stock: Drawable, args: Array<Any?>, wantedColor: Int): Drawable? {
        if (shapeFailed) return null
        return runCatching {
            val density = Utils.application.resources.displayMetrics.density
            // The provider makes a new drawable for every row, but only a few kinds of them.
            val kind = args.map { if (it is Number || it is Boolean || it is Enum<*> || it is String) it else it?.javaClass } +
                    listOf(stock.intrinsicWidth, stock.intrinsicHeight, density)
            val body = bubbleBodies[kind] ?: (BubbleDrawable.measure(stock, density) ?: return null)
                .also { bubbleBodies[kind] = it }
            val color = if (wantedColor != 0) wantedColor else stockColor(stock) ?: return null
            BubbleDrawable(body, color, density)
        }.onFailure {
            shapeFailed = true
            log(it)
        }.getOrNull()
    }

    /** Without a colour of ours the round bubble takes the one WhatsApp has drawn. */
    private fun stockColor(stock: Drawable): Int? {
        val size = 96
        val bitmap = createBitmap(size, size)
        val old = stock.copyBounds()
        stock.setBounds(0, 0, size, size)
        stock.draw(Canvas(bitmap))
        stock.bounds = old
        return bitmap[size / 2, size / 2].also { bitmap.recycle() }.takeIf { it ushr 24 == 255 }
    }

    override fun getPluginName(): String {
        return "Bubble Colors"
    }
}
