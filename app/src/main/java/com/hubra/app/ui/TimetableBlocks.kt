package com.hubra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hubra.core.CourseOccurrence
import com.hubra.core.Exam
import com.hubra.core.Period
import com.hubra.core.TimetableAppearance
import java.time.LocalDate

/** 节次栏宽度：显示时间时容纳 “08:00”，否则只放节次数字。表头与正文共用，保证列对齐。 */
internal fun timetableGutter(a: TimetableAppearance): Dp = if (a.showTimes) 28.dp else 18.dp

/**
 * 课程块：压暗后的课程色底 + 白色粗体全名（不再缩写），教室以 “@教室” 接在课名后自然换行，教师单独一行。
 * 正文统一无衬线，避免继承标题的宋体。
 */
@Composable
internal fun CourseBlock(o: CourseOccurrence, tint: Color, background: Color, a: TimetableAppearance, modifier: Modifier = Modifier, overlap: Int = 1) {
    val style = TimetableStyle.course(tint, a.opacity, background)
    val size = a.fontSizeSp.toFloat()
    val minor = (size - 1.5f).coerceAtLeast(8.5f)
    Column(modifier.clip(RoundedCornerShape(a.cornerRadiusDp.dp)).background(style.fill).padding(horizontal = 3.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (overlap > 1) Text("重叠 $overlap", fontSize = minor.sp, lineHeight = (minor + 2).sp, fontWeight = FontWeight.Bold, color = style.text, fontFamily = FontFamily.SansSerif)
        Text(o.name, fontSize = size.sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.SemiBold, color = style.text, fontFamily = FontFamily.SansSerif, overflow = TextOverflow.Clip)
        if (o.room.isNotBlank()) Text("@" + o.room, fontSize = minor.sp, lineHeight = (minor + 2.5f).sp, fontWeight = FontWeight.Medium, color = style.text, fontFamily = FontFamily.SansSerif, overflow = TextOverflow.Clip)
        if (a.showTeacher && o.teacher.isNotBlank()) Text(o.teacher, fontSize = minor.sp, lineHeight = (minor + 2).sp, color = style.text.copy(alpha = .85f), fontFamily = FontFamily.SansSerif, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (o.pending) Text("周次待补", fontSize = minor.sp, lineHeight = (minor + 2).sp, color = style.text.copy(alpha = .78f), fontFamily = FontFamily.SansSerif)
    }
}

@Composable
internal fun ExamBlock(exam: Exam, background: Color, a: TimetableAppearance, modifier: Modifier = Modifier) {
    val style = TimetableStyle.course(TimetableStyle.examTint, a.opacity, background)
    val size = a.fontSizeSp.toFloat()
    val minor = (size - 1.5f).coerceAtLeast(8.5f)
    Column(modifier.clip(RoundedCornerShape(a.cornerRadiusDp.dp)).background(style.fill).padding(horizontal = 3.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("考试", fontSize = minor.sp, lineHeight = (minor + 2).sp, fontWeight = FontWeight.Bold, color = style.text, fontFamily = FontFamily.SansSerif)
        Text(exam.name, fontSize = size.sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.SemiBold, color = style.text, fontFamily = FontFamily.SansSerif, overflow = TextOverflow.Clip)
        if (exam.room.isNotBlank()) Text("@" + exam.room, fontSize = minor.sp, lineHeight = (minor + 2.5f).sp, fontWeight = FontWeight.Medium, color = style.text, fontFamily = FontFamily.SansSerif, overflow = TextOverflow.Clip)
        if (a.showTimes) Text("${exam.start}–${exam.end}", fontSize = minor.sp, lineHeight = (minor + 2).sp, color = style.text.copy(alpha = .85f), fontFamily = FontFamily.SansSerif, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 节次栏：节次数字为主，上下课时间小号淡色；无网格线。 */
@Composable
internal fun TimetablePeriodColumn(periods: List<Period>, a: TimetableAppearance, rowHeight: Dp, color: Color) {
    Column(Modifier.width(timetableGutter(a))) {
        periods.forEach { p ->
            Column(Modifier.height(rowHeight).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(p.number.toString(), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = color, fontFamily = FontFamily.SansSerif)
                if (a.showTimes) {
                    Text(p.start, fontSize = 8.5.sp, lineHeight = 10.sp, color = color.copy(alpha = .9f), fontFamily = FontFamily.SansSerif, maxLines = 1)
                    Text(p.end, fontSize = 8.5.sp, lineHeight = 10.sp, color = color.copy(alpha = .9f), fontFamily = FontFamily.SansSerif, maxLines = 1)
                }
            }
        }
    }
}

/** 星期栏：周几在上、日期在下；今天用朱色粗体并在下方加一道短横，不用整块底色。 */
@Composable
internal fun TimetableWeekdayRow(monday: LocalDate, days: Int, a: TimetableAppearance, today: LocalDate) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.tertiary
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Box(Modifier.width(timetableGutter(a)).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            Text("${monday.monthValue}月", fontSize = 10.sp, color = muted, fontFamily = FontFamily.SansSerif)
        }
        repeat(days) { day ->
            val d = monday.plusDays(day.toLong()); val isToday = d == today
            Column(Modifier.weight(1f).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("周" + "一二三四五六日"[day], fontSize = 12.sp, lineHeight = 15.sp, fontFamily = FontFamily.SansSerif,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium, color = if (isToday) accent else MaterialTheme.colorScheme.onSurface)
                Text("${d.monthValue}/${d.dayOfMonth}", fontSize = 10.sp, lineHeight = 13.sp, fontFamily = FontFamily.SansSerif,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = if (isToday) accent else muted)
                Box(Modifier.padding(top = 3.dp).size(width = 14.dp, height = 2.dp).background(if (isToday) accent else Color.Transparent, RoundedCornerShape(1.dp)))
            }
        }
    }
}
