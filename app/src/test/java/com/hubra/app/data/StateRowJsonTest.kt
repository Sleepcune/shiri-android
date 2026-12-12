package com.hubra.app.data

import com.hubra.core.AppState
import com.hubra.core.HubraJson
import com.hubra.core.InitialData
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StateRowJsonTest {
    @Test fun compactRowsRemainCompatibleWithExistingPrettyPayloads() {
        val original = InitialData.create().copy(messages = listOf(
            com.hubra.core.Message("message", "user", "lunch", "2026-10-08T00:00:00Z")
        ))
        val legacyPayload = HubraJson.json.encodeToString(original)
        val compactPayload = StateRowJson.json.encodeToString(original)

        assertEquals(original, StateRowJson.json.decodeFromString<AppState>(legacyPayload))
        assertEquals(original, HubraJson.json.decodeFromString<AppState>(compactPayload))
        assertFalse(compactPayload.contains('\n'))
        assertFalse(compactPayload.contains("  "))
        assertTrue("Expected compact persisted state to save at least 20%: compact=${compactPayload.toByteArray().size}, pretty=${legacyPayload.toByteArray().size}",
            compactPayload.toByteArray().size < legacyPayload.toByteArray().size * 0.8)
    }
}
