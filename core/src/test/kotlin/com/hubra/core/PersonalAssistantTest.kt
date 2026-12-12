package com.hubra.core

import java.time.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import kotlin.test.*

class PersonalAssistantTest {
    private val state=InitialData.create()
    private val now=Instant.parse("2026-12-12T13:00:00Z")
    private val today=LocalDate.parse("2026-12-12")

    @Test fun currentSchemaSurvivesLegacyAndCurrentRoundTrips() {
        for(version in 1..StateMigration.CURRENT) {
            val old=HubraJson.json.encodeToJsonElement(state.copy(schemaVersion=version)).jsonObject
            val restored=StateMigration.toV3(HubraJson.json.decodeFromJsonElement<AppState>(JsonObject(old-"exams")),now)
            RestoreValidation.checkState(restored)
            assertEquals(StateMigration.CURRENT,restored.schemaVersion)
            assertEquals(state.accounts,restored.accounts)
            assertTrue(restored.exams.isEmpty())
        }
        assertFails { StateMigration.toV3(state.copy(schemaVersion=99),now) }
    }

    @Test fun weeklyJournalIsNeverReplacedWithTodaysCheckedItem() {
        val journal=Task("w","周记",date="2026-11-28",repeat="weekly")
        val s=state.copy(tasks=listOf(journal),taskCompletions=listOf(TaskCompletion("done","w",today.toString(),now.toString())))
        assertTrue(CoreFunctions.expiredTasks(s,today).isEmpty())
        assertTrue(CoreFunctions.expiredTasks(s,today.plusDays(2)).isEmpty())
        val missed=CoreFunctions.expiredTasks(s,today.minusDays(1)).single()
        assertEquals("2026-12-05",missed.date)
        assertFalse(missed.completed)
        val keep=CoreFunctions.expiredTasks(s.copy(tasks=listOf(journal.copy(carryOver=true))),today)
        assertEquals(setOf("2026-11-28","2026-12-05"),keep.map { it.date }.toSet())
        assertFalse(keep.any { it.completed })
    }

    @Test fun postponementUsesChosenDateThenFollowsThatInstance() {
        val s=state.copy(tasks=listOf(Task("w","周记",date="2026-11-28",repeat="weekly")))
        fun move(s:AppState,date:String,to:String)=DomainEngine.apply(s,Operation("move$date","task.defer","w",args=buildJsonObject {
            put("date",date);put("targetDate",to)
        }),now).state
        val moved=move(move(s,"2026-12-05","2026-12-06"),"2026-12-06","2026-12-07")
        assertEquals("2026-12-05", moved.taskDeferrals.single().sourceDate)
        assertEquals("2026-12-07",CoreFunctions.expiredTasks(moved,today.minusDays(1)).single().date)
        assertEquals("2026-11-28",moved.tasks.single().date)
    }

    @Test fun spendingUsesFullLedgerAndRefundDay() {
        fun tx(id:String,note:String,cents:Long,day:String="2026-12-01",type:String="expense",related:String?=null)=
            Transaction(id,type,"bank",cents,day,note,category="其他",relatedId=related,createdAt=now.toString(),modifiedAt=now.toString())
        val s=state.copy(transactions=listOf(tx("1","外套和衣服",12000,"2026-11-30"),tx("2","原路退回",2000,type="refund",related="1"),
            tx("3","裤子",5900),tx("4","衣服",10000,type="transfer"),tx("5","衣服",4500).copy(deleted=true))+
            (1..20).map { tx("d$it","餐饮",500) })
        val query=assertNotNull(Spending.localQuestion("我衣服花了多少钱了？",today))
        val result=Spending.answer(s,query,today)
        assertContains(result,"净支出 ¥39.00")
        assertContains(result,"净支出 ¥159.00")
        assertContains(Spending.answer(s,Spending.localQuestion("我上个月买衣服花了多少",today)!!,today),"净支出 ¥120.00")
        assertNull(Spending.localQuestion("衣服199",today))
        assertNull(Spending.localQuestion("帮我查一下衣服花了多少，再记一笔午餐",today))
    }

    @Test fun examsAreIndependentOfPeriodsUndoableAndDeduplicated() {
        val args=buildJsonObject {
            put("name","信号处理");put("start","08:35");put("end","10:25")
            put("date","2027-01-28");put("requirements","携带学生证、计算器")
        }
        val add=DomainEngine.apply(state,Operation("new","exam.create",args=args),now)
        assertEquals("success",add.result.status)
        val saved=HubraJson.json.decodeFromString<AppState>(HubraJson.json.encodeToString(add.state))
        RestoreValidation.checkState(saved)
        assertEquals("携带学生证、计算器",saved.exams.single().requirements)
        assertEquals(state.courseRules,saved.courseRules)
        assertNotEquals("success",DomainEngine.apply(saved,Operation("again","exam.create",args=args),now).result.status)
        val undo=DomainEngine.apply(saved,Operation("x","undo",args=buildJsonObject {put("operationId","new")}),now)
        assertEquals("success",undo.result.status)
        assertTrue(undo.state.exams.single().deleted)
        assertTrue(undo.state.currentExams().isEmpty())
        assertFails { saved.exams.single().copy(end="08:00").validate(saved) }
    }

    @Test fun paymentDraftsRejectAmbiguousNotificationsAndTransfers() {
        val draft=PaymentDrafts.payment("微信支付 支付成功 ¥19.90","微信支付",today,"id")!!
        assertEquals(1990L,draft.cents)
        for(msg in listOf("到账9元","已支付19元，优惠2元","付款失败 5元","支付成功 5元 已退款","收到验证码 123456"))
            assertNull(PaymentDrafts.payment(msg,"微信支付",today,"id"))
        val row="2026-12-01 12:00:00,支出,¥19.90,\"短袖,衣服\",零钱,abc,商户消费"
        val preview=PaymentDrafts.parse(PaymentDrafts.csv("微信账单\n交易时间,收/支,金额(元),商品,支付方式,交易单号,交易类型\n$row\n$row\n2026-12-02,支出,10,商户,零钱,q,转账\n"))
        assertEquals(2,preview.skipped)
        assertEquals("短袖,衣服",preview.drafts.single().note)
        assertEquals("服饰",preview.drafts.single().category)
        assertEquals("wechat",preview.drafts.single().account)
    }
}
