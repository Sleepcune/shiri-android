package com.hubra.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.hubra.app.data.AppLogEntry
import com.hubra.app.data.AppLogStore

/** 日志筛选：性能 = 每轮对话的分段耗时与诊断；API = 每次请求；问题 = WARN/ERROR。 */
internal enum class LogFilter(val label: String) { All("全部"), Performance("性能"), Api("API"), Problems("问题") }

internal fun filterLogs(entries: List<AppLogEntry>, filter: LogFilter): List<AppLogEntry> = when(filter) {
    LogFilter.All -> entries
    LogFilter.Performance -> entries.filter { it.category=="性能" }
    LogFilter.Api -> entries.filter { it.category=="API" }
    LogFilter.Problems -> entries.filter { it.level=="WARN" || it.level=="ERROR" }
}

@Composable
fun LogsScreen() {
    val context=LocalContext.current
    val store=remember(context){AppLogStore(context)}
    var entries by remember { mutableStateOf(emptyList<AppLogEntry>()) }
    var feedback by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LogFilter.All) }
    fun refresh() { entries=runCatching { store.entries() }.getOrDefault(emptyList());feedback="日志已刷新" }
    LaunchedEffect(store) { entries=runCatching { store.entries() }.getOrDefault(emptyList()) }
    val shown=filterLogs(entries,filter)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=16.dp)) {
        item {
            Text("运行日志",style=MaterialTheme.typography.headlineMedium)
            Text("每轮对话会记录一条“性能”明细：记录输入、准备上下文、API 请求（握手 / 等待服务端 / 下载、tokens、思考量）、执行操作各用了多久，并给出一句诊断。不会记录请求正文或 API Key。",
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            ActionRow(
                "刷新" to ::refresh,
                "复制日志" to { copyText(context,"素日运行日志",AppLogStore.formatForCopy(shown));feedback=if(filter==LogFilter.All)"日志已复制" else "已复制“${filter.label}”日志" }
            )
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                LogFilter.entries.forEach { f ->
                    FilterChip(selected=filter==f,onClick={filter=f},label={ Text(f.label) },modifier=Modifier.testTag("logs.filter.${f.name}"))
                }
            }
            TextButton(onClick={store.clear();entries=emptyList();feedback="日志已清除"},enabled=entries.isNotEmpty()) { Text("清除日志",color=MaterialTheme.colorScheme.error) }
            if(feedback.isNotBlank())Text(feedback,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if(shown.isEmpty())item { Empty(if(entries.isEmpty())"暂无日志。发生 API 请求或错误后，这里会显示可复制的诊断信息。" else "该分类暂无日志。") }
        items(shown.asReversed().take(100),key={it.id}) { entry -> LogEntryCard(entry) }
    }
}

@Composable
private fun LogEntryCard(entry: AppLogEntry) {
    val color=when(entry.level) { "ERROR"->MaterialTheme.colorScheme.error; "WARN"->MaterialTheme.colorScheme.tertiary; else->MaterialTheme.colorScheme.onSurfaceVariant }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text("${entry.level} · ${entry.category}",style=MaterialTheme.typography.labelMedium,color=color)
            Text(entry.at,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            // 性能明细用 " | " 分段，逐行显示便于阅读；复制时仍是一行。
            if(entry.category=="性能") entry.message.split(" | ").forEach { Text(it,style=MaterialTheme.typography.bodySmall) }
            else Text(entry.message,style=MaterialTheme.typography.bodySmall)
        }
    }
}
