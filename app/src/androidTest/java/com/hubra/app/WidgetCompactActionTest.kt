package com.hubra.app

import android.app.Instrumentation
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
import com.hubra.core.CoreFunctions
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 显式模拟器 fixture 存在时才执行：最小尺寸的真实 RemoteViews 动作回归。 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalGlanceApi::class)
class WidgetCompactActionTest {
    @Test fun minimumCardsRetainCompletionAndQuickEntry() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(java.io.File(context.filesDir, "widget-qa-original.json").exists())
        val before = context.hubra.repository.snapshot()
        val item = CoreFunctions.tasksForDate(before, LocalDate.now(CoreFunctions.zone)).firstOrNull { !it.completed }
        assumeTrue(item != null)
        val task = item!!
        val taskViews = TasksWidget().compose(context, id = AppWidgetId(7), size = DpSize(140.dp, 100.dp), state = emptyPreferences())
        var completion: View? = null
        instrumentation.runOnMainSync {
            val root = taskViews.apply(context, FrameLayout(context))
            fun find(v: View) {
                if (v.contentDescription?.toString() == "完成待办：${task.task.title}") completion = v
                if (v is ViewGroup) (0 until v.childCount).forEach { find(v.getChildAt(it)) }
            }
            find(root)
            assertNotNull("Minimum-size completion action missing", completion)
            var target = completion!!
            while (!target.isClickable && target.parent is View) target = target.parent as View
            assertTrue("No actionable ancestor for completion", target.isClickable)
            assertTrue(target.performClick())
        }
        val until = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < until && context.hubra.repository.snapshot().tasks.first { it.id == task.task.id }.completed.not()) delay(150)
        assertTrue(context.hubra.repository.snapshot().tasks.first { it.id == task.task.id }.completed)
        val spendingViews = SpendingWidget().compose(context, id = AppWidgetId(5), size = DpSize(140.dp, 120.dp), state = emptyPreferences())
        val monitor = object : Instrumentation.ActivityMonitor() {
            var seen = false
            override fun onStartActivity(intent: android.content.Intent?): Instrumentation.ActivityResult? {
                if (intent?.component?.className == "com.hubra.app.MainActivity") {
                    assertEquals("ledger", intent.getStringExtra("page"))
                    assertEquals("add_transaction", intent.getStringExtra("action"))
                    seen = true
                    return Instrumentation.ActivityResult(android.app.Activity.RESULT_CANCELED, null)
                }
                return null
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            instrumentation.runOnMainSync {
                val root = spendingViews.apply(context, FrameLayout(context))
                fun find(v: View): View? {
                    if (v is TextView && v.text.contains("快速记账")) return v
                    if (v is ViewGroup) (0 until v.childCount).forEach { find(v.getChildAt(it))?.let { found -> return found } }
                    return null
                }
                val quick = find(root)
                assertNotNull("Minimum spending quick entry missing", quick)
                var target = quick!!
                while (!target.isClickable && target.parent is View) target = target.parent as View
                assertTrue("No actionable ancestor for Quick Entry", target.isClickable)
                assertTrue(target.performClick())
            }
            // PendingIntent 经系统直接启动 Activity，不一定经过 Instrumentation.execStartActivity。
            // 读真实 resumed Activity 的 intent，而不是把监控回调未触发误报为路由失败。
            var actual: android.content.Intent? = null
            val launchDeadline = System.currentTimeMillis() + 8_000
            while (actual == null && System.currentTimeMillis() < launchDeadline) {
                instrumentation.runOnMainSync {
                    actual = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                        .filterIsInstance<MainActivity>().firstOrNull()?.intent
                }
                if (actual == null) delay(150)
            }
            assertNotNull("Quick Entry did not open MainActivity", actual)
            assertEquals("ledger", actual!!.getStringExtra("page"))
            assertEquals("add_transaction", actual!!.getStringExtra("action"))
        } finally { instrumentation.removeMonitor(monitor) }
    }
}
