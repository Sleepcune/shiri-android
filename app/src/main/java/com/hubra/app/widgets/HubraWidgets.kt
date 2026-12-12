package com.hubra.app.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.LocalContext
import com.hubra.app.ui.SuriPalettes
import com.hubra.app.ui.allocateCourseRows
import com.hubra.app.ui.courseDayGroups
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.*
import androidx.glance.*
import androidx.glance.action.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.*
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.semantics.semantics
import androidx.glance.semantics.contentDescription
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import com.hubra.app.hubra
import com.hubra.core.*
import kotlinx.serialization.json.*
import java.time.*
import java.util.UUID

private val maskKey = booleanPreferencesKey("mask")
private val accountKey = stringPreferencesKey("account")
private val filterKey = stringPreferencesKey("filter")
private val themeKey = stringPreferencesKey("theme")
private val alphaKey = floatPreferencesKey("alpha")

enum class WidgetKind(val title: String, val page: String) {
    NEXT("下一节课", "timetable"), TODAY("今明课程", "timetable"), WEEK("本周课表", "timetable"),
    TASKS("待办清单", "tasks"), SPENDING("今日支出", "ledger"), OVERVIEW("素日", "today")
}

object Widgets {
    private fun all(): List<HubraWidget> = listOf(NextCourseWidget(), TodayCoursesWidget(), WeekCoursesWidget(), TasksWidget(), SpendingWidget(), OverviewWidget())
    suspend fun refresh(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        all().forEach { widget ->
            manager.getGlanceIds(widget.javaClass).forEach { id ->
                val appId = manager.getAppWidgetId(id)
                updateAppWidgetState(context, id) { prefs ->
                    prefs[maskKey] = context.hubra.preferences.get("widget.$appId.mask") != "false"
                    prefs[accountKey] = context.hubra.preferences.get("widget.$appId.account") ?: "campus"
                    prefs[filterKey] = context.hubra.preferences.get("widget.$appId.filter") ?: "today"
                    prefs[themeKey] = context.hubra.preferences.get("widget.$appId.theme") ?: "light"
                    prefs[alphaKey] = context.hubra.preferences.get("widget.$appId.alpha")?.toFloatOrNull()?.coerceIn(.65f, 1f) ?: 1f
                    prefs[longPreferencesKey("refreshedAt")] = System.currentTimeMillis()
                }
                widget.update(context, id)
            }
        }
    }
}

