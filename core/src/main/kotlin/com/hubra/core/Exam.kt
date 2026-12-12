package com.hubra.core

import java.time.*
import kotlinx.serialization.Serializable

@Serializable
data class Exam(
    val id: String, val semesterId: String, val name: String,
    val date: String, val start: String, val end: String,
    val room: String = "", val seat: String = "", val requirements: String = "",
    val courseId: String? = null, val reminderMinutes: List<Int> = listOf(1440,60),
    val version: Long = 1, val deleted: Boolean = false
) {
    fun validate(state: AppState) {
        require(id.isNotBlank() && name.isNotBlank()) { "请填写考试科目" }
        require(state.semesters.any { it.id == semesterId }) { "考试所属学期不存在" }
        require(courseId == null || state.courses.any { it.id == courseId && it.semesterId == semesterId }) { "关联课程不属于该学期" }
        LocalDate.parse(date)
        require(start.length == 5 && end.length == 5 && LocalTime.parse(start) < LocalTime.parse(end)) { "请填写同一天内正确的考试起止时间 HH:mm" }
        require(reminderMinutes.distinct().size == reminderMinutes.size && reminderMinutes.size <= 5 &&
            reminderMinutes.all { it in 0..10080 }) { "最多 5 次提醒，提前时间应在 0 到 10080 分钟内" }
    }

    fun startAt(zone: ZoneId) = LocalDateTime.parse("${date}T$start").atZone(zone).toInstant()
    fun endAt(zone: ZoneId) = LocalDateTime.parse("${date}T$end").atZone(zone).toInstant()
    fun details() = listOf(date, "$start–$end",room,if(seat.isBlank()) "" else "座位 $seat",requirements)
        .filter { it.isNotBlank() }.joinToString(" · ")

    fun conflicts(state: AppState): List<String> {
        val classes = CoreFunctions.occurrences(state,LocalDate.parse(date))
            .filter { it.start < end && start < it.end }.map { it.name }
        return classes + state.exams.filter { !it.deleted && it.id != id && it.date == date &&
            it.start < end && start < it.end }.map { it.name + "考试" }
    }
}

fun AppState.currentExams() = exams.filter { !it.deleted && it.semesterId == settings.activeSemesterId }
    .sortedWith(compareBy<Exam> { it.date }.thenBy { it.start })

fun Exam.countdown(now: Instant, zone: ZoneId = CoreFunctions.zone): String {
    val startAt = startAt(zone)
    if (now >= endAt(zone)) return "已结束"
    if (now >= startAt) return "考试中"
    val minutes = (Duration.between(now, startAt).toMillis() + 59999) / 60000
    val days = java.time.temporal.ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), LocalDate.parse(date))
    return when {
        minutes < 60 -> "还有 ${minutes.coerceAtLeast(1)} 分钟"
        minutes < 1440 -> "还有 ${minutes / 60} 小时" + if (minutes % 60 == 0L) "" else " ${minutes % 60} 分钟"
        else -> "还有 $days 天"
    }
}

fun AppState.examAgenda(now: Instant): List<Exam> {
    val (finished, upcoming) = currentExams().partition { it.endAt(CoreFunctions.zone) <= now }
    return upcoming + finished.asReversed()
}
