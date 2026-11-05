package com.hubra.app

import com.hubra.app.ai.ApiProtocol
import com.hubra.core.ApiProfile
import com.hubra.core.HubraJson
import kotlin.test.*
import kotlinx.serialization.json.*

class ApiProtocolTest {
    @Test fun malformedEnvelopeExplainsTheFieldInsteadOfLeakingJsonArrayException() {
        val failure=assertFails { ApiProtocol.parseActions("""{"reply":["已保存"],"actions":[]}""","request") }
        assertEquals("AI 回复说明应为文字",failure.message)
        assertFails { ApiProtocol.parseActions("""{"actions":["meal.create"]}""","request") }
    }
    @Test fun screenshotCourseImportCannotSmuggleCancellations() {
        val args=buildJsonObject { put("courses",JsonArray(emptyList()));put("rules",JsonArray(emptyList()));put("exceptions",buildJsonArray { add(buildJsonObject { put("cancelled",true) }) }) }
        assertFalse("exceptions" in ApiProtocol.argumentsInMode("course","course.import",args))
        assertTrue("exceptions" in ApiProtocol.argumentsInMode("chat","course.import",args))
    }
    @Test fun invalidVersionCannotSilentlyBecomeAnUnversionedUpdate() {
        for(version in listOf("1.5","\"2\"","true","0","-1"))assertFails {
            ApiProtocol.parseActions("""{"actions":[{"kind":"task.update","targetId":"t","expectedVersion":$version,"args":{}}]}""","request")
        }
        assertEquals(2L,ApiProtocol.parseActions("""{"actions":[{"kind":"task.update","expectedVersion":2,"args":{}}]}""","request").single().expectedVersion)
    }
    @Test fun screenshotModesCannotDeleteOrChangeExistingRecords() {
        for(mode in listOf("course","meal"))for(kind in listOf("transaction.create","course.delete","courseRule.delete","course.exception","course.calendar.adjust","course.day.copy","meal.delete","meal.update","task.complete","settings.update"))
            assertFalse(ApiProtocol.permitsInMode(mode,kind),"$mode must reject $kind")
        assertTrue(ApiProtocol.permitsInMode("course","course.import"))
        assertTrue(ApiProtocol.permitsInMode("meal","meal.create"))
        assertTrue(ApiProtocol.permitsInMode("chat","meal.update"))
    }
    @Test fun normalizesCompatibleEndpoints() {
        assertEquals("https://api.example.com/v1/chat/completions", ApiProtocol.endpoint("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/chat/completions", ApiProtocol.endpoint("https://api.example.com/v1/chat/completions"))
    }

    @Test fun candidateProfilesPutTheSelectedProfileFirstAndSkipDuplicates() {
        val profiles = listOf(
            ApiProfile("first", "First", "https://first.example/v1", "one", "one"),
            ApiProfile("second", "Second", "https://second.example/v1", "two", "two"),
            ApiProfile("third", "Third", "https://third.example/v1", "three", "three")
        )
        assertEquals(listOf("second", "first", "third"), ApiProtocol.profileCandidates(profiles, "second").map { it.id })
        assertEquals(listOf("first", "second", "third"), ApiProtocol.profileCandidates(profiles, "missing").map { it.id })
    }

    @Test fun modelCandidatesKeepPrimaryFirstAndRemoveDuplicates() {
        val profile = ApiProfile("p", "服务", "https://example.com/v1", "primary", "image", textModels = listOf("backup", "primary", ""), imageModels = listOf("vision-backup", "image"))
        assertEquals(listOf("primary", "backup"), ApiProtocol.modelCandidates(profile, image = false))
        assertEquals(listOf("image", "vision-backup"), ApiProtocol.modelCandidates(profile, image = true))
        assertEquals(listOf("a", "b", "c"), ApiProtocol.parseModels("a, b\nc；a"))
    }

    @Test fun httpErrorKeepsProviderMessageForDiagnosis() {
        assertEquals("API 请求失败（HTTP 400）：模型不存在", ApiProtocol.httpError(400, "{\"error\":{\"message\":\"模型不存在\"}}"))
        assertEquals("API 请求失败（HTTP 502）", ApiProtocol.httpError(502, ""))
    }

    @Test fun requestTimeoutIsAppliedToConnectionReadAndCallTimeouts() {
        assertEquals(60, ApiProtocol.effectiveTimeoutSeconds(60))
        assertEquals(10, ApiProtocol.effectiveTimeoutSeconds(1))
        assertEquals(180, ApiProtocol.effectiveTimeoutSeconds(300))
    }
    @Test fun editingProfileMetadataPreservesSuccessfulCapabilityDetection() {
        val profile = ApiProfile("p", "服务", "https://example.com/v1", "text", "image", supportsImages = true, supportsTools = true, supportsJson = true, testedAt = "2026-10-23T00:00:00Z")
        assertEquals(profile, ApiProtocol.capabilitiesFor(profile, profile.baseUrl, profile.textModel, profile.imageModel, keyChanged = false))
        assertNull(ApiProtocol.capabilitiesFor(profile, profile.baseUrl, profile.textModel, profile.imageModel, keyChanged = true))
        assertNull(ApiProtocol.capabilitiesFor(profile, "https://other.example/v1", profile.textModel, profile.imageModel, keyChanged = false))
        assertNull(ApiProtocol.capabilitiesFor(profile, profile.baseUrl, "new-text", profile.imageModel, keyChanged = false))
    }
    @Test fun reasoningEffortOnlySendsKnownLevels() {
        assertEquals("none",ApiProtocol.reasoningEffort("none"))
        assertEquals("low",ApiProtocol.reasoningEffort(" LOW "))
        assertEquals("high",ApiProtocol.reasoningEffort("high"))
        assertNull(ApiProtocol.reasoningEffort(""))
        assertNull(ApiProtocol.reasoningEffort("turbo"))
    }
    @Test fun oldProfilesWithoutReasoningEffortKeepServerDefault() {
        val old=HubraJson.json.decodeFromString<ApiProfile>("""{"id":"p","name":"旧","baseUrl":"https://api.example.com/v1"}""")
        assertEquals("",old.reasoningEffort)
    }
    @Test fun reasoningRejectionIsRecognisedForRetry() {
        assertTrue(ApiProtocol.rejectsReasoning(400,"""{"error":{"message":"Unrecognized request argument supplied: reasoning_effort"}}"""))
        assertFalse(ApiProtocol.rejectsReasoning(400,"""{"error":{"message":"model not found"}}"""))
        assertFalse(ApiProtocol.rejectsReasoning(500,"reasoning_effort"))
    }
    @Test fun modelsEndpointDerivesFromBaseUrl() {
        assertEquals("https://api.example.com/v1/models",ApiProtocol.modelsEndpoint("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/models",ApiProtocol.modelsEndpoint("https://api.example.com/v1/chat/completions"))
        assertFails { ApiProtocol.modelsEndpoint("http://api.example.com/v1") }
    }
    @Test fun modelIdsAreParsedSortedAndDeduplicated() {
        assertEquals(listOf("deepseek-flash","deepseek-v4-pro"),ApiProtocol.parseModelIds("""{"object":"list","data":[{"id":"deepseek-v4-pro"},{"id":"deepseek-flash"},{"id":"deepseek-flash"}]}"""))
        assertEquals("模型列表为空",assertFails { ApiProtocol.parseModelIds("""{"data":[]}""") }.message)
        assertEquals("模型列表格式无法识别",assertFails { ApiProtocol.parseModelIds("<html>") }.message)
    }
    @Test fun modelCatalogFetchesWithBearerKey() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"data":[{"id":"m2"},{"id":"m1"}]}"""))
            val ids=com.hubra.app.ai.ModelCatalog.fetch(okhttp3.OkHttpClient(),server.url("/v1/models").toString(),"test-key")
            assertEquals(listOf("m1","m2"),ids)
            val recorded=server.takeRequest()
            assertEquals("GET",recorded.method)
            assertEquals("Bearer test-key",recorded.getHeader("Authorization"))
        }
    }
    @Test fun modelCatalogReportsHttpFailure() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(401).setBody("""{"error":{"message":"bad key"}}"""))
            val failure=assertFails { com.hubra.app.ai.ModelCatalog.fetch(okhttp3.OkHttpClient(),server.url("/v1/models").toString(),"k") }
            assertTrue(failure.message.orEmpty().contains("401"))
        }
    }
    @Test fun rejectsAnActionOutsideTheAllowList() {
        assertFails { ApiProtocol.parseActions("""{"actions":[{"kind":"execute_sql","args":{"sql":"delete from records"}}]}""", "request") }
    }
}

