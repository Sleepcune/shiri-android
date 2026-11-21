package com.hubra.app

import android.content.res.Configuration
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

/** 真实 Android Glance 合成/RemoteViews inflation 回归，不替代启动器截图验收。 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalGlanceApi::class)
class WidgetRenderingTest {
    @Test fun allSixWidgetsComposeAndInflateWithoutErrorLayout() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val widgets = listOf(NextCourseWidget(), TodayCoursesWidget(), WeekCoursesWidget(), TasksWidget(), SpendingWidget(), OverviewWidget())
        for (scale in listOf(1f, 1.6f, 2f)) for (size in listOf(DpSize(110.dp, 70.dp), DpSize(110.dp, 90.dp), DpSize(140.dp, 51.dp), DpSize(276.dp, 160.dp), DpSize(276.dp, 360.dp))) for (widget in widgets) {
            val configured = context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = scale })
            val views = widget.compose(configured, id = AppWidgetId(4), size = size, state = emptyPreferences())
            var text = ""
            val clipped = mutableListOf<String>()
            instrumentation.runOnMainSync {
                val view = views.apply(configured, FrameLayout(configured))
                val width = (size.width.value * configured.resources.displayMetrics.density).toInt()
                val height = (size.height.value * configured.resources.displayMetrics.density).toInt()
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, width, height)
                fun check(v: View) {
                    if (v is TextView && v.text.isNotBlank()) {
                        val metrics = v.paint.fontMetricsInt
                        if (v.height < metrics.descent - metrics.ascent) clipped += "${v.text}: ${v.height} < ${metrics.descent - metrics.ascent}"
                    }
                    if (v is ViewGroup) (0 until v.childCount).forEach { check(v.getChildAt(it)) }
                }
                check(view)
                fun collect(v: View): List<String> = if (v is TextView) listOf(v.text.toString()) else
                    if (v is ViewGroup) (0 until v.childCount).flatMap { collect(v.getChildAt(it)) } else emptyList()
                text = collect(view).joinToString("\n")
            }
            assertFalse("${widget.javaClass.simpleName}: $text", text.contains("Can't show content"))
            assertTrue("${widget.javaClass.simpleName} rendered no text", text.isNotBlank())
            assertTrue("${widget.javaClass.simpleName} $size font=$scale clipped $clipped", clipped.isEmpty())
        }
    }
}
