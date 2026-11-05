package com.hubra.app.ui

import android.content.ClipData
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hubra.core.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

fun today(): LocalDate = LocalDate.now(CoreFunctions.zone)
fun uid(): String = UUID.randomUUID().toString()
fun money(amount: Long?): String = amount?.let { "¥${DomainEngine.formatMoney(it)}" } ?: "未初始化"
fun cents(text: String): Long = BigDecimal(text.trim()).movePointRight(2).longValueExact()
fun args(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.map { (key,value) ->
    key to when(value) { null -> JsonNull; is JsonElement -> value; is Boolean -> JsonPrimitive(value); is Number -> JsonPrimitive(value); else -> JsonPrimitive(value.toString()) }
}.toMap())
fun operation(kind: String, target: String? = null, version: Long? = null, values: JsonObject = args()): Operation = Operation(uid(),kind,target,version,values)

data class Input(val key: String, val label: String, val initial: String = "", val type: String = "text", val options: List<Pair<String,String>> = emptyList(), val required: Boolean = false, val placeholder: String = "", val suggest: Boolean = false)
/** fetchOptions：可选的在线候选读取（如模型列表），参数为对话框当前输入值；结果供 suggest=true 的字段选择。 */
data class Editor(val title: String, val inputs: List<Input>, val help: String = "", val save: suspend (Map<String,String>) -> String, val remove: (suspend () -> String)? = null,
    val fetchOptions: (suspend (Map<String,String>) -> List<String>)? = null, val fetchLabel: String = "获取模型列表")