abstract class HubraWidget(private val kind: WidgetKind) : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    // 精确匹配启动器给出的空间，避免 276dp 宿主误落到 140dp 的响应桶。
    override val sizeMode = SizeMode.Exact
    @android.annotation.SuppressLint("LocalContextConfigurationRead") // Glance 没有 Compose UI LocalConfiguration；配置变化由 Application 触发刷新。
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = context.hubra.repository.snapshot()
        val appId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val state = context.hubra.repository.state.collectAsState(initial).value
            val prefs = currentState<Preferences>()
            val colors = SuriPalettes.widget(state.settings.palette, prefs[themeKey] == "dark")
            val today = LocalDate.now(CoreFunctions.zone)
            val size = LocalSize.current
            val plan = WidgetLayoutPolicy.forSize(kind.name, size.width.value, size.height.value,
                LocalContext.current.resources.configuration.fontScale)
            val config = actionStartActivity(Intent(context, WidgetConfigActivity::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, appId))
            val background = colors.background.copy(alpha = (prefs[alphaKey] ?: 1f).coerceIn(.65f, 1f))
            val surface = if (android.os.Build.VERSION.SDK_INT >= 31) {
                GlanceModifier.background(background).cornerRadius(14.dp)
            } else {
                val density = context.resources.displayMetrics.density
                val paper = widgetPaperBitmap((size.width.value * density).toInt(),
                    (size.height.value * density).toInt(), 14 * density,
                    background.toArgb())
                GlanceModifier.background(ImageProvider(paper))
            }
            Column(GlanceModifier.fillMaxSize().appWidgetBackground().then(surface).padding(horizontal = (if (size.width.value >= 240) 16 else 10).dp, vertical = plan.padding.dp)) {
                if (plan.headerHeight > 0) {
                    Row(GlanceModifier.fillMaxWidth().height(plan.headerHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                        val caption = when (kind) {
                            WidgetKind.WEEK -> "本周 · 第${CoreFunctions.weekNumber(state.settings, today) ?: "—"}周"
                            WidgetKind.OVERVIEW -> "素日 · ${today.monthValue}月${today.dayOfMonth}日"
                            else -> kind.title
                        }
                        val largeNarrow = size.width.value < 200 && plan.fontScale >= 1.5f
                        val heading = if (largeNarrow) when (kind) {
                            WidgetKind.NEXT -> "课程"
                            WidgetKind.SPENDING -> "支出"
                            WidgetKind.TASKS -> "待办"
                            WidgetKind.TODAY -> "今明"
                            WidgetKind.WEEK -> "本周"
                            WidgetKind.OVERVIEW -> "素日"
                        } else caption
                        label(heading, colors.foreground, if (largeNarrow) plan.bodySp else plan.titleSp,
                            GlanceModifier.defaultWeight().clickable(open(context, kind.page))
                                .semantics { contentDescription = caption }, family = FontFamily.Serif)
                        settingsButton(config, colors.foreground, plan.headerHeight)
                    }
                }
                Row(GlanceModifier.fillMaxWidth().height(plan.bodyHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.Top) {
                        when (kind) {
                            WidgetKind.NEXT -> nextCourse(context, state, today, plan, colors)
                            WidgetKind.TODAY -> todayCourses(context, state, today, plan, colors)
                            WidgetKind.WEEK -> weekCourses(context, state, today, plan, colors)
                            WidgetKind.TASKS -> taskList(context, taskItems(state, today, prefs[filterKey] ?: "today"), today, plan, colors)
                            WidgetKind.SPENDING -> spending(context, state, today, prefs[accountKey] ?: "campus", prefs[maskKey] != false, plan, colors)
                            WidgetKind.OVERVIEW -> overview(context, state, today, prefs[maskKey] != false, plan, colors)
                        }
                    }
                    if (plan.headerHeight == 0) settingsButton(config, colors.foreground, plan.bodyHeight)
                }
                if (plan.footerHeight > 0) overflow(context, "＋ 新增待办", "tasks", colors.accent, plan, "add")
            }
        }
    }
}

@Composable private fun label(text: String, color: Color, font: Int, modifier: GlanceModifier = GlanceModifier,
    bold: Boolean = false, maxLines: Int = 1, family: FontFamily = FontFamily.SansSerif) {
    Text(text, modifier, style = TextStyle(color = ColorProvider(color), fontSize = font.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = family), maxLines = maxLines)
}

@Composable private fun settingsButton(config: Action, color: Color, height: Int) {
    Box(GlanceModifier.width(32.dp).height(minOf(44, height).dp).clickable(config)
        .semantics { contentDescription = "组件设置" }, contentAlignment = Alignment.Center) {
        label("⋯", color, 14)
    }
}

/** 每个分支只能使用预算允许的行框；一行时合并关键统计，不能把明天挤掉。 */
@Composable private fun summary(context: Context, lines: List<String>, single: String, page: String,
    plan: WidgetLayoutPlan, colors: com.hubra.app.ui.WidgetColors, action: String = "") {
    val content = if (plan.summaryLines <= 1) listOf(single) else lines.take(plan.summaryLines)
    content.forEach { text ->
        label(text, colors.foreground, plan.captionSp,
            GlanceModifier.fillMaxWidth().height(minOf(plan.captionLineHeight, plan.bodyHeight).dp)
                .clickable(open(context, page, action)), bold = false)
    }
}

@Composable private fun courseRow(context: Context, course: CourseOccurrence, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    Column(GlanceModifier.fillMaxWidth().height(plan.courseRowHeight.dp).padding(vertical = 2.dp)
        .clickable(open(context, "timetable", course.id))) {
        Row(GlanceModifier.fillMaxWidth().height(plan.bodyLineHeight.dp), verticalAlignment = Alignment.CenterVertically) {
            label(course.name, colors.foreground, plan.bodySp, GlanceModifier.defaultWeight(), bold = false)
            if (course.pending) label("待补", colors.dateAccent, plan.captionSp, GlanceModifier.padding(start = 4.dp))
        }
        label("${course.start}–${course.end} · ${course.room.ifBlank { "教室待补" }}", colors.secondary, plan.captionSp,
            GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.dp))
    }
}

