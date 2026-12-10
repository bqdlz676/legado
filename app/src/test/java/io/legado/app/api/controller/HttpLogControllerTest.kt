package io.legado.app.api.controller

import io.legado.app.constant.AppLog
import io.legado.app.help.http.HttpLogRecord
import io.legado.app.help.http.HttpLogStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * HTTP 日志控制器的出参契约守卫。
 *
 * 守三条：① 列表只回摘要字段，响应体 `responseBody` 不回显，避免抓包正文随接口外泄；
 * ② 详情按 id 逐级校验——空参拦在前面、不存在给「未找到 #id」、命中才回放记录；
 * ③ 录制开关必须同时落到持久化回调与运行态，两条路径缺一即视为未生效。
 */
class HttpLogControllerTest {

    @Before
    fun setUp() {
        HttpLogStore.clear()
        HttpLogStore.add(
            HttpLogRecord(
                id = 7,
                time = 123,
                method = "GET",
                path = "/books",
                url = "https://example.test/books",
                statusCode = 200,
                duration = 12,
                requestHeaders = "Authorization: [redacted]",
                requestBody = "",
                responseHeaders = "",
                responseBody = "ok",
                error = null,
            )
        )
    }

    @After
    fun tearDown() {
        HttpLogStore.clear()
        AppLog.clear()
    }

    @Test
    fun `list returns recording state and summary fields`() {
        val result = HttpLogController.getLogs(emptyMap(), recording = true)

        assertTrue(result.isSuccess)
        val data = result.data as Map<*, *>
        assertEquals(true, data["recording"])
        val logs = data["logs"] as List<*>
        val summary = logs.single() as Map<*, *>
        assertEquals(7L, summary["id"])
        assertEquals("GET", summary["method"])
        assertEquals("https://example.test/books", summary["url"])
        assertFalse(summary.containsKey("responseBody"))
        val limited = HttpLogController.getLogs(
            mapOf("limit" to listOf("0")),
            recording = false,
        ).data as Map<*, *>
        assertEquals(false, limited["recording"])
        assertEquals(1, (limited["logs"] as List<*>).size)
    }

    @Test
    fun `detail validates and resolves ids`() {
        assertEquals(
            "参数id不能为空",
            HttpLogController.getLog(emptyMap()).errorMsg,
        )
        assertEquals(
            "未找到 HTTP 记录 #8",
            HttpLogController.getLog(mapOf("id" to listOf("8"))).errorMsg,
        )
        val result = HttpLogController.getLog(mapOf("id" to listOf("7")))
        assertTrue(result.isSuccess)
        assertEquals(7L, (result.data as HttpLogRecord).id)
    }

    @Test
    fun `recording toggle updates persistence and runtime`() {
        var persisted: Boolean? = null
        var runtime: Boolean? = null

        val result = HttpLogController.setRecording(
            enabled = true,
            persist = { persisted = it },
            updateRuntime = { runtime = it },
        )

        assertTrue(result.isSuccess)
        assertEquals(true, persisted)
        assertEquals(true, runtime)
        assertEquals(true, (result.data as Map<*, *>)["recording"])
    }
}
