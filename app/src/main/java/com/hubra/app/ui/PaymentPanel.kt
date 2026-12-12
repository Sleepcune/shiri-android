package com.hubra.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import com.hubra.app.data.BillFiles
import com.hubra.app.system.PaymentInbox
import com.hubra.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PaymentPanel(state:AppState,edit:Edit,execute:Execute,run:Run,pickImage:(String)->Unit) {
    val context=LocalContext.current
    val revision by PaymentInbox.revision.collectAsState()
    val inbox=remember(revision){PaymentInbox.read(context)}
    var file by remember { mutableStateOf(emptyList<PaymentDraft>()) }
    var skipped by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var count by remember { mutableIntStateOf(20) }
    var fallback by remember { mutableStateOf("") }
    val picker=rememberLauncherForActivityResult(OpenDocument()){ uri->
        if(uri!=null)run {
            val preview=withContext(Dispatchers.IO){ BillFiles.load(context,uri) }
            file=preview.drafts
            skipped=preview.skipped
            selected=emptySet()
            count=20
            "读取 ${file.size} 笔，尚未入账"
        }
    }
    val checks = remember(file, inbox, state.transactions) { PaymentReview(state.transactions, inbox + file) }
    val drafts = checks.pending
    val today = today()
    fun remove(x:PaymentDraft){
        selected=selected-x.id
        if(x in inbox)PaymentInbox.change(context,remove=x.id)
        file=file.filterNot { it.id==x.id }
    }
    fun account(x:PaymentDraft) = x.account.takeIf { id -> state.accounts.any { it.id == id } } ?: fallback
    fun reason(x: PaymentDraft): String {
        val matches = checks.matches(x)
        return when {
            matches.isNotEmpty() -> "同日同额已记 ${matches.size} 笔：" + matches.take(3).joinToString("、") { tx ->
                val name = state.accounts.find { it.id == tx.accountId }?.name.orEmpty()
                "$name ${tx.note.ifBlank { tx.category }}"
            }
            checks.needsReview(x) -> "待确认中有同日同额记录，请逐笔核对"
            else -> ""
        }
    }
    fun review(x:PaymentDraft) {
        val form=transactionEditor(state,{ op ->
            val result=execute(op.copy(targetId=x.id))
            remove(x)
            result
        },type=x.type)
        val fields=mapOf("date" to x.date,"note" to x.note,"category" to x.category,
            "accountId" to account(x),"amount" to DomainEngine.formatMoney(x.cents))
        edit(form.copy(title="核对这笔账",help=reason(x).ifBlank { "请核对实际付款账户和金额。" },
            inputs=form.inputs.map { field -> fields[field.key]?.let { field.copy(initial=it,required=field.required || field.key=="accountId") } ?: field }))
    }
    Section("补记账","只在本机解析，确认后才入账。请先解压微信或支付宝导出的文件。") {
        ActionRow("选择 CSV / XLSX" to {picker.launch(arrayOf("*/*"))},"付款截图" to {pickImage("payment")})
        if(file.isNotEmpty() || skipped>0){
            Text("文件 ${file.size} 笔 · 跳过 $skipped 行（转账、重复、无效或无法判断）")
            TextButton(onClick={file=emptyList();skipped=0;selected=emptySet()}) { Text("清除文件预览") }
        }
        val existing=inbox.size+file.size-drafts.size
        if(existing>0) Text("已跳过 $existing 条有相同交易标识的记录（含撤销和删除）")
        if(drafts.isEmpty()) Text("暂无待确认的流水")
        else {
            Choice("未识别时的账户",fallback,listOf("" to "逐笔确认")+accountOptions(state),{ fallback=it;selected=emptySet() })
            val chosen=drafts.filter { it.id in selected && checks.canBatch(it,account(it),today) }
            Button(enabled=chosen.isNotEmpty(),onClick={
                run {
                    var saved=0
                    for(item in chosen){
                        execute(operation("transaction.create",target=item.id,values=args("accountId" to account(item),"date" to item.date,
                            "amountCents" to item.cents,"type" to item.type,"note" to item.note,"category" to item.category,"source" to "bill")))
                        remove(item)
                        saved++
                    }
                    "已入账 $saved 笔"
                }
            }) { Text("确认所选 ${chosen.size} 笔（共 ${drafts.size} 笔待核对）") }
            drafts.take(count).forEach { item ->
                HorizontalDivider()
                val warning = reason(item)
                val type=when(item.type){"income"->"收入";"refund"->"退款";else->"支出"}
                Row(Modifier.fillMaxWidth()){
                    Checkbox(item.id in selected && checks.canBatch(item,account(item),today),{checked->selected=if(checked) selected+item.id else selected-item.id},
                        enabled=checks.canBatch(item,account(item),today))
                    Column(Modifier.weight(1f)){
                        Text("${item.date} · $type ${money(item.cents)}",style=MaterialTheme.typography.titleSmall)
                        Text(item.note.ifBlank { "待补充说明" })
                        Text(warning.ifBlank { state.accounts.find { it.id==account(item) }?.name ?: "需确认账户" },
                            style=MaterialTheme.typography.bodySmall)
                    }
                }
                ActionRow("核对并记账" to {review(item)},"忽略" to {remove(item)})
            }
            if(count<drafts.size)TextButton(onClick={count+=20}){Text("继续查看")}
        }
    }
    Section("付款通知识别","可选。系统通知使用权范围较广，素日仅处理勾选来源的付款提示。只保留日期、金额、来源及去重标识，最多 100 条。不会上传原通知。") {
        PaymentInbox.sources.forEach { (key,label) ->
            Row(Modifier.fillMaxWidth()) {
                Text(label,Modifier.weight(1f))
                Switch(remember(revision,key){PaymentInbox.enabled(context,key)},{PaymentInbox.enable(context,key,it)})
            }
        }
        TextButton(onClick={run {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            "请在系统设置中选择素日"
        }}){Text("管理系统通知使用权")}
        TextButton(onClick={run { if(context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)) "系统已授权，付款通知可能不包含金额" else "尚未授予系统通知使用权" }}){Text("检查授权")}
    }
}
