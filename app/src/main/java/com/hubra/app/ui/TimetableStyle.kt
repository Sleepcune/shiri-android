package com.hubra.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * 课表的纯样式规则（不依赖 Android，便于单元测试）。
 * 设计：课程块用“压暗到能承载白字”的课程色 + 白色粗体课名；低不透明度时退回墨色字。
 */
object TimetableStyle {
    /** 白字与课程块的最低对比度（WCAG 相对亮度对比，粗体小字取 4.0）。 */
    const val MIN_CONTRAST = 4.0
    /** 压暗下限：再暗就变成灰黑一片，看不出课程色，此时改用墨色字。 */
    private const val MIN_DEEPEN = .42f
    private val INK = Color(0xFF1C1B1A)
    /** 旧版本写入的默认纸色；这些值视为“跟随主题背景”，使深色模式与配色方案生效。 */
    private val defaultPapers = setOf("#F5F1E8", "#F3F4FC", "#F3F2EF")

    data class CourseStyle(val fill: Color, val text: Color)

    fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + .05; val lb = b.luminance() + .05
        return (max(la, lb) / min(la, lb)).toDouble()
    }

    private fun deepen(c: Color, f: Float) = Color(c.red * f, c.green * f, c.blue * f, c.alpha)

    fun course(tint: Color, opacity: Float, background: Color): CourseStyle {
        val alpha = opacity.coerceIn(0f, 1f)
        var f = 1f
        while (f >= MIN_DEEPEN) {
            val fill = deepen(tint, f).copy(alpha = alpha)
            if (contrast(Color.White, fill.compositeOver(background)) >= MIN_CONTRAST) return CourseStyle(fill, Color.White)
            f -= .04f
        }
        val fill = tint.copy(alpha = alpha)
        val shown = fill.compositeOver(background)
        val text = if (contrast(INK, shown) >= contrast(Color.White, shown)) INK else Color.White
        return CourseStyle(fill, text)
    }

    fun parseHex(value: String): Color? {
        val v = value.trim().removePrefix("#")
        if (!Regex("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?").matches(v)) return null
        val rgb = v.substring(0, 6).toLong(16)
        val a = if (v.length == 8) v.substring(6, 8).toLong(16) else 0xFF
        return Color((a shl 24) or rgb)
    }

    fun background(configured: String, themeBackground: Color): Color =
        if (configured.trim().uppercase() in defaultPapers) themeBackground else parseHex(configured) ?: themeBackground

    /** 标题与副标题：本周显示今天的日期与“第N周 周X”；其他周显示日期范围与“第N周”。 */
    fun header(monday: LocalDate, week: Int, today: LocalDate): Pair<String, String> {
        val sunday = monday.plusDays(6)
        return if (!today.isBefore(monday) && !today.isAfter(sunday))
            "${today.year}/${today.monthValue}/${today.dayOfMonth}" to "第${week}周 周${"一二三四五六日"[today.dayOfWeek.value - 1]}"
        else "${monday.monthValue}/${monday.dayOfMonth} – ${sunday.monthValue}/${sunday.dayOfMonth}" to "第${week}周"
    }
}
