package com.hubra.app

import android.app.Application
import android.content.Context
import com.hubra.app.data.*
import com.hubra.app.system.SystemCoordinator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class HubraApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val repository by lazy { StateRepository(this) }
    val secrets by lazy { SecretStore(this) }
    val preferences by lazy { PreferencesStore(this) }

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Glance 不提供 Compose UI LocalConfiguration；系统字体变化后重新计算 dp 行框。
        androidx.core.content.ContextCompat.registerReceiver(this, object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) {
                if (intent.action == android.content.Intent.ACTION_CONFIGURATION_CHANGED) SystemCoordinator(this@HubraApplication).refreshWidgets()
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_CONFIGURATION_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch {
            val coordinator=SystemCoordinator(this@HubraApplication)
            // Snapshot before refresh so writes during startup still reach the collector.
            var last=runCatching {
                val initial=repository.snapshot()
                coordinator.refresh()
                initial
            }.onFailure { recordReminderFailure("启动时重排",it) }.getOrNull()
            repository.state.debounce(350).collect { current ->
                val prev=last
                runCatching {
                    val maintenance=prev==null || prev.attachments!=current.attachments || prev.reports!=current.reports ||
                        prev.settings.photoCleanupEnabled!=current.settings.photoCleanupEnabled
                    val schedule=prev==null || prev.tasks!=current.tasks || prev.taskCompletions!=current.taskCompletions ||
                        prev.taskDeferrals!=current.taskDeferrals || prev.courses!=current.courses || prev.courseRules!=current.courseRules ||
                        prev.courseExceptions!=current.courseExceptions || prev.exams!=current.exams || prev.settings!=current.settings ||
                        prev.semesters!=current.semesters
                    if(schedule || maintenance) coordinator.refresh(force=false,maintenance=maintenance)
                    else if(prev.transactions!=current.transactions || prev.accounts!=current.accounts) coordinator.refreshWidgets()
                    last=current
                }.onFailure { recordReminderFailure("数据更新后重排",it) }
            }
        }
    }
    fun recordReminderFailure(stage:String,error:Throwable) { getSharedPreferences("hubra-reminders",Context.MODE_PRIVATE).edit().putString("lastError","$stage：${error.javaClass.simpleName}").apply() }
}
val Context.hubra: HubraApplication get() = applicationContext as HubraApplication
