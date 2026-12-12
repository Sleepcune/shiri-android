package com.hubra.app.ai

import com.hubra.core.*
import java.time.LocalDate
import kotlinx.serialization.json.*

/** Bind natural-language moves to one occurrence before persisting the retry plan. */
object CourseMoves {
    private val single=Regex("""(?:请|帮我)?(?:把|将)?((?:这|本|下)?周[一二三四五六日天])的?(.+?)(?:调到|改到|移到|挪到)((?:这|本|下)?周[一二三四五六日天])(?:第?(\d{1,2})(?:[-–到至](\d{1,2}))?节)?(?:，?教室不变)?[。！]?""")
    fun parse(text:String,today:LocalDate,id:String):Operation? {
        val match=single.matchEntire(text.trim().replace(" ","")) ?: return null
        val (source,name,target,start,end)=match.destructured
        if(Regex("不|别|所有|以后|之后|每周|长期|全部|和|，|、").containsMatchIn(name)) return null
        fun date(token:String,defaultNext:Boolean=false):String {
            val next=token.startsWith("下") || token.startsWith("周") && defaultNext
            val offset="一二三四五六日".indexOf(token.last().let { if(it=='天')'日' else it })
            return today.minusDays(today.dayOfWeek.value-1L).plusDays(offset.toLong()+if(next)7L else 0L).toString()
        }
        return Operation("$id:move","course.move",args=buildJsonObject {
            put("name",name);put("sourceDate",date(source));put("targetDate",date(target,source.startsWith("下")))
            if(start.isNotEmpty()){put("startPeriod",start.toInt());put("endPeriod",end.ifEmpty {start}.toInt())}
        })
    }

    fun resolve(state:AppState,op:Operation):Operation {
        if(op.kind!="course.move")return op
        fun required(key:String)=op.args[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            ?: error("请说明课程名称、原日期和目标日期")
        val name=required("name")
        val source=LocalDate.parse(required("sourceDate"))
        val target=LocalDate.parse(required("targetDate"))
        val fromPeriod=op.args["sourcePeriod"]?.jsonPrimitive?.intOrNull
        val candidates=CoreFunctions.occurrences(state,source).filter { !it.pending &&
            it.name.contains(name,true) && (fromPeriod==null || fromPeriod in it.startPeriod..it.endPeriod) }
        val matches=candidates.filter { it.name==name }.ifEmpty { candidates }
        require(matches.size==1) {
            if(matches.isEmpty()) "$source 找不到已确认的「$name」，请核对实际上课日期。"
            else "$source 有多节匹配课程，请指定原节次："+matches.joinToString { "${it.name} 第${it.startPeriod}节" }
        }
        val course=matches.single()
        val original=course.id.substringAfterLast(':')
        val previous=state.courseExceptions.singleOrNull { !it.deleted && it.ruleId==course.ruleId && it.date==original }
        val start=op.args["startPeriod"]?.jsonPrimitive?.int ?: course.startPeriod
        val end=op.args["endPeriod"]?.jsonPrimitive?.int ?: start+course.endPeriod-course.startPeriod
        val room=op.args["room"]?.jsonPrimitive?.contentOrNull ?: course.room
        return Operation(op.id,if(previous==null)"course.exception" else "courseException.update",previous?.id,previous?.version,buildJsonObject {
            put("date",original);put("ruleId",course.ruleId);put("movedDate",target.toString())
            put("startPeriod",start);put("endPeriod",end);put("room",room);put("cancelled",false)
            put("moveFrom",source.toString());put("ruleVersion",state.courseRules.single { it.id==course.ruleId }.version)
        })
    }
}
