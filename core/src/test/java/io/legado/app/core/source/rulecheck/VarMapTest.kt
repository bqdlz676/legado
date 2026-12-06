package io.legado.app.core.source.rulecheck

import io.legado.app.core.source.rulecheck.varmap.VarResolver
import io.legado.app.core.source.rulecheck.varmap.VarTraceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 变量占位解析单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖命中替换、缺失保原样留痕、非法键、嵌套上限、注入转义、时间戳入参。
 */
class VarMapTest {

    @Test
    fun `单占位替换`() {
        val result = VarResolver.resolve("{{id}}", mapOf("id" to "42"), nowMs = 0L)
        assertEquals("42", result.text)
        assertTrue(result.traces.isEmpty())
    }

    @Test
    fun `多占位按表替换`() {
        val result = VarResolver.resolve(
            "{{host}}/{{id}}",
            mapOf("host" to "example.com", "id" to "7"),
            nowMs = 0L,
        )
        assertEquals("example.com/7", result.text)
    }

    @Test
    fun `缺失变量保原样`() {
        val result = VarResolver.resolve("书名《{{name}}》", emptyMap(), nowMs = 0L)
        assertEquals("书名《{{name}}》", result.text)
    }

    @Test
    fun `缺失变量留痕 MISSING`() {
        val result = VarResolver.resolve("{{name}}", emptyMap(), nowMs = 0L)
        assertEquals(1, result.traces.size)
        assertEquals(VarTraceKind.MISSING, result.traces[0].kind)
        assertEquals("name", result.traces[0].key)
    }

    @Test
    fun `非法键保原样并留痕 INVALID_KEY`() {
        val result = VarResolver.resolve("{{a b}}", emptyMap(), nowMs = 0L)
        assertEquals("{{a b}}", result.text)
        assertEquals(1, result.traces.size)
        assertEquals(VarTraceKind.INVALID_KEY, result.traces[0].kind)
    }

    @Test
    fun `嵌套占位逐层展开`() {
        val vars = mapOf("outer" to "{{inner}}", "inner" to "9")
        val result = VarResolver.resolve("{{outer}}", vars, nowMs = 0L)
        assertEquals("9", result.text)
        assertTrue(result.traces.isEmpty())
    }

    @Test
    fun `超嵌套上限保原样留痕`() {
        // a→b→c→d 四层；第四层 {{d}} 超过 MAX_DEPTH=3，保原样并记 NESTING_LIMIT。
        val vars = mapOf(
            "a" to "{{b}}",
            "b" to "{{c}}",
            "c" to "{{d}}",
            "d" to "{{e}}",
            "e" to "x",
        )
        val result = VarResolver.resolve("{{a}}", vars, nowMs = 0L)
        assertEquals("{{d}}", result.text)
        assertEquals(1, result.traces.size)
        assertEquals(VarTraceKind.NESTING_LIMIT, result.traces[0].kind)
    }

    @Test
    fun `注入字符被转义`() {
        val result = VarResolver.resolve("{{q}}", mapOf("q" to "<script>"), nowMs = 0L)
        assertEquals("\\u003Cscript\\u003E", result.text)
    }

    @Test
    fun `转义发生时留痕 ESCAPED`() {
        val result = VarResolver.resolve("{{q}}", mapOf("q" to "<b>"), nowMs = 0L)
        assertEquals(1, result.traces.size)
        assertEquals(VarTraceKind.ESCAPED, result.traces[0].kind)
        assertEquals("q", result.traces[0].key)
    }

    @Test
    fun `无占位原文透传`() {
        val result = VarResolver.resolve("纯文本片段", emptyMap(), nowMs = 0L)
        assertEquals("纯文本片段", result.text)
        assertTrue(result.traces.isEmpty())
    }

    @Test
    fun `空串值视为已提供不算缺失`() {
        val result = VarResolver.resolve("[{{a}}]", mapOf("a" to ""), nowMs = 0L)
        assertEquals("[]", result.text)
        assertTrue(result.traces.isEmpty())
    }

    @Test
    fun `nowMs 写入留痕`() {
        val result = VarResolver.resolve("{{miss}}", emptyMap(), nowMs = 1700000000000L)
        assertEquals(1700000000000L, result.traces[0].atMs)
    }

    @Test
    fun `缺失与转义留痕按序并存`() {
        val vars = mapOf("bad" to "<b>")
        val result = VarResolver.resolve("{{miss}}{{bad}}", vars, nowMs = 0L)
        assertEquals(VarTraceKind.MISSING, result.traces[0].kind)
        assertEquals(VarTraceKind.ESCAPED, result.traces[1].kind)
    }
}
