package com.hubra.app

import com.hubra.app.ui.allocateCourseRows
import com.hubra.app.ui.courseDayGroups
import com.hubra.core.InitialData
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CourseDayGroupsTest {
    @Test fun includesCoursesForExactlyTodayAndTomorrowInScheduleOrder() {
        val today = LocalDate.parse("2026-10-07")
        val groups = courseDayGroups(InitialData.create(), today)

        assertEquals(listOf(today, today.plusDays(1)), groups.map { it.date })
        assertEquals(listOf("控制系统建模", "生成式人工智能高级应用", "矩阵论基础"), groups[0].courses.map { it.name })
        assertEquals(listOf("工程泛函", "中国式现代化的理论与实践"), groups[1].courses.map { it.name })
    }

    @Test fun allocatesLimitedRowsAcrossTodayAndTomorrow() {
        assertEquals(1 to 1, allocateCourseRows(todayCount = 4, tomorrowCount = 3, capacity = 2))
        assertEquals(2 to 1, allocateCourseRows(todayCount = 4, tomorrowCount = 3, capacity = 3))
        assertEquals(0 to 2, allocateCourseRows(todayCount = 0, tomorrowCount = 3, capacity = 2))
        assertEquals(0 to 0, allocateCourseRows(todayCount = 4, tomorrowCount = 3, capacity = 0))
    }
}
