package com.hubra.core

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
data class PaymentDraft(val id:String,val date:String,val cents:Long,val note:String,val type:String="expense",
                        val account:String="",val category:String="其他")

object PaymentDrafts {
    fun stableId(text:String)="bill-"+UUID.nameUUIDFromBytes(text.toByteArray(Charsets.UTF_8))
    private fun amount(value:String):Long?=runCatching {
        BigDecimal(value.replace(Regex("""[¥￥,\s元]"""),"")).movePointRight(2).longValueExact()
    }.getOrNull()?.takeIf { it>0 }
    private val incoming=Regex("收款|到账|退款|转账|红包|充值|失败|撤销|验证码|待支付|待付款|未支付|未付款|还款|优惠券")
    fun payment(text:String,source:String,date:LocalDate,key:String):PaymentDraft? {
        if(incoming.containsMatchIn(text)) return null
        val money=Regex("""(?:[¥￥]\s*\d+(?:\.\d{1,2})?(?![\d.])|\d+(?:\.\d{1,2})?\s*元)""")
        val hit=money.findAll(text).singleOrNull() ?: return null
        if(!Regex("""支付成功|付款成功|已支付|成功支付|已付款|支付金额|实付金额|支付凭证""").containsMatchIn(text)) return null
        val cents=amount(hit.value) ?: return null
        return PaymentDraft(stableId("$source|$date|$key|$cents"),date.toString(),cents,source)
    }

    /** Ambiguous or undated screenshots must be dated by the user. */
    fun screenshotDay(text: String, today: LocalDate): LocalDate? {
        val date = Regex("""(?<!\d)(20\d{2})[年./-](\d{1,2})[月./-](\d{1,2})(?!\d)日?""")
        val parts = date.findAll(text).map { it.groupValues.drop(1).map(String::toInt) }.distinct().singleOrNull() ?: return null
        return runCatching { LocalDate.of(parts[0], parts[1], parts[2]) }.getOrNull()?.takeIf { it <= today }
    }

    /** A quoted field may contain a comma, a newline, or an escaped quote. */
    fun csv(text:String):List<List<String>> {
        val rows=mutableListOf<List<String>>()
        var row=mutableListOf<String>()
        val field=StringBuilder()
        var quoted=false
        var i=0
        while(i<text.length){
            val c=text[i++]
            when {
                c=='"' && quoted && text.getOrNull(i)=='"' -> { field.append('"');i++ }
                c=='"' -> quoted=!quoted
                !quoted && (c==',' || c=='\n') -> {
                    row+=field.toString().trim();field.clear()
                    if(c=='\n'){ rows+=row;row=mutableListOf() }
                }
                c!='\r' -> field.append(c)
            }
            require(rows.size<=30000 && row.size<=200) { "请缩短账单导出范围" }
        }
        require(!quoted){"账单引号不完整"}
        if(row.isNotEmpty() || field.isNotEmpty()){row+=field.toString().trim();rows+=row}
        return rows
    }

    data class Preview(val drafts:List<PaymentDraft>,val skipped:Int)
    fun parse(rows:List<List<String>>):Preview {
        val index=rows.indexOfFirst { row-> row.any { "交易时间" in it || "交易创建时间" in it } && row.any { "金额" in it } }
        require(index>=0){"未找到交易表头，请选择微信或支付宝导出的明细文件"}
        val header=rows[index].map { it.trim().removePrefix("\uFEFF").replace(" ","") }
        fun column(vararg labels:String)=header.indexOfFirst { it in labels }
        val time=column("交易时间","交易创建时间")
        val amountIndex=column("金额","金额(元)","金额（元）")
        val direction=column("收/支","收支","收/支类型")
        val status=column("当前状态","交易状态","状态")
        val number=column("交易单号","交易订单号","交易号")
        val product=column("商品","商品说明","商品名称")
        val merchant=column("交易对方","商户名称")
        val method=column("支付方式","收/付款方式","付款方式")
        val kind=column("交易类型","交易分类")
        require(minOf(time,amountIndex,direction)>=0){"缺少交易日期、金额或收支方向"}
        val items=mutableMapOf<String,PaymentDraft>()
        var skipped=0
        for(row in rows.drop(index+1)) {
            if(row.all { it.isBlank() })continue
            fun field(i:Int)=row.getOrNull(i).orEmpty().trim().trimStart('\'')
            val rawDate=field(time)
            val day=runCatching {
                rawDate.toDoubleOrNull()?.let { LocalDate.of(1899,12,30).plusDays(it.toLong()) }
                    ?: LocalDate.parse(rawDate.take(10).replace('/','-'))
            }.getOrNull()
            val cents=amount(field(amountIndex))
            val state=field(status)
            val transfer=Regex("转账|充值|还款|提现|理财").containsMatchIn(field(kind))
            val type=when {
                field(direction)=="收入" && ("退款" in field(kind) || "退款" in state) -> "refund"
                field(direction)=="收入" -> "income"
                field(direction)=="支出" -> "expense"
                else -> ""
            }
            if(day==null || cents==null || type.isBlank() || transfer ||
                Regex("失败|关闭|撤销|待付|处理中|已取消|待收款").containsMatchIn(state)) {skipped++;continue}
            val note=listOf(field(merchant),field(product)).filter { it.isNotBlank() && it!="/" }.distinct().joinToString(" · ").take(160)
            val id=stableId(field(number).ifBlank { "$rawDate|$note|$type|$cents" })
            val account=when { "零钱" in field(method)->"wechat";Regex("银行|信用卡|储蓄卡").containsMatchIn(field(method))->"bank";else->"" }
            val category=if(Spending.clothing.any { it in note }) "服饰" else field(kind).ifBlank { "其他" }
            if(id in items)skipped++ else items[id]=PaymentDraft(id,day.toString(),cents,note,type,account,category)
        }
        return Preview(items.values.toList(),skipped)
    }
}

/** Exact IDs are suppressed. Fuzzy matches remain reviewable, never silently merged. */
class PaymentReview(transactions: List<Transaction>, candidates: List<PaymentDraft>) {
    private val known = transactions.mapTo(hashSetOf()) { it.id }
    val pending = candidates.distinctBy { it.id }.filterNot { it.id in known }
    private fun signature(x: PaymentDraft) = Triple(x.date, x.cents, x.type)
    private val saved = transactions.filterNot { it.deleted }.groupBy { Triple(it.date, it.amountCents, it.type) }
    private val counts = pending.groupingBy(::signature).eachCount()
    fun matches(item: PaymentDraft) = saved[signature(item)].orEmpty()
    fun needsReview(item: PaymentDraft) = matches(item).isNotEmpty() || (counts[signature(item)] ?: 0) > 1
    fun canBatch(item: PaymentDraft, account: String, today: LocalDate) =
        item.type in setOf("expense","income") && item.date <= today.toString() && account.isNotBlank() && !needsReview(item)
    fun nightlyCount(today: LocalDate) = pending.count { it.date <= today.toString() }
}
