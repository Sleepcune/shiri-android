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

/** 最窄的一行回退仍必须完整显示今、明两个数量，而不是只存在于被省略的 text 属性。 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalGlanceApi::class)
class WidgetEssentialTextTest {
    @Test fun narrowTwoDayCountsAndPendingMarkerAreNotEllipsized() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val configured = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { fontScale = 2f })
        for (widget in listOf(TodayCoursesWidget(), NextCourseWidget())) {
            val views = widget.compose(configured, id = AppWidgetId(4), size = DpSize(120.dp, 51.dp), state = emptyPreferences())
            var texts = emptyList<TextView>()
            instrumentation.runOnMainSync {
                val view = views.apply(configured, FrameLayout(configured))
                val width = (120 * configured.resources.displayMetrics.density).toInt()
                val height = (51 * configured.resources.displayMetrics.density).toInt()
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, width, height)
                fun collect(v: View): List<TextView> = if (v is TextView) listOf(v) else if (v is ViewGroup)
                    (0 until v.childCount).flatMap { collect(v.getChildAt(it)) } else emptyList()
                texts = collect(view)
            }
            val essential = if (widget is TodayCoursesWidget) texts.filter { it.text.contains("今") || it.text.contains("明") }
                else texts.filter { it.text.contains("待补") }
            assertTrue("No essential text in ${texts.map { it.text }}", essential.isNotEmpty())
            if (widget is TodayCoursesWidget) assertTrue(essential.joinToString { it.text }.contains("明"))
            for (text in essential) {
                val layout = text.layout
                assertNotNull(layout)
                assertEquals("${widget.javaClass.simpleName}: ${text.text}", 0, layout.getEllipsisCount(0))
            }
        }
    }
}
