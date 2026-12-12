package com.hubra.app.ai

import android.content.Context
import android.util.Base64
import com.hubra.app.hubra
import com.hubra.app.data.AppLogStore
import com.hubra.app.media.AttachmentManager
import com.hubra.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.concurrent.TimeUnit

/** usage / reasoningChars / timing 仅用于诊断，不参与业务逻辑。 */
data class ApiReply(val text: String, val toolArguments: String? = null, val usage: TokenUsage? = null, val reasoningChars: Int = 0, val timing: RequestTiming? = null)
data class ApiAttempt(val profile: ApiProfile, val model: String, val reply: ApiReply)

class ApiClient(private val context: Context) {
    private val baseHttpClient=sharedHttpClient
    private val logs = AppLogStore(context)
    private val schema = buildJsonObject {
        put("type","object"); putJsonObject("properties") {
            putJsonObject("reply") { put("type","string") }
            putJsonObject("actions") { put("type","array"); putJsonObject("items") {
                put("type","object"); putJsonObject("properties") {
                    putJsonObject("kind") { put("type","string"); put("enum",JsonArray(ApiProtocol.allowedKinds.sorted().map(::JsonPrimitive))) }
                    putJsonObject("targetId") { put("type","string") }; putJsonObject("expectedVersion") { put("type","integer") }
                    putJsonObject("args") { put("type","object");put("additionalProperties",true) }
                };put("required",JsonArray(listOf(JsonPrimitive("kind"),JsonPrimitive("args"))))
            } }
        };put("required",JsonArray(listOf(JsonPrimitive("reply"),JsonPrimitive("actions"))))
    }
    suspend fun request(profile: ApiProfile, system: String, user: String, attachmentId: String?=null, useTools: Boolean=false, jsonMode: Boolean=false, probeImage: Boolean=false, modelOverride: String?=null, sendReasoning: Boolean=true,
        trace: TurnTrace?=null, purpose: String="请求"): ApiReply = withContext(Dispatchers.IO) {
        val secret=context.hubra.secrets.get(profile.id) ?: error("请先在设置中填写 ${profile.name} 的 API Key")
        val effort=if(sendReasoning)ApiProtocol.reasoningEffort(profile.reasoningEffort) else null
        val reasoningLabel=if(sendReasoning) effort else "服务不支持，已去掉"
        val image = if(probeImage) "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl6WQAAAABJRU5ErkJggg==" else attachmentId?.let { id ->
            val a=context.hubra.repository.snapshot().attachments.firstOrNull { it.id==id } ?: error("图片不存在")
            Base64.encodeToString(AttachmentManager(context).file(a).readBytes(),Base64.NO_WRAP)
        }
        val payload=buildJsonObject {
            put("model",modelOverride ?: if(image!=null)profile.imageModel else profile.textModel);put("stream",profile.streaming)
            effort?.let { put("reasoning_effort",it) }
            put("messages",buildJsonArray {
                add(buildJsonObject { put("role","system");put("content",system) })
                add(buildJsonObject { put("role","user"); if(image==null)put("content",user) else put("content",buildJsonArray {
                    add(buildJsonObject { put("type","text");put("text",user) })
                    add(buildJsonObject { put("type","image_url");putJsonObject("image_url") { put("url","data:${if(probeImage)"image/png" else "image/jpeg"};base64,$image") } })
                }) })
            })
            if(useTools) { put("tools",buildJsonArray { add(buildJsonObject { put("type","function");putJsonObject("function") { put("name","hubra_actions");put("description","Return validated Hubra action requests. The app executes them and reports actual outcomes.");put("parameters",schema) } }) });putJsonObject("tool_choice") { put("type","function");putJsonObject("function") { put("name","hubra_actions") } } }
            else if(jsonMode)putJsonObject("response_format") { put("type","json_object") }
        }
        val timeout=ApiProtocol.effectiveTimeoutSeconds(profile.timeoutSeconds).toLong()
        val timer=ChatDiagnostics.TimingListener()
        val client=baseHttpClient.newBuilder().callTimeout(timeout,TimeUnit.SECONDS).connectTimeout(timeout,TimeUnit.SECONDS).readTimeout(timeout,TimeUnit.SECONDS).writeTimeout(timeout,TimeUnit.SECONDS).eventListener(timer).build()
        val payloadText=payload.toString()
        val request=Request.Builder().url(ApiProtocol.endpoint(profile.baseUrl)).header("Authorization","Bearer $secret").post(payloadText.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        val started=System.nanoTime()
        val requestModel=modelOverride ?: if(attachmentId != null || probeImage)profile.imageModel else profile.textModel
        logs.record("INFO","API","开始 $purpose ${profile.name} / $requestModel · 输入${payloadText.length}字符 · 思考=${reasoningLabel ?: "服务端默认"} · stream=${profile.streaming} tools=$useTools json=$jsonMode")
        try { CancellableHttp.read(client.newCall(request)) { response ->
            if(!response.isSuccessful) {
                val body=response.body?.string().orEmpty()
                if(effort!=null && ApiProtocol.rejectsReasoning(response.code,body)) throw ReasoningRejected(ApiProtocol.httpError(response.code,body))
                error(when(response.code){401,403->"API 密钥无效或无权限：${ApiProtocol.httpError(response.code,body).substringAfter("：","")}";429->"API 调用频率或额度受限，请稍后重试";else->ApiProtocol.httpError(response.code,body)})
            }
            val body=response.body ?: error("API 返回空响应")
            if(profile.streaming && response.header("Content-Type").orEmpty().contains("text/event-stream")) {
                val content=StringBuilder();val arguments=StringBuilder();var reasoning=0;var usage:TokenUsage?=null;var firstToken:Long?=null
                BoundedInputStream(body.byteStream(),4_000_000).reader(Charsets.UTF_8).buffered().use { reader ->
                    while(true) {
                        val line=reader.readLine() ?: break
                        if(!line.startsWith("data:"))continue
                        val data=line.substringAfter("data:").trim();if(data=="[DONE]")break
                        val chunk=runCatching { HubraJson.json.parseToJsonElement(data).jsonObject }.getOrNull() ?: continue
                        ChatDiagnostics.parseUsage(chunk)?.let { usage=it }
                        val delta=chunk["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject ?: continue
                        (delta["reasoning_content"] as? JsonPrimitive)?.contentOrNull?.let { reasoning+=it.length }
                        val text=(delta["content"] as? JsonPrimitive)?.contentOrNull
                        val args=delta["tool_calls"]?.jsonArray?.firstOrNull()?.jsonObject?.get("function")?.jsonObject?.get("arguments")?.jsonPrimitive?.contentOrNull
                        if(firstToken==null && (!text.isNullOrEmpty() || !args.isNullOrEmpty()))firstToken=(System.nanoTime()-started)/1_000_000
                        text?.let(content::append); args?.let(arguments::append)
                        require(content.length+arguments.length<1_000_000) { "AI 返回内容过长" }
                    }
                }
                ApiReply(content.toString(),arguments.toString().takeIf { it.isNotBlank() },usage,reasoning,RequestTiming(0,0,0,0,0,0,true,firstToken))
            } else {
                val raw=BoundedInputStream(body.byteStream(),4_000_000).reader(Charsets.UTF_8).use { it.readText() };require(raw.length<1_000_000) { "AI 返回内容过长" }
                val obj=HubraJson.json.parseToJsonElement(raw).jsonObject
                val message=obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject ?: error("API 返回格式不兼容")
                ApiReply(message["content"]?.jsonPrimitive?.contentOrNull.orEmpty(),message["tool_calls"]?.jsonArray?.firstOrNull()?.jsonObject?.get("function")?.jsonObject?.get("arguments")?.jsonPrimitive?.contentOrNull,
                    ChatDiagnostics.parseUsage(obj),(message["reasoning_content"] as? JsonPrimitive)?.contentOrNull?.length ?: 0)
            }
        }.let { reply ->
            val timing=timer.snapshot().copy(firstTokenMs=reply.timing?.firstTokenMs)
            trace?.attempt(profile.name,requestModel,timing,reply.usage,reply.reasoningChars,null,purpose,reasoningLabel)
            val u=reply.usage
            logs.record("INFO","API","完成 $purpose ${profile.name} / $requestModel · 共 ${timing.totalMs}ms = ${if(timing.reused)"连接复用" else "握手 ${timing.handshakeMs}ms"} + 等待服务端 ${timing.serverWaitMs}ms + 下载 ${timing.downloadMs}ms"+
                (timing.firstTokenMs?.let { " · 首字 ${it}ms" } ?: "")+
                " · 输出${reply.text.length + (reply.toolArguments?.length ?: 0)}字符"+
                (u?.let { " · tokens 输入 ${it.promptTokens ?: "?"} / 输出 ${it.completionTokens ?: "?"}${it.reasoningTokens?.let { r -> " / 思考 $r" } ?: ""}" } ?: " · 服务未返回 usage")+
                (if(reply.reasoningChars>0)" · 思考文字 ${reply.reasoningChars} 字" else ""))
            reply.copy(timing=timing)
        }
        } catch(e:ReasoningRejected) {
            trace?.attempt(profile.name,requestModel,timer.snapshot(),null,0,"不接受思考参数",purpose,reasoningLabel)
            logs.record("WARN","API","${profile.name} / $requestModel 不接受思考程度参数（${e.message}），已去掉该参数重试")
            return@withContext request(profile,system,user,attachmentId,useTools,jsonMode,probeImage,modelOverride,sendReasoning=false,trace=trace,purpose=purpose)
        } catch(e:kotlinx.coroutines.CancellationException) {
            throw e
        } catch(e:Exception) {
            val timing=timer.snapshot()
            trace?.attempt(profile.name,requestModel,timing,null,0,e.message ?: e.javaClass.simpleName,purpose,reasoningLabel)
            logs.record("WARN","API","失败 $purpose ${profile.name} / $requestModel · ${timing.totalMs}ms（${if(timing.reused)"连接复用" else "握手 ${timing.handshakeMs}ms"}，等待服务端 ${timing.serverWaitMs}ms）· ${e.message ?: e.javaClass.simpleName}")
            throw e
        }
    }

    /** 读取模型列表。key 为空时使用该配置已保存的密钥。 */
    suspend fun listModels(baseUrl: String, key: String, profileId: String?): List<String> = withContext(Dispatchers.IO) {
        val secret=key.trim().ifBlank { profileId?.let { context.hubra.secrets.get(it) }.orEmpty() }
        val client=baseHttpClient.newBuilder().callTimeout(20,TimeUnit.SECONDS).build()
        val started=System.nanoTime()
        runCatching { ModelCatalog.fetch(client,ApiProtocol.modelsEndpoint(baseUrl),secret) }
            .onSuccess { logs.record("INFO","API","获取模型列表 ${it.size} 个 · ${((System.nanoTime()-started)/1_000_000)}ms") }
            .onFailure { logs.record("WARN","API","获取模型列表失败：${it.message}") }
            .getOrThrow()
    }

    private class ReasoningRejected(message: String) : Exception(message)

    suspend fun requestWithFallback(profiles: List<ApiProfile>, preferredId: String, system: String, user: String,
        attachmentId: String? = null, useTools: Boolean = false, jsonMode: Boolean = false, probeImage: Boolean = false, trace: TurnTrace? = null): ApiAttempt {
        val image = attachmentId != null || probeImage
        val failures = mutableListOf<String>()
        val deadline=System.nanoTime()+90_000_000_000L
        for (profile in ApiProtocol.profileCandidates(profiles, preferredId)) {
            if (context.hubra.secrets.get(profile.id).isNullOrBlank()) {
                failures += "${profile.name}：未填写 API Key"
                continue
            }
            val models = ApiProtocol.modelCandidates(profile, image)
            if (models.isEmpty()) {
                failures += "${profile.name}：未填写${if (image) "图片" else "文本"}模型"
                continue
            }
            for (model in models) {
                try {
                    // 每次尝试的开始/完成/失败与耗时由 request() 记录，这里不重复写日志。
                    val remaining=(deadline-System.nanoTime())/1_000_000
                    if(remaining<=0) error("本轮请求超过 90 秒")
                    val reply=kotlinx.coroutines.withTimeoutOrNull(remaining) {
                        request(profile,system,user,attachmentId,useTools && profile.supportsTools,jsonMode && profile.supportsJson,probeImage,model,trace=trace)
                    } ?: error("本轮请求超过 90 秒")
                    return ApiAttempt(profile,model,reply)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) {
                    failures += "${profile.name} / $model：${e.message ?: "请求失败"}"
                    if(e.message?.startsWith("API 密钥无效")==true || System.nanoTime()>=deadline)break
                }
            }
        }
        val detail="所有 API 配置均失败：${failures.joinToString("；").take(900)}"
        logs.record("ERROR","API",detail)
        error(detail)
    }

    suspend fun probe(profile: ApiProfile): ApiProfile {
        request(profile.copy(streaming=false),"你是连接测试助手。只回答 OK。","连接测试",purpose="连接测试")
        val jsonOk=runCatching { val r=request(profile.copy(streaming=false),"只输出JSON对象。","输出 {\"ok\":true}",jsonMode=true,purpose="能力检测");ApiProtocol.parseEnvelope(r.text)["ok"]?.jsonPrimitive?.boolean==true }.getOrDefault(false)
        val toolsOk=runCatching { val r=request(profile.copy(streaming=false),"连接测试，不执行任何操作。","调用 hubra_actions，reply填写OK，actions为空数组。",useTools=true,purpose="能力检测");r.toolArguments?.let { ApiProtocol.parseActions(it,"probe").isEmpty() }==true }.getOrDefault(false)
        val imageOk=runCatching { val r=request(profile.copy(streaming=false),"请观察图片，描述主色。","只回答图片主要是什么颜色。",probeImage=true,purpose="能力检测");r.text.contains("白") || r.text.contains("white",true) }.getOrDefault(false)
        return profile.copy(supportsJson=jsonOk,supportsTools=toolsOk,supportsImages=imageOk,testedAt=Instant.now().toString())
    }

    companion object {
        private val sharedHttpClient=OkHttpClient.Builder().build()
    }
}