typealias Edit = (Editor) -> Unit
typealias Run = (suspend () -> String) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun EditorDialog(editor: Editor, busy: Boolean, onClose: () -> Unit, onSave: (Map<String,String>) -> Unit, onDelete: () -> Unit) {
    var values by rememberSaveable(editor.title,editor.inputs.map{it.initial}) { mutableStateOf(editor.inputs.associate{it.key to it.initial}) }
    fun change(key:String,value:String){values=values+mapOf(key to value)}
    var fetched by remember(editor.title) { mutableStateOf<List<String>>(emptyList()) }
    var fetchStatus by remember(editor.title) { mutableStateOf("") }
    var fetching by remember(editor.title) { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun pick(field:Input,model:String) {
        val current=values[field.key].orEmpty()
        change(field.key,if(field.type=="multiline")(current.lines().map{it.trim()}.filter{it.isNotBlank()}+model).distinct().joinToString("\n") else model)
    }
    Dialog(onDismissRequest={if(!busy)onClose()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=24.dp).imePadding().navigationBarsPadding().heightIn(max=LocalConfiguration.current.screenHeightDp.dp*.88f),shape=MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(editor.title,style=MaterialTheme.typography.headlineSmall)
            if(editor.help.isNotBlank()) Text(editor.help,style=MaterialTheme.typography.bodySmall)
            editor.fetchOptions?.let { fetch ->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick={
                        fetching=true;fetchStatus="正在获取…"
                        scope.launch {
                            try { fetched=fetch(values);fetchStatus="已获取 ${fetched.size} 个模型，点字段下方的“选择模型”填入" }
                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                            catch(e:Exception){fetched=emptyList();fetchStatus=e.message ?: "获取失败"}
                            finally { fetching=false }
                        }
                    },enabled=!busy && !fetching,modifier=Modifier.testTag("editor.fetch")){Text(if(fetching)"获取中…" else editor.fetchLabel)}
                    if(fetchStatus.isNotBlank())Text(fetchStatus,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            editor.inputs.forEach { field ->
                val value=values[field.key].orEmpty()
                when {
                    field.type=="bool" -> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(field.label,Modifier.weight(1f));Switch(value=="true",{change(field.key,it.toString())},enabled=!busy)}
                    field.options.isNotEmpty() -> Choice(field.label,value,field.options,{change(field.key,it)},enabled=!busy)
                    else -> OutlinedTextField(value,{change(field.key,it)},label={Text(field.label)},placeholder={field.placeholder.takeIf{it.isNotBlank()}?.let{Text(it)}},modifier=Modifier.fillMaxWidth(),enabled=!busy,singleLine=field.type!="multiline",minLines=if(field.type=="multiline")2 else 1,
                        visualTransformation=if(field.type=="secret")PasswordVisualTransformation() else VisualTransformation.None)
                }
                if(field.suggest && fetched.isNotEmpty()) ModelPicker(field.key,if(field.type=="multiline")"追加备用模型" else "选择模型",fetched,!busy){pick(field,it)}
            }
            Button(onClick={onSave(values)},enabled=!busy && editor.inputs.all{!it.required || values[it.key].orEmpty().isNotBlank()},modifier=Modifier.fillMaxWidth()){Text(if(busy)"保存中…" else "保存")}
            Row { if(editor.remove!=null)TextButton(onClick=onDelete,enabled=!busy){Text("删除",color=MaterialTheme.colorScheme.error)};TextButton(onClick=onClose,enabled=!busy){Text("取消")}}
            Spacer(Modifier.height(24.dp))
            }
        }
    }
}
@Composable private fun ModelPicker(key: String, label: String, models: List<String>, enabled: Boolean, onPick: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box { TextButton(onClick={expanded=true},enabled=enabled,modifier=Modifier.testTag("editor.pick.$key")){Text("$label（${models.size}）")}
        DropdownMenu(expanded,onDismissRequest={expanded=false},modifier=Modifier.heightIn(max=360.dp)){models.forEach{m->DropdownMenuItem(text={Text(m)},onClick={onPick(m);expanded=false},modifier=Modifier.testTag("editor.option.$m"))}}
    }
}
@Composable fun Choice(label: String, value: String, options: List<Pair<String,String>>, onChange: (String)->Unit, enabled: Boolean=true) {
    var expanded by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),enabled=enabled){Text("$label：${options.firstOrNull{it.first==value}?.second ?: value.ifBlank{"请选择"}}")}
        DropdownMenu(expanded,onDismissRequest={expanded=false}){options.forEach{(id,name)->DropdownMenuItem(text={Text(name)},onClick={onChange(id);expanded=false})}}
    }
}
@Composable fun Page(content: @Composable ColumnScope.()->Unit) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp),content=content) }
@Composable fun Section(title: String, subtitle: String?=null, content: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) { Text(title,style=MaterialTheme.typography.titleMedium);subtitle?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};content() }
    }
}
@Composable fun ActionRow(vararg buttons: Pair<String,()->Unit>) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){buttons.forEach{(label,click)->TextButton(onClick=click,modifier=Modifier.weight(1f)){Text(label)}}} }
@Composable fun Empty(text: String) { Text(text,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp)) }
fun Map<String,String>.text(key:String):String=get(key).orEmpty().trim()
fun Map<String,String>.optional(key:String):String?=text(key).takeIf{it.isNotBlank()}
val repeatOptions=listOf("none" to "不重复","daily" to "每天","weekdays" to "工作日","weekly" to "每周")
val typeOptions=listOf("expense" to "支出","income" to "收入","transfer" to "转账 / 充值","refund" to "退款")
fun accountOptions(state:AppState)=state.accounts.map{it.id to it.name}
fun activeCourses(state:AppState)=state.courses.filter{!it.deleted && it.semesterId==state.settings.activeSemesterId}
fun activeRules(state:AppState):List<CourseRule> {
    val courseIds=activeCourses(state).map{it.id}.toSet()
    return state.courseRules.filter{!it.deleted && it.courseId in courseIds}
}
fun activeExceptions(state:AppState):List<CourseException> {
    val ruleIds=activeRules(state).map{it.id}.toSet()
    return state.courseExceptions.filter{!it.deleted && it.ruleId in ruleIds}
}
fun semesterOptions(state:AppState)=state.semesters.map{it.id to "${it.name} · ${it.startDate}"}
fun activeSemesterName(state:AppState)=state.semesters.find{it.id==state.settings.activeSemesterId}?.name?:"当前学期"

/** A stable identity for a destination, including nested settings pages. */
data class ScreenKey(val value: String) {
    val root: String get() = value.substringBefore(':')
}
fun key(page: String): ScreenKey = ScreenKey(page)

fun isOverdueTask(date: String?, completed: Boolean, today: String): Boolean =
    !completed && date?.let { runCatching { LocalDate.parse(it) < LocalDate.parse(today) }.getOrDefault(false) } == true

fun mergeMealAttachmentIds(existing: List<String>, added: List<String> = emptyList(), removed: List<String> = emptyList()): List<String> =
    (existing + added).distinct().filterNot { it in removed }

fun reportSummary(content: String, maxLines: Int = 3): String {
    val lines = content.lines()
    if (lines.size <= maxLines) return content
    return lines.take(maxLines).joinToString("\n") + "\n…"
}

fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
}
