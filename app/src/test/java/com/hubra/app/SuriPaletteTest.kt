package com.hubra.app

import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.hubra.app.ui.SuriPalettes
import kotlin.test.*

class SuriPaletteTest {
    private val defaultLight = lightColorScheme()
    private val defaultDark = darkColorScheme()

    @Test fun everyPaletteOverridesMaterialDefaultPurpleSurfaces() {
        for (id in SuriPalettes.ids) for (dark in listOf(false, true)) {
            val s = SuriPalettes.scheme(id, dark)
            val d = if (dark) defaultDark else defaultLight
            for ((name, mine, theirs) in listOf(
                Triple("surfaceContainer", s.surfaceContainer, d.surfaceContainer),
                Triple("surfaceContainerHigh", s.surfaceContainerHigh, d.surfaceContainerHigh),
                Triple("surfaceContainerLow", s.surfaceContainerLow, d.surfaceContainerLow),
                Triple("primary", s.primary, d.primary),
            )) assertNotEquals(theirs, mine, "$id dark=$dark $name 仍是 Material 默认色")
        }
    }

    @Test fun palettesAreDistinctAndUnknownFallsBackToInk() {
        val primaries = SuriPalettes.ids.map { SuriPalettes.scheme(it, false).primary }
        assertEquals(primaries.size, primaries.distinct().size)
        assertEquals(SuriPalettes.scheme("ink", true), SuriPalettes.scheme("neon", true))
        assertEquals("ink", SuriPalettes.ids.first())
    }

    @Test fun inkPaletteIsEssentiallyBlackAndWhite() {
        fun chroma(c: Color): Int { val v = c.toArgb(); val r = v shr 16 and 255; val g = v shr 8 and 255; val b = v and 255; return maxOf(r, g, b) - minOf(r, g, b) }
        for (dark in listOf(false, true)) {
            val s = SuriPalettes.scheme("ink", dark)
            for (c in listOf(s.primary, s.background, s.surface, s.onSurface, s.surfaceContainer, s.primaryContainer)) assertTrue(chroma(c) <= 0x10, "ink dark=$dark 颜色偏彩：${Integer.toHexString(c.toArgb())}")
        }
    }

    @Test fun widgetColorsFollowThePalette() {
        val ink = SuriPalettes.widget("ink", dark = false)
        assertEquals(SuriPalettes.scheme("ink", false).primary, ink.accent)
        assertNotEquals(ink.accent, SuriPalettes.widget("celadon", dark = false).accent)
        assertEquals(SuriPalettes.scheme("cinnabar", true).surface, SuriPalettes.widget("cinnabar", dark = true).background)
        assertEquals(SuriPalettes.scheme("celadon", false).surfaceContainer, SuriPalettes.widget("celadon", dark = false).container)
    }
}