@Composable private fun nextCourse(context: Context, state: AppState, today: LocalDate, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    val course = CoreFunctions.nextCourse(state, Instant.now())
    if (course == null) {
        summary(context, listOf("近期没有课程", "查看完整课表"), "近期没有课程", "timetable", plan, colors)
    } else if (plan.compact) {
        val pending = if (course.pending) "待补 · " else ""
        if (plan.summaryLines <= 1) {
            val tinyLine = kotlin.math.ceil(12 * plan.fontScale).toInt()
            if (course.pending && plan.bodyHeight >= tinyLine * 2) {
                // 极窄且大字时上下分开，不能把待补和时钟塞入两个不足宽度的半列。
                Column(GlanceModifier.fillMaxWidth().height((tinyLine * 2).dp)
                    .clickable(open(context, "timetable", course.id))
                    .semantics { contentDescription = "${course.name} ${course.start} 周次待补" }) {
                    label("待补", colors.dateAccent, 8, GlanceModifier.fillMaxWidth().height(tinyLine.dp))
                    label(course.start, colors.foreground, 8, GlanceModifier.fillMaxWidth().height(tinyLine.dp))
                }
            } else {
                Row(GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.coerceAtMost(plan.bodyHeight).dp)
                    .clickable(open(context, "timetable", course.id))
                    .semantics { contentDescription = "${course.name} ${course.start} ${if (course.pending) "周次待补" else ""}" },
                    verticalAlignment = Alignment.CenterVertically) {
                    if (course.pending) label("待补", colors.foreground, 8, GlanceModifier.defaultWeight())
                    label(course.start, colors.foreground, if (course.pending) 8 else plan.captionSp, GlanceModifier.defaultWeight())
                }
            }
        } else if (plan.fontScale >= 1.5f && LocalSize.current.width.value < 200) {
            Row(GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.dp).clickable(open(context, "timetable", course.id)),
                verticalAlignment = Alignment.CenterVertically) {
                if (course.pending) label("待补", colors.dateAccent, plan.captionSp, GlanceModifier.padding(end = 4.dp))
                label(course.name, colors.foreground, plan.captionSp, GlanceModifier.defaultWeight())
            }
            label(course.start + if (plan.summaryLines >= 3) " 起" else "", colors.foreground, plan.captionSp,
                GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.dp).clickable(open(context, "timetable", course.id)))
            if (plan.summaryLines >= 3) label(course.end + " 止", colors.secondary, plan.captionSp,
                GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.dp).clickable(open(context, "timetable", course.id)))
        } else {
            summary(context, listOf("$pending${dayCaption(course.date, today)} · ${course.name}",
                "${course.start}–${course.end}", (if (course.pending) "待补 · " else "") + course.room.ifBlank { "教室待补" }),
                "$pending${course.start}", "timetable", plan, colors, course.id)
        }
    } else {
        Column(GlanceModifier.fillMaxWidth().fillMaxHeight().clickable(open(context, "timetable", course.id))) {
            Spacer(GlanceModifier.height(8.dp))
            label("${dayCaption(course.date, today)} · ${course.startPeriod}–${course.endPeriod}节", colors.secondary, plan.captionSp,
                GlanceModifier.height(plan.captionLineHeight.dp))
            Spacer(GlanceModifier.height(6.dp))
            label(course.name, colors.foreground, plan.featureTitleSp,
                GlanceModifier.fillMaxWidth(), family = FontFamily.Serif, maxLines = plan.nextTitleLines)
            Spacer(GlanceModifier.height(6.dp))
            label("${course.start}–${course.end}", colors.foreground, plan.bodySp,
                GlanceModifier.height(plan.bodyLineHeight.dp))
            Spacer(GlanceModifier.defaultWeight())
            label((if (course.pending) "周次待补 · " else "") + course.room.ifBlank { "教室待补" },
                if (course.pending) colors.dateAccent else colors.secondary, plan.captionSp,
                GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.dp))
        }
    }
}

