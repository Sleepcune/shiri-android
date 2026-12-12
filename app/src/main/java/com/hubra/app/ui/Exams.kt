package com.hubra.app.ui

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.hubra.core.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.*

fun examEditor(state: AppState, execute: Execute, exam: Exam? = null) = Editor(
    if (exam==null) "新增考试" else "编辑考试",
    listOf(
        Input("name","考试科目",exam?.name.orEmpty(),required=true),
        Input("courseId","关联课程",exam?.courseId.orEmpty(),options=listOf("" to "不关联")+activeCourses(state).map { it.id to it.name }),
        Input("date","日期 YYYY-MM-DD",exam?.date.orEmpty(),required=true),
        Input("start","开考 HH:mm",exam?.start.orEmpty(),required=true),
        Input("end","结束 HH:mm",exam?.end.orEmpty(),required=true),
        Input("room","考场",exam?.room.orEmpty()),
        Input("seat","座位号",exam?.seat.orEmpty()),
        Input("requirements","考试形式、范围、携带物品与要求",exam?.requirements.orEmpty(),type="multiline"),
        Input("minutes","提前提醒（分钟，逗号分隔）",exam?.reminderMinutes?.joinToString(",") ?: "1440,60")
    ),help="默认提前一天和一小时提醒。提前一周填 10080，留空关闭。考试可安排在教学周之外。",
    save={v->
        val minutes = v.optional("minutes")?.split(',', '，')?.map { it.trim().toInt() }.orEmpty()
        execute(operation(if(exam==null)"exam.create" else "exam.update",exam?.id,exam?.version,
            args("semesterId" to state.settings.activeSemesterId,"name" to v.text("name"),"courseId" to v.optional("courseId"),
                "date" to v.text("date"),"start" to v.text("start"),"end" to v.text("end"),
                "room" to v.text("room"),"seat" to v.text("seat"),"requirements" to v.text("requirements"),
                "reminderMinutes" to JsonArray(minutes.map(::JsonPrimitive)))))
    },remove=exam?.let { { execute(operation("exam.delete",it.id,it.version,args("semesterId" to it.semesterId))) } }
)

@Composable
fun ExamDetails(state:AppState,exam:Exam,edit:Edit,execute:Execute,run:Run) {
    val context=LocalContext.current
    val days=ChronoUnit.DAYS.between(today(),LocalDate.parse(exam.date))
    val label=when { days>0 -> "还有 $days 天"; days==0L -> "今天"; else -> "已结束" }
    Section(exam.name+" · "+label, "${exam.date}   ${exam.start}–${exam.end}") {
        Text(listOf(exam.room,exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }.orEmpty())
            .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "考场待定" })
        if (exam.requirements.isNotBlank()) Text(exam.requirements)
        val overlaps=exam.conflicts(state)
        if(overlaps.isNotEmpty()) Text("时间重叠：${overlaps.joinToString()}",color=MaterialTheme.colorScheme.error)
        Text(if(exam.reminderMinutes.isEmpty()) "未开启提醒" else "提前 ${exam.reminderMinutes.joinToString("、")} 分钟提醒",style=MaterialTheme.typography.bodySmall)
        ActionRow("编辑" to {edit(examEditor(state,execute,exam))},"添加到日历" to {
            run {
                val event=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,exam.startAt(CoreFunctions.zone).toEpochMilli())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,exam.endAt(CoreFunctions.zone).toEpochMilli())
                    .putExtra(CalendarContract.Events.TITLE,exam.name+"考试")
                    .putExtra(CalendarContract.Events.EVENT_LOCATION,exam.room)
                    .putExtra(CalendarContract.Events.DESCRIPTION,exam.details())
                context.startActivity(event)
                "请在日历中确认保存，后续改期需同步修改日历"
            }
        })
    }
}
