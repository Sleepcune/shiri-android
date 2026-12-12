package com.hubra.app

import com.hubra.app.ui.NavigationState
import com.hubra.app.ui.ScreenKey
import com.hubra.app.ui.key
import com.hubra.app.ui.isOverdueTask
import com.hubra.app.ui.mergeMealAttachmentIds
import com.hubra.app.ui.reportSummary
import com.hubra.app.ui.formatConversationForCopy
import com.hubra.app.ui.expiredTaskOccurrences
import com.hubra.core.InitialData
import com.hubra.core.Task
import com.hubra.core.TaskCompletion
import java.time.LocalDate
import com.hubra.core.Message
import org.junit.Test
import kotlin.test.*

class NavigationStateTest {
    @Test fun launchStartsWithConversation() { assertEquals("chat", NavigationState().route) }
    @Test fun settingsReturnsToOriginalTabAndNestedPagesPopOneAtATime() {
        val state = NavigationState().tab("ledger").push("settings").push("settings:backup")
        assertEquals("settings", state.back()!!.route)
        assertEquals("ledger", state.back()!!.back()!!.route)
    }
    @Test fun mainTabReturnsToChatBeforeExiting() {
        assertEquals("chat", NavigationState().tab("timetable").back()!!.route)
        assertNull(NavigationState().back())
    }
    @Test fun changingTabsDoesNotLeaveSettingsInBackStack() {
        assertEquals("tasks", NavigationState().push("settings").tab("tasks").route)
        assertEquals("chat", NavigationState().push("settings").tab("tasks").back()!!.route)
    }
    @Test fun repeatedRouteDoesNotDuplicateStack() {
        assertEquals(1, NavigationState().push("settings").push("settings").stack.size)
    }

    @Test fun screenKeyKeepsNestedPageIdentity() {
        assertEquals(ScreenKey("settings:backup"), key("settings:backup"))
        assertEquals("settings:backup", key("settings:backup").value)
    }

    @Test fun overdueTaskRequiresPastDateAndIncompleteState() {
        assertTrue(isOverdueTask("2026-10-10", false, "2026-10-11"))
        assertFalse(isOverdueTask("2026-10-10", true, "2026-10-11"))
        assertFalse(isOverdueTask(null, false, "2026-10-11"))
    }

    @Test fun completedYesterdayDoesNotMakeRecurringTaskExpiredToday() {
        val task=Task("daily","喝水",date="2026-10-07",repeat="daily")
        val state=InitialData.create().copy(tasks=listOf(task),taskCompletions=listOf(TaskCompletion("done","daily","2026-10-07","2026-10-07T08:00:00Z")))
        assertTrue(expiredTaskOccurrences(state,LocalDate.parse("2026-10-08")).isEmpty())
    }

    @Test fun incompleteRecurringTaskHasAnExpiredOccurrenceAfterMissedDay() {
        val state=InitialData.create().copy(tasks=listOf(Task("daily","喝水",date="2026-10-07",repeat="daily",carryOver=true)))
        assertTrue(expiredTaskOccurrences(state,LocalDate.parse("2026-10-08")).any{it.task.id=="daily"})
    }

    @Test fun mealAttachmentEditAddsAndRemovesWithoutDuplicates() {
        assertEquals(listOf("a", "c"), mergeMealAttachmentIds(listOf("a", "b"), listOf("c", "a"), listOf("b")))
    }

    @Test fun reportSummaryCollapsesLongContent() {
        assertEquals("第一行\n第二行\n…", reportSummary("第一行\n第二行\n第三行", 2))
    }

    @Test fun conversationCopyContainsRolesAndTextOnly() {
        val messages=listOf(
            Message("u","user","记一笔", "2026-11-01T00:00:00Z"),
            Message("a","assistant","已完成", "2026-11-01T00:00:01Z")
        )
        assertEquals("你：\n记一笔\n\n素日：\n已完成", formatConversationForCopy(messages))
    }
}