@Composable private fun dayHeading(context: Context, caption: String, visible: Int, total: Int, empty: String,
    plan: WidgetLayoutPlan, colors: com.hubra.app.ui.WidgetColors) {
    Row(GlanceModifier.fillMaxWidth().height(plan.dayHeadingHeight.dp).clickable(open(context, "timetable")),
        verticalAlignment = Alignment.CenterVertically) {
        label(caption, colors.foreground, plan.bodySp, GlanceModifier.defaultWeight(), bold = false, family = FontFamily.Serif)
        val detail = if (total == 0) empty else if (visible < total) "$total 节 · +${total - visible}" else "$total 节"
        label(detail, colors.secondary, plan.captionSp)
    }
}

@Composable private fun todayCourses(context: Context, state: AppState, today: LocalDate, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    val groups = courseDayGroups(state, today)
    val allToday = groups[0].courses
    val remaining = allToday.filter { LocalTime.parse(it.end) > LocalTime.now(CoreFunctions.zone) }
    val tomorrow = groups[1].courses
    fun daySummary(caption: String, all: List<CourseOccurrence>, visible: List<CourseOccurrence>): String {
        // 数量在长课程名前，省略号不会吞掉隐藏条数。
        return if (visible.isEmpty()) "$caption · ${if (all.isEmpty()) "无课" else "已结束"}"
        else "$caption ${visible.size}节${if (visible.first().pending) " · 待补" else ""} · ${visible.first().start} ${visible.first().name}"
    }
    if (plan.compact) {
        if (plan.summaryLines <= 1) {
            // 各占一半宽度，不能让“明天”落在长单行末尾的省略号之后。
            val font = minOf(plan.captionSp, 9)
            Row(GlanceModifier.fillMaxWidth().height(plan.captionLineHeight.coerceAtMost(plan.bodyHeight).dp)
                .clickable(open(context, "timetable")), verticalAlignment = Alignment.CenterVertically) {
                label("今${remaining.size}", colors.foreground, font, GlanceModifier.defaultWeight()
                    .semantics { contentDescription = "今天 ${remaining.size} 节课" })
                label("明${tomorrow.size}", colors.foreground, font, GlanceModifier.defaultWeight()
                    .semantics { contentDescription = "明天 ${tomorrow.size} 节课" })
            }
        } else {
            summary(context, listOf(daySummary("今天", allToday, remaining), daySummary("明天", tomorrow, tomorrow)),
                "今${remaining.size} 明${tomorrow.size}", "timetable", plan, colors)
        }
        return
    }
    val allocation = allocateCourseRows(remaining.size, tomorrow.size, plan.todayCourseCapacity)
    // 分组列限制 Glance 每层最多十个直接子项，长列表也不会被静默截断。
    Column {
        dayHeading(context, "今天", allocation.first, remaining.size, if (allToday.isEmpty()) "无课" else "已结束", plan, colors)
        remaining.take(allocation.first).forEach { courseRow(context, it, plan, colors) }
    }
    Box(GlanceModifier.fillMaxWidth().height(plan.sectionGap.dp), contentAlignment = Alignment.Center) {
        Spacer(GlanceModifier.fillMaxWidth().height(0.5.dp).background(ColorProvider(colors.rule)))
    }
    Column {
        dayHeading(context, "明天", allocation.second, tomorrow.size, "无课", plan, colors)
        tomorrow.take(allocation.second).forEach { courseRow(context, it, plan, colors) }
    }
}

