package com.hubra.core

import java.time.LocalDate
import kotlinx.serialization.json.*

/** Structured queries are evaluated against the full local ledger. No model-generated totals. */
object Spending {
    val clothing=listOf("服饰","衣服","服装","衣物","穿搭","外套","裤子","长裤","短裤","牛仔裤","裙子","连衣裙","衬衫","羽绒服","卫衣","毛衣","大衣","T恤","袜子","鞋子","运动鞋","球鞋","上衣")
    fun localQuestion(input:String,today:LocalDate):JsonObject? {
        val m=Regex("""(?:帮我查一下|查一下|我)?(上个月|上月|本月|这个月|今天|昨天|这周|本周|今年|累计|总共|历史)?(?:我|我的)?(?:买|买了|在)?(衣服|服饰|服装|衣物|穿搭|外卖|餐饮|交通|奶茶)?(?:上|一共|总共|都|一共花了)?(?:花了|花|用了|消费了|支出|消费|花费了|花费)?多少(?:钱|元)?(?:了|啊|呢|呀)?[?？。!！]*""").matchEntire(input.trim().replace(" ","")) ?: return null
        if (m.groupValues[2].isEmpty() && listOf("消费","支出","花").none { it in input }) return null
        return buildJsonObject {
            put("domain","ledger")
            if(m.groupValues[2].isNotBlank()) put("keyword",m.groupValues[2])
            val first=today.withDayOfMonth(1)
            when(m.groupValues[1]){
                "今天","昨天" -> put("date",today.minusDays(if(m.groupValues[1]=="昨天")1 else 0).toString())
                "本月","这个月" -> put("startDate",first.toString())
                "上月","上个月" -> {put("startDate",first.minusMonths(1).toString());put("endDate",first.minusDays(1).toString())}
                "本周","这周" -> put("startDate",today.minusDays(today.dayOfWeek.value-1L).toString())
                "今年" -> put("startDate",today.withDayOfYear(1).toString())
                "累计","总共","历史" -> put("allTime",true)
                else -> put("compare",true)
            }
        }
    }

    fun answer(state:AppState,args:JsonObject,today:LocalDate):String {
        fun text(key:String)=args[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val account=text("accountId")
        require(account==null || state.accounts.any { it.id==account }) { "未找到指定账户" }
        val category=text("category")
        val word=text("keyword") ?: text("search")
        val match=word ?: category
        val clothes=match in clothing.take(5)
        val terms=if(clothes)clothing else listOfNotNull(word)
        val date=text("date")?.let(LocalDate::parse)
        val from=text("startDate")?.let(LocalDate::parse)
        val to=text("endDate")?.let(LocalDate::parse)
        val first=state.transactions.filterNot { it.deleted }.minOfOrNull { LocalDate.parse(it.date) }?.coerceAtMost(today) ?: today
        fun total(label:String,start:LocalDate,end:LocalDate,details:Boolean):String {
            val result=LedgerQueries.summary(state,LedgerFilter(account,start,end,if(clothes)null else category,terms=terms))
            val items=result.records.filter { it.type=="expense" || it.type=="refund" }
            val lines=items.take(6).joinToString("\n") { "${it.date}  ${it.note.ifBlank { it.category }}  ${if(it.type=="refund")"退款 " else ""}¥${DomainEngine.formatMoney(it.amountCents)}" }
            return "$label（$start 至 $end）"+if(items.isEmpty()) "未找到匹配流水" else
                "\n净支出 ¥${DomainEngine.formatMoney(result.netCents)} · 共 ${items.size} 笔\n支出 ¥${DomainEngine.formatMoney(result.expenseCents)} · 退款 ¥${DomainEngine.formatMoney(result.refundCents)}"+
                if(details)"\n$lines"+if(items.size>6)"\n仅展示最近 6 笔，合计包含全部匹配记录" else "" else ""
        }
        val scope=listOfNotNull(state.accounts.find { it.id==account }?.name, if(clothes)"服饰（按分类和备注关键词匹配）" else listOfNotNull(category,word).joinToString(" · ")).filter { it.isNotEmpty() }.joinToString(" · ")
        val compare=args["compare"]?.jsonPrimitive?.booleanOrNull==true ||
            (match!=null && date==null && from==null && to==null && text("allTime")!="true")
        val result=when {
            compare -> total("本月",today.withDayOfMonth(1),today,false)+"\n\n"+total("累计",first,today,true)
            text("allTime")=="true" -> total("累计",first,today,true)
            else -> total("已记",from ?: date ?: if(to!=null)minOf(first,to) else today,to ?: date ?: today,true)
        }
        return listOf(scope,result).filter { it.isNotEmpty() }.joinToString("\n")
    }
}
