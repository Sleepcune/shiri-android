package com.hubra.app.ai

import kotlinx.serialization.json.*
import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Protocol
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.Locale

/**
 * 单次 HTTP 请求的分段耗时（毫秒）。
 * - 非流式：服务端要生成完整回复才返回响应头，所以 serverWaitMs ≈ 模型推理时间，downloadMs 很小。
 * - 流式：serverWaitMs ≈ 首包时间，downloadMs ≈ 边生成边传输的时间；firstTokenMs 为首个内容增量到达时间。
 */
data class RequestTiming(val dnsMs: Long, val connectMs: Long, val tlsMs: Long, val serverWaitMs: Long, val downloadMs: Long, val totalMs: Long,
    val reused: Boolean, val firstTokenMs: Long? = null) {
    val handshakeMs: Long get() = dnsMs + connectMs + tlsMs
}

/** OpenAI 兼容 usage；reasoningTokens/cachedTokens 不同服务字段不同，缺失为 null。 */
data class TokenUsage(val promptTokens: Int?, val completionTokens: Int?, val reasoningTokens: Int?, val cachedTokens: Int?)

object ChatDiagnostics {
    fun parseUsage(response: JsonObject): TokenUsage? {
        val u = response["usage"] as? JsonObject ?: return null
        fun JsonObject.int(vararg path: String): Int? {
            var cur: JsonElement = this
            for (p in path) cur = (cur as? JsonObject)?.get(p) ?: return null
            return (cur as? JsonPrimitive)?.intOrNull
        }
        return TokenUsage(
            u.int("prompt_tokens"), u.int("completion_tokens"),
            u.int("completion_tokens_details", "reasoning_tokens") ?: u.int("reasoning_tokens"),
            u.int("prompt_cache_hit_tokens") ?: u.int("prompt_tokens_details", "cached_tokens"),
        )
    }

    /** 每个请求新建一个；通过 OkHttp 事件记录 DNS、TCP、TLS、等待服务端、下载各段时间。 */
    class TimingListener(private val now: () -> Long = System::nanoTime) : EventListener() {
        @Volatile private var start = 0L; @Volatile private var dnsStart = 0L; @Volatile private var dnsEnd = 0L
        @Volatile private var connectStart = 0L; @Volatile private var connectEnd = 0L; @Volatile private var tlsStart = 0L; @Volatile private var tlsEnd = 0L
        @Volatile private var sent = 0L; @Volatile private var headers = 0L; @Volatile private var end = 0L
        override fun callStart(call: Call) { start = now() }
        override fun dnsStart(call: Call, domainName: String) { dnsStart = now() }
        override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) { dnsEnd = now() }
        override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) { connectStart = now() }
        override fun secureConnectStart(call: Call) { tlsStart = now() }
        override fun secureConnectEnd(call: Call, handshake: Handshake?) { tlsEnd = now() }
        override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) { connectEnd = now() }
        override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) { connectEnd = now() }
        override fun requestHeadersEnd(call: Call, request: okhttp3.Request) { sent = now() }
        override fun requestBodyEnd(call: Call, byteCount: Long) { sent = now() }
        override fun responseHeadersStart(call: Call) { headers = now() }
        override fun responseBodyEnd(call: Call, byteCount: Long) { end = now() }
        override fun callEnd(call: Call) { if (end == 0L) end = now() }
        override fun callFailed(call: Call, ioe: IOException) { if (end == 0L) end = now() }
        private fun ms(a: Long, b: Long) = if (a == 0L || b == 0L || b < a) 0L else (b - a) / 1_000_000

        fun snapshot(): RequestTiming {
            val finish = if (end != 0L) end else now()
            // 未完成的阶段（超时/取消时）计到 finish，才能看出“卡在哪一步”。TCP 段不含 TLS。
            fun open(startAt: Long, endAt: Long) = if (startAt != 0L && endAt == 0L) finish else endAt
            val tcpEnd = if (tlsStart != 0L) tlsStart else open(connectStart, connectEnd)
            return RequestTiming(ms(dnsStart, open(dnsStart, dnsEnd)), ms(connectStart, tcpEnd), ms(tlsStart, open(tlsStart, tlsEnd)),
                ms(sent, open(sent, headers)), ms(headers, finish), ms(start, finish), reused = connectStart == 0L)
        }
    }

    internal fun sec(ms: Long): String = String.format(Locale.ROOT, "%.1fs", ms / 1000.0)
}