@Composable private fun weekCourses(context: Context, state: AppState, today: LocalDate, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val days = (0L..6L).map { monday.plusDays(it) }.map { it to CoreFunctions.occurrences(state, it) }
    if (plan.compact) {
        summary(context, listOf("本周 ${days.sumOf { it.second.size }} 节课", "点击查看完整课表"),
            "本周 ${days.sumOf { it.second.size }} 节课", "timetable", plan, colors)
        return
    }
    val visibleDays = days.take(plan.weekCapacity)
    if (visibleDays.isEmpty()) label("本周没有课程", colors.secondary, plan.bodySp, GlanceModifier.height(plan.weekRowHeight.dp))
    visibleDays.forEach { (date, courses) ->
        Row(GlanceModifier.fillMaxWidth().height(plan.weekRowHeight.dp).clickable(open(context, "timetable")),
            verticalAlignment = Alignment.CenterVertically) {
            val first = courses.firstOrNull()
            label("周${"一二三四五六日"[date.dayOfWeek.value - 1]}",
                if (date == today) colors.dateAccent else colors.secondary, plan.captionSp, GlanceModifier.width((32 * minOf(plan.fontScale, 1.6f)).dp))
            label((if (first?.pending == true) "待补 · " else "") + (first?.name ?: "无课"),
                if (courses.isEmpty()) colors.secondary else colors.foreground, plan.bodySp, GlanceModifier.defaultWeight())
            label("${courses.size}节", colors.secondary, plan.captionSp, GlanceModifier.padding(start = 4.dp))
        }
    }
    overflow(context, if (plan.weekHiddenDays > 0) "+${plan.weekHiddenDays} 天 · 查看整周" else "查看整周课表", "timetable", colors.accent, plan)
}

private fun taskItems(state: AppState, today: LocalDate, filter: String): List<TaskOccurrence> {
    val todayItems = CoreFunctions.tasksForDate(state, today).filter { !it.completed }
    val items = if (filter == "all") state.tasks.filter { !it.deleted && !it.completed && it.repeat == "none" }
        .mapNotNull { CoreFunctions.taskOccurrence(state, it) } + todayItems.filter { it.task.repeat != "none" }
        else todayItems.filter { filter == "today" || filter in it.task.tags }
    return items.sortedWith(compareBy<TaskOccurrence> { it.date ?: "9999" }.thenBy { it.time ?: "99:99" }.thenByDescending { it.task.priority })
}

@Composable private fun taskRow(context: Context, item: TaskOccurrence, today: LocalDate, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    Row(GlanceModifier.fillMaxWidth().height(plan.taskRowHeight.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.width(44.dp).height(plan.taskRowHeight.dp).clickable(actionRunCallback<CompleteTaskAction>(actionParametersOf(
            ActionParameters.Key<String>("taskId") to item.task.id, ActionParameters.Key<Long>("version") to item.task.version,
            ActionParameters.Key<String>("date") to (item.date ?: today.toString()))))
            .semantics { contentDescription = "完成待办：${item.task.title}" }, contentAlignment = Alignment.Center) {
            Image(ImageProvider(com.hubra.app.R.drawable.ic_widget_checkbox), contentDescription = null,
                modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ColorProvider(colors.secondary)))
        }
        label(item.task.title, colors.foreground, plan.bodySp, GlanceModifier.defaultWeight().clickable(open(context, "tasks", item.task.id)), bold = false)
        val due = if (item.date != null && item.date != today.toString()) dayCaption(item.date!!, today) else item.time.orEmpty()
        if (due.isNotEmpty()) label(due, colors.secondary, plan.captionSp, GlanceModifier.padding(horizontal = 4.dp).clickable(open(context, "tasks", item.task.id)))
    }
}

@Composable private fun taskList(context: Context, items: List<TaskOccurrence>, today: LocalDate, plan: WidgetLayoutPlan,
    colors: com.hubra.app.ui.WidgetColors) {
    if (plan.compact) {
        summary(context, listOf("待办 ${items.size} 项 · ${items.firstOrNull()?.task?.title ?: "已清空"}", "查看全部待办"),
            "待办 ${items.size} 项 · 查看全部", "tasks", plan, colors)
        return
    }
    if (items.isEmpty()) label("待办已清空", colors.secondary, plan.bodySp, GlanceModifier.height(plan.taskRowHeight.dp))
    Column { items.take(plan.taskCapacity).forEach { taskRow(context, it, today, plan, colors) } }
    if (plan.taskOverflowHeight > 0) {
        overflow(context, if (items.size > plan.taskCapacity) "+${items.size - plan.taskCapacity} 项 · 查看全部" else "查看全部待办", "tasks", colors.accent, plan)
    }
}

