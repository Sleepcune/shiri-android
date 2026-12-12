package com.hubra.app

import com.hubra.app.ai.*
import com.hubra.app.system.*
import com.hubra.core.*
import java.time.*
import kotlinx.serialization.json.*
import kotlin.test.*

class PlanningRegressionTest {
    private val today=LocalDate.parse("2026-12-12")
    private val now=Instant.parse("2026-12-12T05:00:00Z")
    private val state=InitialData.create()
    @Test fun moveResolvesActualOccurrenceAndUpdatesInsteadOfDuplicating() {
        fun move(s:AppState,text:String)=DomainEngine.apply(s,CourseMoves.resolve(s,CourseMoves.parse(text,today,text)!!),now)
        val first=move(state,"把下周一的信号处理移到周二第3-4节")
        assertEquals("success",first.result.status,first.result.message)
        val again=move(first.state,"下周二信号处理调到周六")
        assertEquals("success",again.result.status)
        assertEquals("2026-12-14",again.state.courseExceptions.single().date)
        assertEquals("2026-12-19",again.state.courseExceptions.single().movedDate)
        assertEquals(3,again.state.courseExceptions.single().startPeriod)
        assertEquals(state.courseRules,again.state.courseRules)
        assertTrue(CoreFunctions.occurrences(again.state,LocalDate.parse("2026-12-15")).isEmpty())
        assertNull(CourseMoves.parse("不要把下周一的信号处理移到周二",today,"no"))
        val conflict=move(state,"把下周一的信号处理移到周五")
        assertEquals("conflict",conflict.result.status)
        assertTrue(conflict.state.courseExceptions.isEmpty())
    }
    @Test fun examAlarmTracksChangesAndDoesNotDependOnClassPeriods() {
        val exam=Exam("exam-1","default","考试","2026-12-19","13:35","15:00",reminderMinutes=listOf(10080,1440,60))
        val s=state.copy(exams=listOf(exam))
        val alarms=ReminderPlan.build(s,now).filter { it.kind=="exam" }
        assertEquals(3,alarms.size)
        assertEquals(now.plusSeconds(35*60L),alarms.first().at)
        assertTrue(alarms.all { ReminderPlan.isCurrent(s,it) })
        assertFalse(ReminderPlan.isCurrent(s.copy(exams=listOf(exam.copy(date="2026-12-21"))),alarms.first()))
        assertTrue(ReminderPlan.build(s.copy(exams=listOf(exam.copy(deleted=true))),now).none{it.kind=="exam"})
        assertTrue(ApiProtocol.permitsInMode("exam","exam.create"))
        assertFalse(ApiProtocol.permitsInMode("exam","transaction.create"))
        assertFalse(ApiProtocol.permitsInMode("course","course.move"))
    }
}
