package com.hubra.app.ai

import com.hubra.core.*
import java.time.LocalDate
import kotlinx.serialization.json.*

/** Bind natural-language moves to one occurrence before persisting the retry plan. */
object CourseMoves {
    private const val day = "(?:今天|明天|后天|(?:这|本|下)?周[一二三四五六日天])"
    private const val number = """(?:\d{1,2}|十[一二三四五六七八九]?|[一二三四五六七八九])"""
    private const val period = """第?($number)(?:[-—–~～到至、]第?($number))?节"""
    private val single = Regex("""(?:请|帮我|麻烦)?(?:把|将)?($day)的?(.{1,80}?)(?:调整到|调整至|调到|调至|改到|移到|挪到)($day)(?:$period)?(?:，?教室不变)?[。！]?""")
    private val sourceFirst = Regex("""${period}的?(.+)""")
    private val sourceLast = Regex("""(.+?)的?$period""")
    private val unsafeName = Regex("不|别|所有|以后|之后|每周|长期|全部|和|，|、|调到|改到|移到|挪到|上午|下午|晚上|节|[?？]")

    private fun periodNumber(value: String): Int {
        value.toIntOrNull()?.let { return it }
        val units = "零一二三四五六七八九".indexOf(value.last())
        return if (value.startsWith("十")) 10 + units.coerceAtLeast(0) else units
    }

    private fun date(token: String, today: LocalDate, reference: LocalDate): LocalDate = when (token) {
        "今天" -> today
        "明天" -> today.plusDays(1)
        "后天" -> today.plusDays(2)
        else -> {
            val week = when {
                token.startsWith("下") -> today.plusWeeks(1)
                token.startsWith("周") -> reference
                else -> today
            }
            val offset = "一二三四五六日".indexOf(token.last().let { if (it == '天') '日' else it })
            week.minusDays(week.dayOfWeek.value - 1L).plusDays(offset.toLong())
        }
    }

    fun parse(text: String, today: LocalDate, id: String): Operation? {
        val normalized = text.trim().replace(" ", "").replace("星期", "周")
        val (source, description, target, start, end) = single.matchEntire(normalized)?.destructured ?: return null
        val before = sourceFirst.matchEntire(description)?.groupValues
        val after = sourceLast.matchEntire(description)?.groupValues
        val name = before?.get(3) ?: after?.get(1) ?: description
        if (unsafeName.containsMatchIn(name)) return null
        val originalStart = before?.get(1) ?: after?.get(2)
        val originalEnd = before?.get(2) ?: after?.get(3)
        val from = date(source, today, today)
        return Operation("$id:move", "course.move", args = buildJsonObject {
            put("name", name)
            put("sourceDate", from.toString())
            put("targetDate", date(target, today, from).toString())
            if (originalStart != null) put("sourcePeriod", periodNumber(originalStart))
            if (!originalEnd.isNullOrEmpty()) put("sourceEndPeriod", periodNumber(originalEnd))
            if (start.isNotEmpty()) {
                put("startPeriod", periodNumber(start))
                put("endPeriod", periodNumber(end.ifEmpty { start }))
            }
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
        val fromEnd = op.args["sourceEndPeriod"]?.jsonPrimitive?.intOrNull
        val candidates = CoreFunctions.occurrences(state, source).filter { occurrence ->
            !occurrence.pending && occurrence.name.contains(name, true) && when {
                fromEnd != null -> fromPeriod == occurrence.startPeriod && fromEnd == occurrence.endPeriod
                fromPeriod != null -> fromPeriod in occurrence.startPeriod..occurrence.endPeriod
                else -> true
            }
        }
        val matches=candidates.filter { it.name==name }.ifEmpty { candidates }
        require(matches.size==1) {
            if(matches.isEmpty()) "$source 找不到已确认的「$name」，请核对实际上课日期和原节次。"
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
