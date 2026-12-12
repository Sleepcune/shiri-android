package com.hubra.core

import java.time.Instant
import kotlin.test.*

class ExamAgendaTest {
    private val exam = Exam("math", "default", "数学", "2026-12-21", "10:00", "12:00")
    private val start = Instant.parse("2026-12-21T02:00:00Z")

    @Test fun clockUsesActualMinutesAndEndTime() {
        assertEquals("还有 2 天", exam.countdown(start.minusSeconds(172800)))
        assertEquals("还有 1 小时 5 分钟", exam.countdown(start.minusSeconds(3900)))
        assertEquals("还有 1 分钟", exam.countdown(start.minusMillis(1)))
        assertEquals("考试中", exam.countdown(start))
        assertEquals("已结束", exam.countdown(start.plusSeconds(7200)))
    }

    @Test fun agendaPutsNextExamBeforeFinishedOnesEvenOnSameDay() {
        val state = InitialData.create().copy(exams = listOf(exam,
            exam.copy(id = "later", start = "13:00", end = "15:00"),
            exam.copy(id = "old", date = "2026-12-20"),
            exam.copy(id = "deleted", deleted = true),
            exam.copy(id = "other", semesterId = "other")))
        assertEquals(listOf("later", "math", "old"), state.examAgenda(start.plusSeconds(7200)).map { it.id })
    }
}
