package com.hubra.app

import com.hubra.app.ai.ChatDiagnostics
import com.hubra.app.ai.RequestTiming
import com.hubra.app.ai.TokenUsage
import com.hubra.app.ai.TurnTrace
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.util.concurrent.TimeUnit
import kotlin.test.*

class ChatDiagnosticsTest {
    /** 可控时钟：每次 advance 推进指定毫秒。 */
    private class Clock { var ms = 0L; fun advance(v: Long) { ms += v } }

    @Test fun usageParsesDeepSeekAndOpenAiReasoningAndCacheFields() {
        val deepseek = Json.parseToJsonElement("""{"usage":{"prompt_tokens":5200,"completion_tokens":900,"prompt_cache_hit_tokens":4800,"completion_tokens_details":{"reasoning_tokens":760}}}""").jsonObject
        assertEquals(TokenUsage(5200, 900, 760, 4800), ChatDiagnostics.parseUsage(deepseek))
        val openai = Json.parseToJsonElement("""{"usage":{"prompt_tokens":100,"completion_tokens":20,"prompt_tokens_details":{"cached_tokens":64}}}""").jsonObject
        assertEquals(TokenUsage(100, 20, null, 64), ChatDiagnostics.parseUsage(openai))
        assertNull(ChatDiagnostics.parseUsage(Json.parseToJsonElement("""{"choices":[]}""").jsonObject))
    }

    @Test fun reasoningTokensDominateDiagnosis() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(40); t.stage("准备上下文")
        c.advance(14_000)
        t.attempt("p", "deepseek-flash", RequestTiming(0, 0, 0, 13_900, 20, 14_000, reused = true), TokenUsage(3000, 1200, 1100, 0), reasoningChars = 0, error = null)
        t.stage("API 请求")
        c.advance(30); t.stage("执行操作")
        val d = t.diagnose()
        assertTrue("思考" in d, d)
        assertTrue("1100" in d, d)
    }

    @Test fun reasoningContentWithoutTokenCountStillCounts() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(9_000)
        t.attempt("p", "m", RequestTiming(0, 0, 0, 8_900, 50, 9_000, true), TokenUsage(800, 120, null, null), reasoningChars = 2400, error = null)
        t.stage("API 请求")
        assertTrue("思考" in t.diagnose())
    }

    @Test fun failedFallbackAttemptsAreBlamedWhenTheyCostMostTime() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(30_000)
        t.attempt("a", "slow", RequestTiming(0, 0, 0, 0, 0, 30_000, true), null, 0, error = "超时")
        c.advance(4_000)
        t.attempt("b", "fast", RequestTiming(0, 0, 0, 3_900, 10, 4_000, true), TokenUsage(500, 80, 0, 0), 0, null)
        t.stage("API 请求")
        val d = t.diagnose()
        assertTrue("失败" in d && "30.0" in d, d)
        val summary = t.summary()
        assertTrue("slow" in summary && "超时" in summary && "fast" in summary, summary)
    }

    @Test fun allAttemptsFailingIsAttributedToApiAndToTheStuckPhase() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(10); t.stage("准备上下文")
        c.advance(60_000)
        t.attempt("diag", "m", RequestTiming(0, connectMs = 59_900, tlsMs = 0, serverWaitMs = 0, downloadMs = 0, totalMs = 60_000, reused = false), null, 0, error = "timeout")
        t.finish()
        val s = t.summary()
        assertTrue("最慢：API 请求 60.0s" in s, s)
        assertTrue("卡在建立连接" in s, s)
        assertTrue("建立连接" in t.diagnose(), t.diagnose())
    }

    @Test fun failedAttemptWaitingOnServerSaysSo() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(30_000)
        t.attempt("p", "m", RequestTiming(0, 0, 0, serverWaitMs = 29_800, downloadMs = 0, totalMs = 30_000, reused = true), null, 0, error = "timeout")
        t.finish()
        assertTrue("卡在等待服务端" in t.summary(), t.summary())
    }

    @Test fun slowHandshakePointsAtNetworkOrProxy() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(6_000)
        t.attempt("p", "m", RequestTiming(dnsMs = 900, connectMs = 1_600, tlsMs = 1_400, serverWaitMs = 2_000, downloadMs = 10, totalMs = 6_000, reused = false), TokenUsage(400, 50, 0, 0), 0, null)
        t.stage("API 请求")
        assertTrue("网络" in t.diagnose(), t.diagnose())
    }

    @Test fun largePromptIsCalledOutWhenServerWaitDominates() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(10_000)
        t.attempt("p", "m", RequestTiming(0, 0, 0, 9_900, 10, 10_000, true), TokenUsage(18_000, 60, 0, 0), 0, null)
        t.stage("API 请求")
        assertTrue("输入" in t.diagnose(), t.diagnose())
    }

    @Test fun summaryNamesTheSlowestStage() {
        val c = Clock(); val t = TurnTrace { c.ms }
        c.advance(20); t.stage("准备上下文")
        c.advance(5_000); t.stage("API 请求")
        c.advance(1_200); t.stage("执行操作")
        val s = t.summary()
        assertTrue(s.startsWith("本轮共 6.2s"), s)
        assertTrue("最慢：API 请求 5.0s" in s, s)
    }

    @Test fun timingListenerMeasuresServerDelayAndConnectionReuse() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("{}").setHeadersDelay(600, TimeUnit.MILLISECONDS))
            server.enqueue(MockResponse().setBody("{}"))
            val client = OkHttpClient()
            fun call(): RequestTiming {
                val listener = ChatDiagnostics.TimingListener()
                client.newBuilder().eventListener(listener).build().newCall(Request.Builder().url(server.url("/v1/chat/completions")).build()).execute().use { it.body?.string() }
                return listener.snapshot()
            }
            val first = call()
            assertFalse(first.reused)
            assertTrue(first.serverWaitMs >= 550, "serverWait=${first.serverWaitMs}")
            val second = call()
            assertTrue(second.reused, "second call should reuse the pooled connection")
            assertEquals(0, second.connectMs)
        }
    }
}
