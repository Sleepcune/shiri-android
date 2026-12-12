package com.hubra.app

import com.hubra.app.ai.*
import com.hubra.app.ui.calendarMarker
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
    @Test fun moveUnderstandsOriginalPeriodsAndRelativeWeekWithoutChangingOtherClasses() {
        val original = state.courseRules.single { it.id == "signal-mon" }
        val twoClasses = state.copy(courseRules = state.courseRules + original.copy(id = "other", startPeriod = 1, endPeriod = 2))
        fun resolve(text: String) = CourseMoves.resolve(twoClasses, CourseMoves.parse(text, today, "move")!!)
        val op = resolve("把下星期一第五至六节的信号处理调至星期二第三、四节")
        assertEquals("signal-mon", op.args["ruleId"]?.jsonPrimitive?.content)
        assertEquals("2026-12-15", op.args["movedDate"]?.jsonPrimitive?.content)
        assertEquals(3, op.args["startPeriod"]?.jsonPrimitive?.int)
        assertEquals(4, op.args["endPeriod"]?.jsonPrimitive?.int)
        assertEquals(op, resolve("后天的信号处理第5-6节改到周二3～4节"))
        assertFailsWith<IllegalArgumentException> { resolve("后天的信号处理调到周二") }
        assertFailsWith<IllegalArgumentException> { resolve("后天第5-7节的信号处理调到周二") }
        assertNull(CourseMoves.parse("别把后天的信号处理调到周二", today, "no"))
        assertNull(CourseMoves.parse("把后天的信号处理调到周二可以吗？", today, "no"))
    }

    @Test fun delayedProbeAcrossMidnightIsIndependentOfOtherNotifications() {
        val due = Instant.parse("2026-12-12T15:59:58Z")
        val probe = ScheduledReminder("probe:5", due, "probe", "测试", "", "today")
        assertTrue(ReminderReschedule.canCatchUp(state, probe, due.plusSeconds(10)))
        assertFalse(ReminderReschedule.canCatchUp(state, probe, due.plusSeconds(3601)))
        fun status(offset: Long, exact: Boolean = true, submitted: Boolean? = null) =
            ReminderProbe.describe(5, due, exact, due.plusSeconds(offset),
                submitted?.let { due.plusSeconds(10) }, submitted == true)
        assertContains(status(-1), "等待触发")
        assertContains(status(20), "已到点")
        assertContains(status(61), "电池限制")
        assertContains(status(62, false), "非精确提醒可能延迟")
        assertContains(status(3601), "已过期")
        assertContains(status(3601, submitted = true), "延迟 10 秒，已提交系统")
        assertContains(status(3601, submitted = false), "已接收但未提交")
    }

    @Test fun calendarMarkerFollowsExamAcrossEditsWithoutMatchingOtherEvents() {
        val exam = Exam("id", "default", "数学", "2026-12-19", "13:35", "15:00")
        val marker = exam.calendarMarker("app")
        assertEquals(marker, exam.copy(date = "2026-12-20", name = "数学期末").calendarMarker("app"))
        assertNotEquals(marker, exam.copy(id = "id2").calendarMarker("app"))
        assertNotEquals(marker, exam.calendarMarker("app.preview"))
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
