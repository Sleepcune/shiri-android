package com.hubra.app

import com.hubra.app.widgets.WidgetLayoutPolicy
import kotlin.test.*

class WidgetLayoutPolicyTest {
    @Test fun compactCourseCardKeepsThreeFactsWithinItsBody() {
        val plan = WidgetLayoutPolicy.forSize("NEXT", 140f, 100f)
        assertTrue(plan.bodyHeight >= 56)
        assertTrue(plan.reservedHeight + 56 <= 100)
        assertTrue(plan.titleSp in 14..16)
        assertTrue(plan.courseRowHeight >= 34)
    }
    @Test fun shortWideWidgetUsesOneStripInsteadOfTallHeaderAndFooter() {
        val plan = WidgetLayoutPolicy.forSize("NEXT", 280f, 70f)
        assertTrue(plan.strip)
        assertEquals(0, plan.headerHeight)
        assertEquals(0, plan.footerHeight)
        assertTrue(plan.bodyHeight >= 48)
    }
    @Test fun resizingChangesTaskCapacityAndPreservesOverflowBudget() {
        val small = WidgetLayoutPolicy.forSize("TASKS", 140f, 100f)
        val medium = WidgetLayoutPolicy.forSize("TASKS", 280f, 160f)
        val large = WidgetLayoutPolicy.forSize("TASKS", 280f, 320f)
        assertTrue(small.taskCapacity <= medium.taskCapacity)
        assertTrue(medium.taskCapacity < large.taskCapacity)
        listOf(small, medium, large).forEach {
            assertTrue(it.taskCapacity * it.taskRowHeight + it.taskOverflowHeight <= it.bodyHeight)
            assertTrue(it.reservedHeight + it.bodyHeight <= it.height)
        }
    }
    @Test fun rowsDoNotClipAtCapacityBoundaryOrWideSeventyDpHeight() {
        listOf(70f, 100f, 119f, 120f, 159f, 160f, 319f, 320f).forEach { height ->
            listOf("TODAY", "TASKS", "WEEK").forEach { kind ->
                val plan = WidgetLayoutPolicy.forSize(kind, 280f, height)
                assertTrue(plan.courseCapacity * plan.courseRowHeight + plan.overflowHeight <= plan.bodyHeight)
                assertTrue(plan.taskCapacity * plan.taskRowHeight + plan.taskOverflowHeight <= plan.bodyHeight)
                assertTrue(plan.weekCapacity * plan.weekRowHeight + plan.overflowHeight <= plan.bodyHeight)
            }
        }
    }
    @Test fun todayWidgetKeepsRoomForBothDayLabelsAndAtLeastOneCoursePerDay() {
        val compact = WidgetLayoutPolicy.forSize("TODAY", 280f, 100f)
        val medium = WidgetLayoutPolicy.forSize("TODAY", 280f, 160f)

        assertEquals(0, compact.todayCourseCapacity)
        assertEquals(2, medium.todayCourseCapacity)
        assertTrue(2 * medium.dayHeadingHeight + medium.todayCourseCapacity * medium.courseRowHeight + 4 <= medium.bodyHeight)
    }

    @Test fun launcherWidgetGeometryAccountsForAccessibleFontScale() {
        val standard = WidgetLayoutPolicy.forSize("TODAY", 280f, 160f)
        val enlarged = WidgetLayoutPolicy.forSize("TODAY", 280f, 160f, fontScale = 1.6f)

        assertTrue(enlarged.headerHeight > standard.headerHeight)
        assertTrue(enlarged.courseRowHeight > standard.courseRowHeight)
        assertTrue(enlarged.dayHeadingHeight > standard.dayHeadingHeight)
        assertTrue(2 * enlarged.dayHeadingHeight + enlarged.todayCourseCapacity * enlarged.courseRowHeight + enlarged.overflowHeight <= enlarged.bodyHeight)
    }

    @Test fun everyWidgetBudgetFitsRowsHeadersAndOverflowAtSupportedHostSizes() {
        val sizes = listOf(110f to 70f, 110f to 90f, 120f to 51f, 140f to 70f, 140f to 100f, 280f to 70f, 280f to 160f, 276f to 220f, 280f to 320f)
        val kinds = listOf("NEXT", "TODAY", "WEEK", "TASKS", "SPENDING", "OVERVIEW")
        for (scale in listOf(1f, 1.3f, 1.6f, 2f)) for (kind in kinds) for ((width, height) in sizes) {
            val plan = WidgetLayoutPolicy.forSize(kind, width, height, fontScale = scale)
            val message = "$kind $width×$height font=$scale"
            assertTrue(plan.reservedHeight + plan.bodyHeight <= plan.height, message)
            assertTrue(plan.renderedBodyHeight <= plan.bodyHeight, message)
            if (plan.compact) {
                assertTrue(plan.summaryLines * plan.captionLineHeight <= plan.bodyHeight, message)
            } else when (kind) {
                "TODAY" -> assertTrue(2 * plan.dayHeadingHeight + plan.todayCourseCapacity * plan.courseRowHeight + plan.sectionGap <= plan.bodyHeight, message)
                "TASKS" -> assertTrue(plan.taskCapacity * plan.taskRowHeight + plan.taskOverflowHeight <= plan.bodyHeight, message)
                "WEEK" -> assertTrue(plan.weekCapacity * plan.weekRowHeight + plan.overflowHeight <= plan.bodyHeight, message)
                "OVERVIEW" -> assertTrue(2 * plan.dayHeadingHeight + plan.sectionGap + plan.overviewCourseCapacity * plan.courseRowHeight + plan.overviewTaskCapacity * plan.taskRowHeight + plan.overflowHeight <= plan.bodyHeight, message)
                "NEXT" -> assertTrue(8 + 6 + 6 + 2 * plan.captionLineHeight + plan.bodyLineHeight + plan.nextTitleLines * plan.featureLineHeight <= plan.bodyHeight, message)
                "SPENDING" -> assertTrue(8 + 6 + 2 * plan.captionLineHeight + plan.amountHeight + plan.overflowHeight <= plan.bodyHeight, message)
            }
        }
    }

