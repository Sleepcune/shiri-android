package com.hubra.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.hubra.app.ui.SuriPalettes
import com.hubra.app.ui.TimetableStyle
import java.time.LocalDate
import kotlin.test.*

class TimetableStyleTest {
    /** InitialData 与课程编辑器里实际出现的课程色。 */
    private val courseColors = listOf(0xFFD993AE, 0xFFAF9AE5, 0xFF64CCBC, 0xFF7AA5EB, 0xFFE7B46D, 0xFF71A7A1, 0xFFE98775).map { Color(it) }

    @Test fun courseBlocksKeepReadableWhiteTextInEveryPaletteAndMode() {
        for (id in SuriPalettes.ids) for (dark in listOf(false, true)) {
            val bg = SuriPalettes.scheme(id, dark).background
            for (c in courseColors) {
                val style = TimetableStyle.course(c, opacity = .85f, background = bg)
                assertEquals(Color.White, style.text, "$id dark=$dark $c should use white text")
                val shown = style.fill.compositeOver(bg)
                assertTrue(TimetableStyle.contrast(Color.White, shown) >= TimetableStyle.MIN_CONTRAST, "$id dark=$dark $c contrast=${TimetableStyle.contrast(Color.White, shown)}")
            }
        }
    }

    @Test fun deepeningKeepsTheCourseHue() {
        val teal = Color(0xFF64CCBC)
        val fill = TimetableStyle.course(teal, .85f, Color(0xFFF3F2EF)).fill
        // 只压暗、不改变通道大小顺序：仍然是 G > B > R 的青绿色
        assertTrue(fill.green > fill.blue && fill.blue > fill.red, "$fill")
        assertTrue(fill.green < teal.green)
    }

    @Test fun lowOpacityFallsBackToInkText() {
        val paper = Color(0xFFF3F2EF)
        val style = TimetableStyle.course(Color(0xFF64CCBC), opacity = .15f, background = paper)
        assertNotEquals(Color.White, style.text)
        assertTrue(TimetableStyle.contrast(style.text, style.fill.compositeOver(paper)) >= 4.5)
    }

    @Test fun defaultPaperBackgroundFollowsThemeButCustomColourIsKept() {
        val darkBg = SuriPalettes.scheme("ink", true).background
        for (legacy in listOf("#F5F1E8", "#F3F4FC", "", "bad")) assertEquals(darkBg, TimetableStyle.background(legacy, darkBg), legacy)
        assertEquals(Color(0xFF203040), TimetableStyle.background("#203040", darkBg))
    }

    @Test fun headerShowsTodayOnCurrentWeekAndRangeOtherwise() {
        val today = LocalDate.of(2026, 11, 6)
        val monday = LocalDate.of(2026, 11, 2)
        assertEquals("2026/11/6" to "第11周 周五", TimetableStyle.header(monday, week = 11, today = today))
        assertEquals("11/9 – 11/15" to "第12周", TimetableStyle.header(monday.plusWeeks(1), week = 12, today = today))
    }
}
