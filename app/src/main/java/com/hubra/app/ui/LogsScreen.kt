package com.hubra.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hubra.app.data.AppLogEntry
import com.hubra.app.data.AppLogStore

@Composable
fun LogsScreen() {
    val context=LocalContext.current
    val store=remember(context){AppLogStore(context)}
    var entries by remember { mutableStateOf(emptyList<AppLogEntry>()) }
    var feedback by remember { mutableStateOf("") }
    fun refresh() { entries=runCatching { store.entries() }.getOrDefault(emptyList());feedback="日志已刷新" }
    LaunchedEffect(store) { entries=runCatching { store.entries() }.getOrDefault(emptyList()) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=16.dp)) {
        item {
            Text("运行日志",style=MaterialTheme.typography.headlineMedium)
            Text("记录 API 尝试、切换、失败原因和关键运行异常。不会记录请求正文或 API Key。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            ActionRow(
                "刷新" to ::refresh,
                "复制日志" to { copyText(context,"素日运行日志",AppLogStore.formatForCopy(entries));feedback="日志已复制" }
            )
            TextButton(onClick={store.clear();entries=emptyList();feedback="日志已清除"},enabled=entries.isNotEmpty()) { Text("清除日志",color=MaterialTheme.colorScheme.error) }
            if(feedback.isNotBlank())Text(feedback,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if(entries.isEmpty())item { Empty("暂无日志。发生 API 请求或错误后，这里会显示可复制的诊断信息。") }
        items(entries.asReversed().take(100),key={it.id}) { entry -> LogEntryCard(entry) }
    }
}

@Composable
private fun LogEntryCard(entry: AppLogEntry) {
    val color=when(entry.level) { "ERROR"->MaterialTheme.colorScheme.error; "WARN"->MaterialTheme.colorScheme.tertiary; else->MaterialTheme.colorScheme.onSurfaceVariant }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text("${entry.level} · ${entry.category}",style=MaterialTheme.typography.labelMedium,color=color)
            Text(entry.at,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(entry.message,style=MaterialTheme.typography.bodySmall)
        }
    }
}