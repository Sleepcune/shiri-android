package com.hubra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hubra.app.ui.Editor
import com.hubra.app.ui.EditorDialog
import com.hubra.app.ui.Input
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class EditorDialogTest {
    @get:Rule val compose = createComposeRule()

    private fun editor(fetched: List<String>, seen: MutableList<Map<String, String>>) = Editor(
        "编辑 API 配置",
        listOf(
            Input("url", "Base URL", "https://api.example.com/v1"),
            Input("text", "文本模型（主模型）", "", suggest = true),
            Input("textModels", "文本备用模型", "", type = "multiline", suggest = true),
        ),
        save = { "ok" },
        fetchOptions = { values -> seen += values; fetched },
    )

    @Test fun fetchedModelCanBePickedIntoPrimaryField() {
        val seen = mutableListOf<Map<String, String>>()
        var saved: Map<String, String>? = null
        compose.setContent { EditorDialog(editor(listOf("deepseek-flash", "deepseek-v4-pro"), seen), false, {}, { saved = it }, {}) }
        compose.onNodeWithTag("editor.fetch").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("已获取 2 个模型", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("https://api.example.com/v1", seen.single()["url"])
        compose.onNodeWithTag("editor.pick.text").performClick()
        compose.onNodeWithTag("editor.option.deepseek-v4-pro").performClick()
        compose.onNodeWithText("保存").performClick()
        assertEquals("deepseek-v4-pro", saved?.get("text"))
    }

    @Test fun pickingBackupModelsAppendsWithoutDuplicates() {
        var saved: Map<String, String>? = null
        compose.setContent { EditorDialog(editor(listOf("a", "b"), mutableListOf()), false, {}, { saved = it }, {}) }
        compose.onNodeWithTag("editor.fetch").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("editor.pick.textModels").fetchSemanticsNodes().isNotEmpty() }
        repeat(2) { compose.onNodeWithTag("editor.pick.textModels").performClick(); compose.onNodeWithTag("editor.option.a").performClick() }
        compose.onNodeWithTag("editor.pick.textModels").performClick(); compose.onNodeWithTag("editor.option.b").performClick()
        compose.onNodeWithText("保存").performClick()
        assertEquals("a\nb", saved?.get("textModels"))
    }

    @Test fun fetchFailureIsShownInsideTheDialog() {
        compose.setContent { EditorDialog(Editor("编辑 API 配置", listOf(Input("text", "文本模型", suggest = true)), save = { "ok" }, fetchOptions = { error("API 请求失败（HTTP 401）") }), false, {}, {}, {}) }
        compose.onNodeWithTag("editor.fetch").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("HTTP 401", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("editor.pick.text").assertDoesNotExist()
    }
}
