package com.hubra.app.widgets

import kotlin.math.ceil

/** 与 Glance 共用 dp 行框；字号由系统缩放，留白不随字体无谓膨胀。 */
data class WidgetLayoutPlan(
    val height: Int, val padding: Int, val strip: Boolean,
    val headerHeight: Int, val footerHeight: Int, val bodyHeight: Int,
    val titleSp: Int = 16, val bodySp: Int = 14, val captionSp: Int = 11,
    val fontScale: Float, val titleLineHeight: Int, val bodyLineHeight: Int,
    val captionLineHeight: Int, val courseRowHeight: Int, val taskRowHeight: Int,
    val overflowHeight: Int, val dayHeadingHeight: Int, val sectionGap: Int = 4,
    val courseCapacity: Int, val weekRowHeight: Int, val weekCapacity: Int,
    val taskCapacity: Int, val overviewCourseCapacity: Int, val overviewTaskCapacity: Int,
    val todayCourseCapacity: Int, val compact: Boolean, val summaryLines: Int,
    val heroPadding: Int = 8, val heroGap: Int = 2, val nextTitleLines: Int,
    val amountHeight: Int, val renderedBodyHeight: Int
) {
    val featureTitleSp: Int get() = 22
    val featureLineHeight: Int get() = ceil(30 * fontScale).toInt()
    val reservedHeight: Int get() = padding * 2 + headerHeight + footerHeight
    val taskOverflowHeight: Int get() = if (bodyHeight >= taskRowHeight + overflowHeight) overflowHeight else 0
    val weekHiddenDays: Int get() = (7 - weekCapacity).coerceAtLeast(0)
    val spendingQuickEntryHeight: Int get() = minOf(bodyHeight, overflowHeight)
}

object WidgetLayoutPolicy {
    fun forSize(kind: String, widthDp: Float, heightDp: Float, fontScale: Float = 1f): WidgetLayoutPlan {
        val height = heightDp.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(1) ?: 1
        val scale = fontScale.takeIf { it.isFinite() }?.coerceIn(1f, 10f) ?: 1f
        fun scaled(dp: Int) = ceil(dp * scale).toInt()
        val padding = minOf(if (height >= 200) 10 else 6, height / 4)
        val available = height - padding * 2
        val titleLine = scaled(24)
        val bodyLine = scaled(20)
        val captionLine = scaled(16)
        val dayHeading = scaled(18)
        val courseRow = bodyLine + captionLine + 6
        val taskRow = maxOf(44, bodyLine + 8)
        val overflow = scaled(20)
        // 不让大字标题挤掉今、明两行；设置按钮此时与摘要并排。
        val header = if (height >= 100 && available >= titleLine + captionLine * 2) titleLine else 0
        val footer = if (kind == "TASKS" && header > 0 && available - header >= overflow + captionLine * 2) overflow else 0
        val body = (available - header - footer).coerceAtLeast(0)
        fun capacity(row: Int, reserve: Int = overflow, max: Int = 8) =
            ((body - reserve).coerceAtLeast(0) / row).coerceAtMost(max)
        val courseCapacity = capacity(courseRow)
        val weekRow = bodyLine + captionLine
        val weekCapacity = capacity(weekRow, max = 7)
        val taskOverflow = if (body >= taskRow + overflow) overflow else 0
        val taskCapacity = ((body - taskOverflow).coerceAtLeast(0) / taskRow).coerceAtMost(9)
        val todayCourses = capacity(courseRow, dayHeading * 2 + 4)
        val overviewFixed = dayHeading * 2 + 4 + overflow
        val overviewTargetTasks = if (height >= 280) 3 else 1
        val overviewCourses = minOf(if (height >= 280) 2 else 1,
            (body - overviewFixed - taskRow * overviewTargetTasks).coerceAtLeast(0) / courseRow)
        val overviewTasks = if (overviewCourses == 0) 0 else
            ((body - overviewFixed - overviewCourses * courseRow).coerceAtLeast(0) / taskRow).coerceAtMost(6)
        val nextFixed = 22 + captionLine * 2 + bodyLine
        val nextTitleLines = ((body - nextFixed).coerceAtLeast(0) / scaled(30)).coerceAtMost(2)
        val amountHeight = scaled(42)
        val spendingHeight = 16 + captionLine * 2 + amountHeight + overflow + 6
        val compact = header == 0 || when (kind) {
            "TODAY" -> todayCourses < 2
            "WEEK" -> weekCapacity == 0
            "TASKS" -> taskCapacity == 0
            "OVERVIEW" -> overviewCourses == 0 || overviewTasks == 0
            "NEXT" -> nextTitleLines == 0
            "SPENDING" -> spendingHeight > body
            else -> true
        }
        val summaryLines = if (kind == "SPENDING") {
            val summaryRoom = (body - minOf(overflow, body)).coerceAtLeast(0)
            (summaryRoom / captionLine).coerceAtMost(2)
        } else (body / captionLine).coerceAtMost(if (kind in listOf("NEXT", "OVERVIEW")) 3 else 2)
        val used = if (compact) when (kind) {
            "SPENDING" -> if (summaryLines == 0) body else summaryLines * captionLine + minOf(overflow, body)
            else -> summaryLines * captionLine
        } else when (kind) {
            "TODAY" -> dayHeading * 2 + 4 + todayCourses * courseRow
            "WEEK" -> weekCapacity * weekRow + overflow
            "TASKS" -> taskCapacity * taskRow + taskOverflow
            "OVERVIEW" -> overviewFixed + overviewCourses * courseRow + overviewTasks * taskRow
            "NEXT" -> nextFixed + nextTitleLines * scaled(30)
            "SPENDING" -> spendingHeight
            else -> 0
        }
        return WidgetLayoutPlan(
            height = height, padding = padding, strip = widthDp >= 240 && height < 100,
            headerHeight = header, footerHeight = footer, bodyHeight = body,
            fontScale = scale, titleLineHeight = titleLine, bodyLineHeight = bodyLine,
            captionLineHeight = captionLine, courseRowHeight = courseRow, taskRowHeight = taskRow,
            overflowHeight = overflow, dayHeadingHeight = dayHeading,
            courseCapacity = courseCapacity, weekRowHeight = weekRow, weekCapacity = weekCapacity,
            taskCapacity = taskCapacity, overviewCourseCapacity = overviewCourses,
            overviewTaskCapacity = overviewTasks, todayCourseCapacity = todayCourses,
            compact = compact, summaryLines = summaryLines, nextTitleLines = nextTitleLines,
            amountHeight = amountHeight, renderedBodyHeight = used
        )
    }
}
