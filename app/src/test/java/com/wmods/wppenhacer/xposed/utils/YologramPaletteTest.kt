package com.wmods.wppenhacer.xposed.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YologramPaletteTest {
    private fun hex(color: Int) = "%08X".format(color)

    @Test fun rolesMatchYologram() {
        val dark = YologramPalette.of(true)
        assertEquals(
            listOf("FFC9BBFE", "FF371A6A", "FF4C3385", "FFE3DEFE", "FF48425F", "FF14111C", "FF201E29", "FF2A2834", "FFE3E0F0", "FFC7C3DC"),
            listOf(
                dark.primary, dark.onPrimary, dark.primaryContainer, dark.onPrimaryContainer, dark.secondaryContainer,
                dark.surface, dark.surfaceContainer, dark.surfaceHigh, dark.onSurface, dark.onSurfaceVariant
            ).map(::hex)
        )
        val light = YologramPalette.of(false)
        assertEquals(
            listOf("FF634CA0", "FFE3DEFE", "FFF9F8FF", "FFEEEBFC", "FFE8E6F6", "FF1C1A25"),
            listOf(
                light.primary, light.primaryContainer, light.surface,
                light.surfaceContainer, light.surfaceHigh, light.onSurface
            ).map(::hex)
        )
    }

    /** Colours pass through several hooks: one that is replaced twice would end up with a wrong role. */
    @Test fun replacedColorsAreNotReplacedAgain() {
        for (palette in listOf(YologramPalette.of(true), YologramPalette.of(false))) {
            val colors = palette.backgrounds + palette.foregrounds
            assertTrue(colors.values.none { it in colors.keys })
            assertTrue(colors.keys.all { it ushr 24 == 0xff })
            assertTrue(palette.backgrounds.keys.none { it in palette.foregrounds.keys })
        }
    }
}
