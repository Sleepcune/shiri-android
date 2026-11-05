package com.hubra.app.ai

import okhttp3.OkHttpClient
import okhttp3.Request

/** 从 OpenAI 兼容服务读取可用模型（GET {base}/models），只返回模型 ID，不记录密钥或响应正文。 */
object ModelCatalog {
    fun fetch(client: OkHttpClient, modelsUrl: String, key: String): List<String> {
        require(key.isNotBlank()) { "请先填写 API Key" }
        val request = Request.Builder().url(modelsUrl).header("Authorization", "Bearer $key").get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error(ApiProtocol.httpError(response.code, body))
            return ApiProtocol.parseModelIds(body)
        }
    }
}