/**
 * 一轮对话的分段计时。stage(name) 记录“距上一个标记”的耗时；attempt(...) 记录每次 API 请求（含失败与格式修复）。
 * summary() 与 diagnose() 输出给运行日志“性能”分类。
 */
class TurnTrace(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    data class Attempt(val profile: String, val model: String, val timing: RequestTiming, val usage: TokenUsage?, val reasoningChars: Int,
        val error: String?, val purpose: String, val reasoningSetting: String?)
    private val begin = clock()
    private var last = begin
    private var lastAttemptAt = 0L
    private val stages = mutableListOf<Pair<String, Long>>()
    private val attempts = mutableListOf<Attempt>()
    val hasAttempts: Boolean @Synchronized get() = attempts.isNotEmpty()

    @Synchronized fun stage(name: String) { val t = clock(); stages += name to (t - last); last = t }
    /** 收尾：若请求失败而没走到“API 请求”标记，把到最后一次尝试为止的时间记为 API 请求；其余不足 50ms 忽略，否则记为“其他”。 */
    @Synchronized fun finish() {
        if (lastAttemptAt > last) { stages += "API 请求" to (lastAttemptAt - last); last = lastAttemptAt }
        if (clock() - last >= 50) stage("其他")
    }
    @Synchronized fun attempt(profile: String, model: String, timing: RequestTiming, usage: TokenUsage?, reasoningChars: Int, error: String?,
        purpose: String = "请求", reasoningSetting: String? = null) { attempts += Attempt(profile, model, timing, usage, reasoningChars, error, purpose, reasoningSetting); lastAttemptAt = clock() }

    /** 失败请求卡在哪个阶段（按耗时最长的阶段判断）。 */
    private fun stuckAt(t: RequestTiming): String = listOf("DNS 解析" to t.dnsMs, "建立连接" to t.connectMs, "TLS 握手" to t.tlsMs, "等待服务端" to t.serverWaitMs, "下载" to t.downloadMs)
        .maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first ?: "发送前"

    private val total: Long get() = last - begin

    @Synchronized fun summary(): String {
        val s = ChatDiagnostics::sec
        val head = buildString {
            append("本轮共 ${s(total)}")
            if (stages.isNotEmpty()) append(" · ").append(stages.joinToString(" / ") { "${it.first} ${s(it.second)}" })
            stages.maxByOrNull { it.second }?.let { append(" · 最慢：${it.first} ${s(it.second)}") }
        }
        val lines = attempts.mapIndexed { i, a ->
            val t = a.timing
            val base = "#${i + 1} ${a.purpose} ${a.profile}/${a.model}"
            if (a.error != null) "$base 失败（${a.error.take(80)}）${s(t.totalMs)}，卡在${stuckAt(t)} ${s(maxOf(t.dnsMs, t.connectMs, t.tlsMs, t.serverWaitMs, t.downloadMs))}"
            else buildString {
                append("$base ${s(t.totalMs)} = ")
                append(if (t.reused) "连接复用" else "握手 ${s(t.handshakeMs)}（DNS ${t.dnsMs}/TCP ${t.connectMs}/TLS ${t.tlsMs}ms）")
                append(" · 等待服务端 ${s(t.serverWaitMs)} · 下载 ${s(t.downloadMs)}")
                t.firstTokenMs?.let { append(" · 首字 ${s(it)}") }
                a.usage?.let { u -> append(" · 输入 ${u.promptTokens ?: "?"}/输出 ${u.completionTokens ?: "?"} tokens"); u.reasoningTokens?.let { append("（思考 $it）") }; u.cachedTokens?.let { append("，缓存命中 $it") } }
                if (a.reasoningChars > 0) append(" · 思考文字 ${a.reasoningChars} 字")
                append(" · 思考程度=${a.reasoningSetting ?: "服务端默认"}")
            }
        }
        return (listOf(head) + lines).joinToString(" | ")
    }

    @Synchronized fun diagnose(): String {
        val s = ChatDiagnostics::sec
        val ok = attempts.filter { it.error == null }
        val failed = attempts.filter { it.error != null }
        val reasoningTokens = ok.sumOf { it.usage?.reasoningTokens ?: 0 }
        val reasoningChars = ok.sumOf { it.reasoningChars }
        if (reasoningTokens >= 200 || reasoningChars >= 400) {
            val setting = ok.lastOrNull()?.reasoningSetting
            val amount = if (reasoningTokens > 0) "$reasoningTokens tokens" else "约 $reasoningChars 字"
            val advice = when (setting) {
                null, "" -> "当前思考程度为“跟随服务端默认”（DeepSeek 默认深度思考），请在 API 配置改为“关闭思考”。"
                "none" -> "已设为“关闭思考”但模型仍在思考：该服务或代理没有转发 reasoning_effort，可换不带思考的模型名或联系服务方。"
                else -> "当前思考程度为“$setting”，改为“关闭思考”会更快。"
            }
            return "主要耗时是模型深度思考：本轮思考 $amount。$advice"
        }
        val wasted = failed.sumOf { it.timing.totalMs }
        if (failed.isNotEmpty() && wasted >= 3_000 && wasted * 10 >= total * 3) {
            val phases = failed.map { stuckAt(it.timing) }.toSet()
            val hint = when {
                phases.all { it == "DNS 解析" || it == "建立连接" || it == "TLS 握手" } -> "都卡在${phases.joinToString("/")}：连不上服务器，多为 Base URL、网络或代理（VPN 分流）问题，与模型无关。"
                phases.all { it == "等待服务端" } -> "已连上服务器，但服务端迟迟不返回：服务过载或模型太慢，可换模型或调小超时。"
                else -> "把可用的配置/模型排在前面，或调小超时。"
            }
            return "前 ${failed.size} 次尝试失败，浪费 ${s(wasted)}（${failed.joinToString("；") { "${it.model}：${it.error?.take(40)}" }}），$hint"
        }
        ok.firstOrNull { it.purpose != "请求" }?.let { return "首次返回格式不合格，额外的格式修复请求耗时 ${s(it.timing.totalMs)}。" }
        ok.maxByOrNull { it.timing.handshakeMs }?.takeIf { it.timing.handshakeMs >= 1_500 }?.let {
            val t = it.timing
            return "建立网络连接耗时 ${s(t.handshakeMs)}（DNS ${t.dnsMs} / TCP ${t.connectMs} / TLS ${t.tlsMs}ms），多为网络或代理（VPN 分流）导致，与模型无关。"
        }
        val main = ok.maxByOrNull { it.timing.totalMs }
        if (main != null) {
            val t = main.timing; val u = main.usage
            if ((u?.promptTokens ?: 0) >= 8_000 && t.serverWaitMs * 10 >= t.totalMs * 6)
                return "输入较大：本次发送约 ${u?.promptTokens} tokens 上下文，服务端处理 ${s(t.serverWaitMs)}。可在设置里调小“AI 上下文消息数”。"
            if ((u?.completionTokens ?: 0) >= 1_500)
                return "模型输出较长（${u?.completionTokens} tokens），生成耗时 ${s(t.serverWaitMs + t.downloadMs)}。"
            val apiMs = ok.sumOf { it.timing.totalMs }
            if (apiMs * 10 >= total * 7)
                return "主要是服务端响应慢：等待 ${s(t.serverWaitMs)}（输入 ${u?.promptTokens ?: "?"} / 输出 ${u?.completionTokens ?: "?"} tokens，未检测到思考）。可换更快的模型或服务。"
        }
        val slowest = stages.filter { it.first != "API 请求" && it.first != "格式修复" }.maxByOrNull { it.second }
        return if (slowest != null && slowest.second >= 1_000) "主要耗时在本地“${slowest.first}” ${s(slowest.second)}。" else "本轮耗时 ${s(total)}，没有明显异常环节。"
    }
}
