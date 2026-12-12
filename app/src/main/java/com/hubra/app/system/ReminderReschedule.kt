package com.hubra.app.system

import com.hubra.core.AppState
import java.time.*
import kotlinx.serialization.Serializable

@Serializable data class ReminderRecord(val key:String,val at:String,val kind:String,val title:String,val body:String,val page:String) {
    fun reminder()=ScheduledReminder(key,Instant.parse(at),kind,title,body,page)
    companion object { fun from(value:ScheduledReminder)=ReminderRecord(value.key,value.at.toString(),value.kind,value.title,value.body,value.page) }
}

/** Refresh must not erase a delayed alarm merely because its scheduled time just passed. */
object ReminderReschedule {
    fun token(value:ScheduledReminder)="${value.key}@${value.at}"
    fun canCatchUp(state:AppState,value:ScheduledReminder,now:Instant):Boolean {
        if(value.kind=="refresh" || !ReminderPlan.isCurrent(state,value))return false
        val zone=ZoneId.of(state.settings.timezone)
        if(value.kind=="probe") return now <= value.at.plusSeconds(3600)
        if(value.at.atZone(zone).toLocalDate()!=now.atZone(zone).toLocalDate())return false
        if(value.kind=="exam") return state.exams.any { !it.deleted && value.key=="exam:${it.id}:${value.key.substringAfterLast(':')}" && now<it.endAt(zone) }
        if(value.kind=="course") {
            val course=ReminderPlan.courseOccurrence(state,value)?:return false
            return now<LocalDate.parse(course.date).atTime(LocalTime.parse(course.end)).atZone(zone).toInstant()
        }
        return value.kind in setOf("task","nightly")
    }
    fun build(state:AppState,now:Instant,previous:List<ScheduledReminder>,suppressedTokens:Set<String>):List<ScheduledReminder> {
        val future=ReminderPlan.build(state,now)
        val overdue=previous.filter{it.at<=now && canCatchUp(state,it,now)}
        return (future+overdue).filter{it.kind=="refresh" || token(it) !in suppressedTokens}.distinctBy{it.key}.sortedBy{it.at}
    }
}

/** Each test has its own deadline. Other reminders must not replace its result. */
internal object ReminderProbe {
    fun describe(minutes: Int, due: Instant, exact: Boolean, now: Instant, received: Instant?, submitted: Boolean): String {
        val time = due.atZone(com.hubra.core.CoreFunctions.zone).toLocalDateTime().withNano(0)
        val label = "$minutes 分钟 · ${time.toString().replace('T', ' ')} · " + if (exact) "精确" else "非精确"
        val outcome = when {
            received != null -> {
                val delay = Duration.between(due, received).seconds.coerceAtLeast(0)
                if (submitted) "延迟 $delay 秒，已提交系统。未看到请检查锁屏显示和勿扰设置"
                else "延迟 $delay 秒，已接收但未提交。请检查通知权限、待办与测试频道及最近异常"
            }
            now < due -> "等待触发"
            now <= due.plusSeconds(60) -> "已到点，暂未接收，请稍后再检查"
            now > due.plusSeconds(3600) -> "已过期，无有效投递记录，请重新测试"
            exact -> "超过 1 分钟未收到触发，请检查电池限制及精确提醒权限"
            else -> "超过 1 分钟未收到触发，非精确提醒可能延迟，请检查精确提醒权限"
        }
        return "$label · $outcome"
    }
}
