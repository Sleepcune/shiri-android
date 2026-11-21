package com.hubra.app.ui

import com.hubra.core.AppState
import com.hubra.core.CoreFunctions
import com.hubra.core.CourseOccurrence
import java.time.LocalDate

/** One dated section in the two-day course preview. */
data class CourseDayGroup(val date: LocalDate, val courses: List<CourseOccurrence>)

/** Returns the full, ordered timetable for today and the following day. */
fun courseDayGroups(state: AppState, today: LocalDate): List<CourseDayGroup> =
    (0L..1L).map { offset ->
        val date = today.plusDays(offset)
        CourseDayGroup(date, CoreFunctions.occurrences(state, date))
    }

/** Share a finite preview budget evenly without hiding either day when space allows. */
fun allocateCourseRows(todayCount: Int, tomorrowCount: Int, capacity: Int): Pair<Int, Int> {
    val todayTotal = todayCount.coerceAtLeast(0)
    val tomorrowTotal = tomorrowCount.coerceAtLeast(0)
    val limit = capacity.coerceAtLeast(0)
    var todayVisible = 0
    var tomorrowVisible = 0

    repeat(limit) {
        val hasToday = todayVisible < todayTotal
        val hasTomorrow = tomorrowVisible < tomorrowTotal
        when {
            !hasToday && !hasTomorrow -> return todayVisible to tomorrowVisible
            hasToday && (!hasTomorrow || todayVisible <= tomorrowVisible) -> todayVisible++
            else -> tomorrowVisible++
        }
    }
    return todayVisible to tomorrowVisible
}