    @Test fun compactHeaderDoesNotCrowdOutEnlargedTwoLineSummary() {
        val plan = WidgetLayoutPolicy.forSize("TODAY", 140f, 100f, fontScale = 2f)
        // Two 11sp CJK summary lines need a conservative 16dp line box each, scaled.
        assertTrue(plan.bodyHeight >= 64, "summary body is only ${plan.bodyHeight}dp")
    }

    @Test fun typographyUsesReadableHierarchyAtCompactSizes() {
        val plan = WidgetLayoutPolicy.forSize("TODAY", 280f, 160f)
        assertTrue(plan.titleSp in 14..16)
        assertTrue(plan.courseRowHeight >= 34)
    }

    @Test fun overviewUsesSummaryOnSmallSizesAndBalancedSectionsOnTallSizes() {
        val small = WidgetLayoutPolicy.forSize("OVERVIEW", 140f, 100f)
        val large = WidgetLayoutPolicy.forSize("OVERVIEW", 280f, 320f)
        assertEquals(0, small.overviewTaskCapacity)
        assertTrue(large.overviewTaskCapacity >= 3)
        assertTrue(large.overviewCourseCapacity >= 1)
        assertTrue(large.overviewCourseCapacity * large.courseRowHeight + large.overviewTaskCapacity * large.taskRowHeight + 36 <= large.bodyHeight)
    }

    @Test fun primaryCourseAndTaskTextStaysLargerThanSupportingFacts() {
        val plan = WidgetLayoutPolicy.forSize("TASKS", 280f, 160f)
        assertTrue(plan.bodySp >= 14, "primary course/task text should not read like auxiliary metadata")
        assertTrue(plan.bodySp > plan.captionSp)
    }

    @Test fun minimumTasksCardKeepsOneTappableCompletionRowAndAddPath() {
        val plan = WidgetLayoutPolicy.forSize("TASKS", 140f, 100f)

        assertTrue(plan.headerHeight > 0, "title must remain a route to the task list")
        assertEquals(20, plan.footerHeight, "separate add-task action must remain available")
        assertEquals(44, plan.taskRowHeight, "completion target must remain 44dp")
        assertEquals(44, plan.bodyHeight)
        assertEquals(1, plan.taskCapacity, "one completion row must fit without a see-all row")
        assertEquals(0, plan.taskOverflowHeight, "title already supplies navigation at the minimum size")
        assertFalse(plan.compact, "completion row must not be replaced by a text summary")
    }

    @Test fun compactSpendingReservesSpaceForBothLedgerSummaryAndQuickEntry() {
        val plan = WidgetLayoutPolicy.forSize("SPENDING", 140f, 120f)

        assertTrue(plan.compact)
        assertTrue(plan.summaryLines >= 2, "compact ledger summary should retain both facts")
        assertTrue(plan.renderedBodyHeight >= plan.summaryLines * plan.captionLineHeight + plan.overflowHeight,
            "quick-entry target must get its own row in addition to the ledger summary")
        assertTrue(plan.renderedBodyHeight <= plan.bodyHeight)
    }

    @Test fun normalWeekCardCanShowAllSevenDayRows() {
        val plan = WidgetLayoutPolicy.forSize("WEEK", 280f, 320f)

        assertEquals(7, plan.weekCapacity, "don't filter earlier week days out of the visible rows")
        assertTrue(plan.weekRowHeight >= plan.bodyLineHeight, "week row must fit enlarged single-line text")
        assertTrue(plan.weekCapacity * plan.weekRowHeight + plan.overflowHeight <= plan.bodyHeight)
        assertEquals(0, plan.weekHiddenDays)
        for (scale in listOf(1.3f, 1.6f, 2f)) {
            val enlarged = WidgetLayoutPolicy.forSize("WEEK", 280f, 320f, scale)
            assertEquals(7 - enlarged.weekCapacity, enlarged.weekHiddenDays,
                "hidden-day count must use the complete week, not just future/nonempty days")
            assertTrue(enlarged.weekCapacity * enlarged.weekRowHeight + enlarged.overflowHeight <= enlarged.bodyHeight)
        }
    }
}
