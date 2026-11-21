package com.hubra.app

import android.appwidget.AppWidgetManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hubra.app.widgets.Widgets
import com.hubra.core.*
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 仅在显式传入 widgetFixture 参数的模拟器中布置/还原人工测试数据。 */
@RunWith(AndroidJUnit4::class)
class WidgetLauncherFixtureTest {
    @Test fun explicitEmulatorFixtureCommand() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val command = args.getString("widgetFixture")
        assumeTrue(command in listOf("seed", "empty", "restore", "configure", "verifyCompleted"))
        assertTrue("Fixture commands require an emulator", Build.FINGERPRINT.startsWith("generic") || Build.MODEL.contains("SDK"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = context.hubra.repository
        val original = File(context.filesDir, "widget-qa-original.json")
        val today = LocalDate.now(CoreFunctions.zone)
        when (command) {
            "seed", "empty" -> {
                if (!original.exists()) original.writeText(HubraJson.json.encodeToString(repository.snapshot()))
                val base = InitialData.create()
                val monday = today.minusDays(today.dayOfWeek.value - 1L).toString()
                val names = listOf("控制系统建模", "生成式人工智能高级应用与工程实践", "矩阵论基础", "工程泛函", "中国式现代化的理论与实践", "信号处理")
                val courses = names.mapIndexed { i, name -> Course("widget-qa-c$i", name, pending = i == 0) }
                val rules = courses.mapIndexed { i, course -> CourseRule("widget-qa-r$i", course.id,
                    if (i < 3) today.dayOfWeek.value else today.plusDays(1).dayOfWeek.value,
                    i % 3 + 1, i % 3 + 1, (1..20).toList(), if (i == 1) "教学楼-西区超长教室名称 353" else "南雍-西353") }
                val state = base.copy(
                    settings = base.settings.copy(semesterStart = monday, onboardingComplete = true,
                        periods = listOf(Period(1,"21:00","21:30"), Period(2,"21:40","22:10"), Period(3,"22:20","22:50"))),
                    semesters = listOf(Semester("default", "组件验收学期", monday)),
                    courses = if (command == "empty") emptyList() else courses,
                    courseRules = if (command == "empty") emptyList() else rules,
                    tasks = if (command == "empty") emptyList() else listOf("阅读论文", "提交长标题任务用于验证待办名称省略与时间保留", "整理课堂笔记", "锻炼", "核对账目", "准备明日材料")
                        .mapIndexed { i, title -> Task("widget-qa-t$i", title, date = today.toString(), time = "22:00") },
                    accounts = base.accounts.map { it.copy(initialCents = 100000, initialDate = today.toString()) },
                    transactions = if (command == "empty") emptyList() else listOf(Transaction("widget-qa-expense", accountId = "campus", amountCents = 1234, date = today.toString(), createdAt = Instant.now().toString(), modifiedAt = Instant.now().toString()))
                )
                repository.restore(state)
                assertEquals(if(command == "empty") 0 else 6, repository.snapshot().tasks.size)
            }
            "restore" -> {
                assertTrue("Original fixture snapshot missing", original.exists())
                repository.restore(HubraJson.json.decodeFromString<AppState>(original.readText()))
                original.delete()
            }
            "configure" -> {
                val id = args.getString("widgetId")!!.toInt()
                assertNotNull(AppWidgetManager.getInstance(context).getAppWidgetInfo(id))
                context.hubra.preferences.set("widget.$id.theme", args.getString("widgetTheme") ?: "light")
                context.hubra.preferences.set("widget.$id.mask", args.getString("widgetMask") ?: "true")
                args.getString("widgetAlpha")?.toFloatOrNull()?.coerceIn(.65f, 1f)?.let {
                    context.hubra.preferences.set("widget.$id.alpha", it.toString())
                }
            }
            "verifyCompleted" -> assertTrue(repository.snapshot().tasks.first { it.id == "widget-qa-t0" }.completed)
        }
        Widgets.refresh(context)
        // update() 只把合成排入队列；等真实 RemoteViews 发布，不能在测试结束时杀掉排队会话。
        kotlinx.coroutines.delay(5_000)
        println("WIDGET_QA fontScale=${context.resources.configuration.fontScale}; app=${context.applicationContext.resources.configuration.fontScale}; system=${android.provider.Settings.System.getFloat(context.contentResolver, android.provider.Settings.System.FONT_SCALE, 1f)}")
    }
}
