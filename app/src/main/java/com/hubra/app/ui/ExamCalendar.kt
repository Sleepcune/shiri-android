package com.hubra.app.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.hubra.core.*
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Deliberately one way and user initiated. Never match an unrelated event by name or time.
internal fun Exam.calendarMarker(packageName: String): String {
    val key = UUID.nameUUIDFromBytes("$packageName|$semesterId|$id".toByteArray())
    return "[素日考试 $key]"
}

private fun writableCalendars(context: Context): List<Pair<String,String>> {
    val columns = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME)
    val filter = "${Calendars.VISIBLE}=1 AND ${Calendars.CALENDAR_ACCESS_LEVEL}>=?"
    val access = arrayOf(Calendars.CAL_ACCESS_EDITOR.toString())
    return context.contentResolver.query(Calendars.CONTENT_URI, columns, filter, access, null)?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0).toString()
                add(id to "${cursor.getString(1)} (#$id)")
            }
        }
    }.orEmpty()
}

private fun syncExam(context: Context, exam: Exam, calendar: Long): String {
    val marker = exam.calendarMarker(context.packageName)
    val resolver = context.contentResolver
    val filter = "${Events.CALENDAR_ID}=? AND ${Events.DELETED}=0 AND ${Events.DESCRIPTION} LIKE ?"
    val args = arrayOf(calendar.toString(), "%$marker")
    val rows = resolver.query(Events.CONTENT_URI, arrayOf(Events._ID, Events.DESCRIPTION),
        filter, args, null) ?: error("无法确认原日程，未写入日历")
    val existing = rows.use { cursor ->
        require(cursor.count <= 1) { "日历里有多个关联副本，请先核对" }
        if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getString(1) else null
    }
    val zone = CoreFunctions.zone
    val values = ContentValues().apply {
        put(Events.TITLE, exam.name.removeSuffix("考试") + "考试")
        put(Events.DTSTART, exam.startAt(zone).toEpochMilli())
        put(Events.DTEND, exam.endAt(zone).toEpochMilli())
        put(Events.EVENT_TIMEZONE, zone.id)
        put(Events.EVENT_LOCATION, exam.room)
        put(Events.DESCRIPTION, exam.details() + "\n" + marker)
    }
    if (existing == null) {
        values.put(Events.CALENDAR_ID, calendar)
        checkNotNull(resolver.insert(Events.CONTENT_URI, values)) { "日历写入失败" }
        return "已同步新考试到所选日历"
    }
    val guard = "${Events._ID}=? AND ${Events.CALENDAR_ID}=? AND ${Events.DESCRIPTION}=? AND ${Events.DELETED}=0"
    val match = arrayOf(existing.first.toString(), calendar.toString(), existing.second)
    check(resolver.update(Events.CONTENT_URI, values, guard, match) == 1) { "日程已变化，请重新同步" }
    return "已更新所选日历里的关联考试"
}

@Composable
internal fun ExamCalendarButton(exam: Exam, run: Run) {
    val context = LocalContext.current
    var dialog by remember(exam.id) { mutableStateOf(false) }
    var calendars by remember(exam.id) { mutableStateOf(emptyList<Pair<String,String>>()) }
    var chosen by remember(exam.id) { mutableStateOf("") }
    val permissions = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    fun loadCalendars() = run {
        val options = withContext(Dispatchers.IO) { writableCalendars(context) }
        check(options.isNotEmpty()) { "没有可编辑的日历，可改用单次添加" }
        calendars = options
        chosen = ""
        dialog = true
        "请选择要同步到的日历"
    }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        if (permissions.all { result[it] == true }) loadCalendars()
        else run { "未授权，仍可单次添加到日历" }
    }
    TextButton(onClick = { dialog = true }) { Text("同步至系统日历") }
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("同步 ${exam.name}") },
        text = {
            androidx.compose.foundation.layout.Column {
                Text("需读写日历权限。仅在点击同步时，将本场的时间、考场、座位和要求写入所选日历。云日历可能同步到其他设备。")
                Text("同一日历内再次同步会更新带标记的日程。请保留末尾标记。单次添加的副本不会合并，删除考试后需自行清理日历。")
                if (calendars.isNotEmpty()) Choice("目标日历", chosen, calendars, { chosen = it })
            }
        },
        confirmButton = {
            if (calendars.isEmpty()) TextButton(onClick = {
                dialog = false
                if (permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) loadCalendars()
                else launcher.launch(permissions)
            }) { Text("选择日历") }
            else TextButton(enabled = chosen.isNotEmpty(), onClick = {
                dialog = false
                val calendar = chosen.toLong()
                calendars = emptyList()
                run { withContext(Dispatchers.IO) { syncExam(context, exam, calendar) } }
            }) { Text("确认同步") }
        },
        dismissButton = { TextButton(onClick = { dialog = false }) { Text("取消") } }
    )
}