@Composable private fun spending(context: Context, state: AppState, today: LocalDate, accountId: String, masked: Boolean,
    plan: WidgetLayoutPlan, colors: com.hubra.app.ui.WidgetColors) {
    fun value(cents: Long?) = if (masked) "••••" else cents?.let(::money) ?: "未初始化"
    val account = state.accounts.firstOrNull { it.id == accountId }
    val expense = value(CoreFunctions.expenseTotal(state, today))
    val balance = value(CoreFunctions.balance(state, accountId))
    if (plan.compact) {
        if (plan.summaryLines == 0) {
            Row(GlanceModifier.fillMaxWidth().height(plan.bodyHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                label("支出 $expense", colors.foreground, plan.captionSp,
                    GlanceModifier.defaultWeight().clickable(open(context, "ledger")))
                Box(GlanceModifier.width(44.dp).fillMaxHeight().clickable(open(context, "ledger", "add_transaction"))
                    .semantics { contentDescription = "快速记账" }, contentAlignment = Alignment.Center) {
                    label("＋", colors.accent, plan.captionSp)
                }
            }
        } else {
            val largeNarrow = plan.fontScale >= 1.5f && LocalSize.current.width.value < 200
            summary(context, if (largeNarrow) listOf(expense, account?.name ?: "账户")
                else listOf("今日支出 $expense", "${account?.name ?: "账户"} · $balance"),
                if (largeNarrow) expense else "支出 $expense · ${account?.name ?: "账户"} $balance", "ledger", plan, colors)
            label(if (largeNarrow) "＋ 记账" else "＋ 快速记账", colors.accent, plan.captionSp,
                GlanceModifier.fillMaxWidth().height(plan.spendingQuickEntryHeight.dp)
                    .clickable(open(context, "ledger", "add_transaction")))
        }
        return
    }
    Column(GlanceModifier.fillMaxWidth().fillMaxHeight()) {
        Spacer(GlanceModifier.height(8.dp))
        label(expense, colors.foreground, 30,
            GlanceModifier.fillMaxWidth().height(plan.amountHeight.dp).clickable(open(context, "ledger")), family = FontFamily.Serif)
        Spacer(GlanceModifier.height(6.dp))
        label(account?.name ?: "账户", colors.secondary, plan.captionSp,
            GlanceModifier.height(plan.captionLineHeight.dp).clickable(open(context, "ledger")))
        label("余额 $balance", colors.secondary, plan.captionSp,
            GlanceModifier.height(plan.captionLineHeight.dp).clickable(open(context, "ledger")))
        Spacer(GlanceModifier.defaultWeight())
        overflow(context, "＋ 记一笔", "ledger", colors.accent, plan, "add_transaction")
    }
}

@Composable private fun overview(context: Context, state: AppState, today: LocalDate, masked: Boolean,
    plan: WidgetLayoutPlan, colors: com.hubra.app.ui.WidgetColors) {
    val items = taskItems(state, today, "today")
    val next = CoreFunctions.nextCourse(state, Instant.now())
    val spend = if (masked) "••••" else money(CoreFunctions.expenseTotal(state, today))
    if (plan.compact) {
        summary(context, listOf(next?.let { "${dayCaption(it.date, today)}${if (it.pending) " · 待补" else ""} · ${it.name}" } ?: "近期没有课程",
            "待办 ${items.size} 项 · 支出 $spend", "查看今日总览"), "待办 ${items.size} · 支出 $spend", "today", plan, colors)
        return
    }
    val courses = CoreFunctions.occurrences(state, today).filter { LocalTime.parse(it.end) > LocalTime.now(CoreFunctions.zone) }.ifEmpty { listOfNotNull(next) }
    Column {
        label("课程", colors.secondary, plan.bodySp, GlanceModifier.height(plan.dayHeadingHeight.dp).clickable(open(context, "timetable")), family = FontFamily.Serif)
        if (courses.isEmpty()) label("近期没有课程", colors.secondary, plan.captionSp, GlanceModifier.height(plan.courseRowHeight.dp).clickable(open(context, "timetable")))
        courses.take(plan.overviewCourseCapacity).forEach { courseRow(context, it, plan, colors) }
    }
    Box(GlanceModifier.fillMaxWidth().height(plan.sectionGap.dp), contentAlignment = Alignment.Center) {
        Spacer(GlanceModifier.fillMaxWidth().height(0.5.dp).background(ColorProvider(colors.rule)))
    }
    Column {
        Row(GlanceModifier.fillMaxWidth().height(plan.dayHeadingHeight.dp), verticalAlignment = Alignment.CenterVertically) {
            label("待办 ${items.size} 项", colors.foreground, plan.bodySp, GlanceModifier.defaultWeight().clickable(open(context, "tasks")), family = FontFamily.Serif)
            label("支出 $spend", colors.secondary, plan.captionSp, GlanceModifier.clickable(open(context, "ledger")))
        }
        if (items.isEmpty()) label("待办已清空", colors.secondary, plan.captionSp, GlanceModifier.height(plan.taskRowHeight.dp))
        items.take(plan.overviewTaskCapacity).forEach { taskRow(context, it, today, plan, colors) }
    }
    Row(GlanceModifier.fillMaxWidth().height(plan.overflowHeight.dp), verticalAlignment = Alignment.CenterVertically) {
        label(if (items.size > plan.overviewTaskCapacity) "+${items.size - plan.overviewTaskCapacity} 项 · 查看待办" else "查看待办", colors.accent, plan.captionSp,
            GlanceModifier.defaultWeight().clickable(open(context, "tasks")))
        label("＋ 快速输入", colors.accent, plan.captionSp, GlanceModifier.clickable(open(context, "chat", "add")))
    }
}

@Composable private fun overflow(context: Context, text: String, page: String, color: Color, plan: WidgetLayoutPlan, action: String = "") {
    label(text, color, plan.captionSp, GlanceModifier.fillMaxWidth().height(plan.overflowHeight.dp).clickable(open(context, page, action)))
}
private fun semesterName(state:AppState)=state.semesters.firstOrNull{it.id==state.settings.activeSemesterId}?.name ?: "当前学期"
private fun dayCaption(date:String,today:LocalDate):String = when(date) {
    today.toString()->"今天";today.plusDays(1).toString()->"明天"
    else->runCatching{LocalDate.parse(date).let{"${it.monthValue}/${it.dayOfMonth}"}}.getOrDefault(date)
}
private fun money(cents:Long):String = "¥${java.math.BigDecimal(cents).movePointLeft(2).setScale(2).toPlainString()}"
private fun open(context:Context,page:String,action:String=""):Action = actionStartActivity(Intent().setClassName(context,"com.hubra.app.MainActivity").putExtra("page",page).putExtra("action",action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[ActionParameters.Key<String>("taskId")] ?: return
        val result = context.hubra.repository.execute(Operation(UUID.randomUUID().toString(), "task.complete", id, parameters[ActionParameters.Key<Long>("version")],
            buildJsonObject { put("date", parameters[ActionParameters.Key<String>("date")] ?: LocalDate.now(CoreFunctions.zone).toString()) }))
        if (result.status != "success") {
            context.hubra.preferences.set("widget.lastError", result.message)
            android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_LONG).show() }
        }
        Widgets.refresh(context)
    }
}
class NextCourseWidget : HubraWidget(WidgetKind.NEXT)
class TodayCoursesWidget : HubraWidget(WidgetKind.TODAY)
class WeekCoursesWidget : HubraWidget(WidgetKind.WEEK)
class TasksWidget : HubraWidget(WidgetKind.TASKS)
class SpendingWidget : HubraWidget(WidgetKind.SPENDING)
class OverviewWidget : HubraWidget(WidgetKind.OVERVIEW)
class NextCourseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = NextCourseWidget() }
class TodayCoursesWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = TodayCoursesWidget() }
class WeekCoursesWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = WeekCoursesWidget() }
class TasksWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = TasksWidget() }
class SpendingWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = SpendingWidget() }
class OverviewWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = OverviewWidget() }
