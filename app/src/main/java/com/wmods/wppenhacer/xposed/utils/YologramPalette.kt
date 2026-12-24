package com.wmods.wppenhacer.xposed.utils

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The Material 3 roles of Yologram (MaterialYou.java), built from the same seed with the same OKLCH tones. */
class YologramPalette private constructor(
    val night: Boolean,
    seed: Int = SEED,
    amoled: Boolean = false
) {

    private val hue: Double
    private val chroma: Double
    private val grey: Boolean
    private val black = amoled && night

    init {
        val (c, h) = toOklch(seed)
        grey = c < 0.02
        chroma = if (grey) 0.0 else c.coerceIn(0.12, 0.20)
        hue = h
    }

    private fun accentTone(light: Int, dark: Int) = color(hue, chroma, pick(light, dark))
    private fun softTone(light: Int, dark: Int) = color(hue, if (grey) 0.0 else 0.05, pick(light, dark))
    private fun neutralTone(light: Int, dark: Int) = color(hue, if (grey) 0.0 else 0.022, pick(light, dark))
    private fun variantTone(light: Int, dark: Int) = color(hue, if (grey) 0.0 else 0.035, pick(light, dark))
    private fun pick(light: Int, dark: Int) = if (night) dark else light

    val primary = accentTone(40, 80)
    val onPrimary = accentTone(100, 20)
    val primaryContainer = accentTone(90, 30)
    val onPrimaryContainer = accentTone(10, 90)
    val secondaryContainer = softTone(90, 30)
    val onSecondaryContainer = softTone(10, 90)
    val surface = if (black) OPAQUE else neutralTone(98, 6)
    val surfaceContainer = neutralTone(94, if (black) 5 else 12)
    val surfaceHigh = neutralTone(92, if (black) 12 else 17)
    val surfaceHighest = neutralTone(90, if (black) 18 else 22)
    val onSurface = neutralTone(10, 90)
    val onSurfaceVariant = variantTone(30, 80)
    val outline = variantTone(50, 60)

    /** WhatsApp's own surfaces, opaque RGB to the role that takes their place. */
    val backgrounds: Map<Int, Int> = if (night) {
        roles(
            surface to intArrayOf(0x0b141a, 0x0a1014, 0x10161a),
            surfaceContainer to intArrayOf(0x12181c, 0x111b21, 0x182229),
            surfaceHigh to intArrayOf(0x20272b, 0x202c33, 0x1f2c34, 0x233138),
            surfaceHighest to intArrayOf(0x2a3942, 0x3e474d)
        )
    } else {
        // White is both a surface and the text on accents: tone 98 works for the two of them.
        roles(
            surface to intArrayOf(0xffffff, 0xf5f1eb, 0xefeae2, 0xeae6df, 0xf7f8fa),
            surfaceContainer to intArrayOf(0xf7f5f3, 0xf0f2f5),
            surfaceHigh to intArrayOf(0xf1f2f4, 0xeaedee)
        )
    }

    /** The backdrop of a chat; everything else on that screen has its own hooks. */
    val conversationBackgrounds: Map<Int, Int> = (
            if (night) intArrayOf(0x0b141a, 0x0a1014, 0x10161a, 0x111b21, 0x12181c)
            else intArrayOf(0xefeae2, 0xeae6df, 0xf5f1eb, 0xf0f2f5)
            ).associate { (it or OPAQUE) to surface }

    /** Accents and texts. */
    val foregrounds: Map<Int, Int> = roles(
        primary to intArrayOf(
            0x00a884, 0x06cf9c, 0x1da457, 0x21c063, 0x1daa61, 0x25d366, 0x1b864b, 0x1b8755, 0x008069, 0x128c7e,
            // read ticks and links
            0x53bdeb, 0x34b7f1, 0x5eb9f0, 0x68c8f5, 0x027eb5, 0x009de2
        ),
        primaryContainer to if (night) intArrayOf(0x103529, 0x144d37, 0x005c4b, 0x15603e)
        else intArrayOf(0xd9fdd3, 0xd8fdd2),
        onPrimaryContainer to if (night) intArrayOf(0xd9fdd3) else intArrayOf(0x15603e, 0x103529),
        onSurface to if (night) intArrayOf(0xeaedee, 0xe9edef, 0xf7f8fa)
        else intArrayOf(0x0a1014, 0x12181c, 0x111b21, 0x0b141a),
        onSurfaceVariant to if (night) intArrayOf(0x8696a0, 0x8d9599, 0xaebac1)
        else intArrayOf(0x5b6368, 0x6c757a, 0x8d9599, 0x8696a0, 0x667781)
    )

    companion object {
        const val SEED = 0x6750A4
        private const val OPAQUE = 0xff shl 24

        @Volatile
        private var current = YologramPalette(true) to YologramPalette(false)

        /** The colour everything is built from, and whether dark screens are pure black. */
        fun configure(seed: Int, amoled: Boolean) {
            current = make(true, seed, amoled) to make(false, seed, amoled)
        }

        fun make(night: Boolean, seed: Int, amoled: Boolean) = YologramPalette(night, seed, amoled)

        /** A colour of this hue in degrees, strong enough to build a palette on. */
        fun hued(hue: Int): Int = color(hue.toDouble(), 0.17, 55)

        fun of(night: Boolean) = if (night) current.first else current.second

        private fun roles(vararg groups: Pair<Int, IntArray>): Map<Int, Int> = buildMap {
            for ((role, stock) in groups) for (rgb in stock) put(rgb or OPAQUE, role)
        }

        private fun toLinear(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        private fun toGamma(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055

        private fun toOklch(rgb: Int): Pair<Double, Double> {
            val r = toLinear((rgb shr 16 and 255) / 255.0)
            val g = toLinear((rgb shr 8 and 255) / 255.0)
            val b = toLinear((rgb and 255) / 255.0)
            val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
            val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
            val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
            val x = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
            val y = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
            return hypot(x, y) to (atan2(y, x) * 180 / PI + 360) % 360
        }

        /** The colour of a CIE tone; the chroma shrinks until it fits into sRGB. */
        private fun color(hue: Double, wantedChroma: Double, tone: Int): Int {
            val luminance = when {
                tone >= 100 -> 1.0
                tone > 8 -> ((tone + 16) / 116.0).pow(3)
                else -> tone / 903.3
            }
            val lightness = cbrt(luminance)
            var chroma = wantedChroma
            var rgb = DoubleArray(3)
            for (attempt in 0 until 32) {
                rgb = toLinearRgb(lightness, chroma, hue * PI / 180)
                if (rgb.all { it in -0.0015..1.0015 }) break
                chroma *= 0.92
            }
            return rgb.fold(0xff) { color, channel ->
                (color shl 8) or (toGamma(channel.coerceIn(0.0, 1.0)) * 255).roundToInt()
            }
        }

        private fun toLinearRgb(lightness: Double, chroma: Double, hue: Double): DoubleArray {
            val a = chroma * cos(hue)
            val b = chroma * sin(hue)
            val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
            val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
            val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)
            return doubleArrayOf(
                4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
            )
        }
    }
}
