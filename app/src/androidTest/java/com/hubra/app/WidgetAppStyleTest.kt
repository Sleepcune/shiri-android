package com.hubra.app

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.emptyPreferences
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.compose
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hubra.app.widgets.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 视觉约定：应用标题不是粗黑体；支出标题不在同一组件重复。实际美感仍用桌面截图验收。 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalGlanceApi::class)
class WidgetAppStyleTest {
    @Test fun declaredSmallSizesRetainVisiblePendingClockAndQuickEntry() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val base = instrumentation.targetContext
        org.junit.Assume.assumeTrue(java.io.File(base.filesDir, "widget-qa-original.json").exists())
        val course = com.hubra.core.CoreFunctions.nextCourse(base.hubra.repository.snapshot(), java.time.Instant.now())!!
        assertTrue("explicit fixture must provide a pending next course", course.pending)
        for (scale in listOf(1f, 1.6f, 2f)) for (size in listOf(DpSize(110.dp, 70.dp), DpSize(110.dp, 90.dp))) {
            val context = base.createConfigurationContext(android.content.res.Configuration(base.resources.configuration).apply { fontScale = scale })
            for (widget in listOf(NextCourseWidget(), SpendingWidget())) {
                val views = widget.compose(context, id = AppWidgetId(4), size = size, state = emptyPreferences())
                instrumentation.runOnMainSync {
                    val root = views.apply(context, FrameLayout(context))
                    val density = context.resources.displayMetrics.density
                    root.measure(View.MeasureSpec.makeMeasureSpec((size.width.value*density).toInt(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec((size.height.value*density).toInt(), View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                    fun collect(view: View): List<TextView> = if (view is TextView) listOf(view) else if (view is ViewGroup)
                        (0 until view.childCount).flatMap { collect(view.getChildAt(it)) } else emptyList()
                    val texts = collect(root)
                    if (widget is NextCourseWidget) {
                        val pending = texts.firstOrNull { it.text.contains("待补") }
                        val clock = texts.firstOrNull { it.text.contains(course.start) }
                        assertNotNull("$size font=$scale missing pending", pending)
                        assertNotNull("$size font=$scale missing clock", clock)
                        listOf(pending!!, clock!!).forEach { text ->
                            val layout = text.layout
                            val start = if (text === pending) text.text.indexOf("待补") else text.text.indexOf(course.start)
                            val end = start + if (text === pending) 2 else course.start.length
                            val ellipsis = layout.getEllipsisStart(0)
                            assertTrue("$size font=$scale required text ellipsized: ${text.text}", layout.getEllipsisCount(0) == 0 || ellipsis >= end)
                        }
                    } else {
                        val quick = texts.firstOrNull { it.text.contains("记账") || it.text.toString() == "＋" }
                        assertNotNull("$size font=$scale quick entry missing", quick)
                        var owner: View = quick!!
                        while (!owner.isClickable && owner.parent is View) owner = owner.parent as View
                        assertTrue("quick-entry target not actionable", owner.isClickable)
                    }
                }
            }
        }
    }

    @Test fun enlargedNarrowHeadersAndWeekdayLabelsRemainReadable() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val base = instrumentation.targetContext
        val context = base.createConfigurationContext(android.content.res.Configuration(base.resources.configuration).apply { fontScale = 2f })
        for (widget in listOf(NextCourseWidget(), SpendingWidget(), WeekCoursesWidget())) {
            val size = if (widget is WeekCoursesWidget) DpSize(276.dp, 360.dp) else DpSize(125.dp, 176.dp)
            val views = widget.compose(context, id = AppWidgetId(4), size = size, state = emptyPreferences())
            instrumentation.runOnMainSync {
                val root = views.apply(context, FrameLayout(context))
                val density = context.resources.displayMetrics.density
                root.measure(View.MeasureSpec.makeMeasureSpec((size.width.value*density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((size.height.value*density).toInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                fun collect(view: View): List<TextView> = if (view is TextView) listOf(view) else if (view is ViewGroup)
                    (0 until view.childCount).flatMap { collect(view.getChildAt(it)) } else emptyList()
                val texts = collect(root)
                val required = listOf(texts.first()) + texts.filter { it.text.toString().matches(Regex("周[一二三四五六日]")) }
                required.forEach { text -> assertEquals("${widget.javaClass.simpleName}: ${text.text}", 0, text.layout.getEllipsisCount(0)) }
            }
        }
    }

    @Test fun appStyleUsesRegularEditorialHeadingWithoutRepeatedSpendingCaption() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        for (widget in listOf(NextCourseWidget(), SpendingWidget())) {
            val views = widget.compose(context, id = AppWidgetId(4), size = DpSize(276.dp, 270.dp), state = emptyPreferences())
            instrumentation.runOnMainSync {
                val root = views.apply(context, FrameLayout(context))
                fun collect(view: View): List<TextView> = if (view is TextView) listOf(view) else if (view is ViewGroup)
                    (0 until view.childCount).flatMap { collect(view.getChildAt(it)) } else emptyList()
                val texts = collect(root)
                val heading = texts.first { it.text.toString() == if (widget is NextCourseWidget) "下一节课" else "今日支出" }
                assertFalse("App headings use a regular serif, not synthetic bold", heading.typeface.isBold)
                if (widget is SpendingWidget) assertEquals("One visible expense heading per widget", 1, texts.count { it.text.toString() == "今日支出" })
            }
        }
    }
}
