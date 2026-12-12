package com.hubra.app.system

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hubra.core.*
import java.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.MutableStateFlow

/** Store only day, amount, source label and opaque ID in a local confirmation queue. */
object PaymentInbox {
    val sources=mapOf("com.tencent.mm" to "微信支付","com.eg.android.AlipayGphone" to "支付宝")
    val revision=MutableStateFlow(0L)
    private fun prefs(context:Context)=context.getSharedPreferences("payment-drafts",Context.MODE_PRIVATE)
    fun enabled(context:Context,source:String)=prefs(context).getBoolean(source,false)
    fun enable(context:Context,source:String,on:Boolean){
        prefs(context).edit().putBoolean(source,on).apply()
        revision.value++
    }
    @Synchronized fun read(context:Context):List<PaymentDraft> = runCatching {
        HubraJson.json.decodeFromString<List<PaymentDraft>>(prefs(context).getString("drafts","[]") ?: "[]")
    }.getOrDefault(emptyList())
    @Synchronized fun change(context:Context,add:PaymentDraft?=null,remove:String?=null) {
        val drafts=(listOfNotNull(add)+read(context)).filterNot { it.id==remove }.distinctBy { it.id }.take(100)
        prefs(context).edit().putString("drafts",HubraJson.json.encodeToString(drafts)).apply()
        revision.value++
    }
}

class PaymentListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn:StatusBarNotification) {
        val source=PaymentInbox.sources[sbn.packageName] ?: return
        if(!PaymentInbox.enabled(this,sbn.packageName))return
        val notification=sbn.notification
        if(notification.flags and Notification.FLAG_GROUP_SUMMARY != 0)return
        val title=notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if(sbn.packageName=="com.tencent.mm" && title !in setOf("微信支付","微信收付款"))return
        val content=notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: notification.extras.getCharSequence(Notification.EXTRA_TEXT) ?: return
        val day=Instant.ofEpochMilli(sbn.postTime).atZone(CoreFunctions.zone).toLocalDate()
        val draft=PaymentDrafts.payment("$title $content",source,day,"${sbn.key}|${sbn.postTime}") ?: return
        PaymentInbox.change(this,add=draft)
    }
}
