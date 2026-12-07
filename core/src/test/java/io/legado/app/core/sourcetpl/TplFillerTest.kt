package io.legado.app.core.sourcetpl

import io.legado.app.core.sourcetpl.tplfill.FillContext
import io.legado.app.core.sourcetpl.tplfill.FillTraceKind
import io.legado.app.core.sourcetpl.tplfill.TplFiller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tplfill 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：命中代入、缺键空串兜底留痕、非法键兜底、空串值不算缺失、值内再展开、
 * 循环套娃截断、不动点停止、时间戳入参落痕、计数口径。
 */
class TplFillerTest {

    private fun context(vars: Map<String, String>) = FillContext(vars = vars, nowMs = 1733500800000L)

    @Test
    fun `命中键代入终值`() {
        val plan = TplFiller.fill("书名《{{book}}》", context(mapOf("book" to "史记")))
        assertEquals("书名《史记》", plan.text)
        assertEquals(1, plan.substitutedCount)
        assertFalse(plan.hasTrace)
    }

    @Test
    fun `缺键兜底空串并留痕`() {
        val plan = TplFiller.fill("{{missing}}", context(emptyMap()))
        assertEquals("", plan.text)
        assertEquals(1, plan.missingCount)
        assertEquals(1, plan.traceCount)
        assertEquals(FillTraceKind.MISSING_KEY, plan.traces.first().kind)
    }

    @Test
    fun `非法键兜底空串并留痕`() {
        val plan = TplFiller.fill("{{a b}}", context(emptyMap()))
        assertEquals("", plan.text)
        assertEquals(1, plan.invalidCount)
        assertEquals(FillTraceKind.INVALID_KEY, plan.traces.first().kind)
    }

    @Test
    fun `空串值视为已提供不计缺失`() {
        val plan = TplFiller.fill("[{{blank}}]", context(mapOf("blank" to "")))
        assertEquals("[]", plan.text)
        assertEquals(0, plan.missingCount)
        assertEquals(1, plan.substitutedCount)
    }

    @Test
    fun `多占位混合填充`() {
        val plan = TplFiller.fill("{{a}}-{{b}}-{{c}}", context(mapOf("a" to "甲", "b" to "乙")))
        assertEquals("甲-乙-", plan.text)
        assertEquals(2, plan.substitutedCount)
        assertEquals(1, plan.missingCount)
    }

    @Test
    fun `代入值内占位再展开一轮`() {
        val vars = mapOf("a" to "《{{b}}》", "b" to "章节")
        val plan = TplFiller.fill("{{a}}", context(vars))
        assertEquals("《章节》", plan.text)
        assertEquals(2, plan.substitutedCount)
    }

    @Test
    fun `循环套娃超过上限截断不留残留`() {
        val vars = mapOf("a" to "{{b}}", "b" to "{{a}}")
        val plan = TplFiller.fill("{{a}}", context(vars))
        assertFalse(plan.text.contains("{{"))
        assertTrue(plan.truncatedCount >= 1)
        assertTrue(plan.traces.any { it.kind == FillTraceKind.CYCLE_LIMIT })
    }

    @Test
    fun `无占位原文原样返回`() {
        val plan = TplFiller.fill("纯字面文本", context(emptyMap()))
        assertEquals("纯字面文本", plan.text)
        assertEquals(0, plan.traceCount)
    }

    @Test
    fun `留痕时间戳取自上下文入参`() {
        val plan = TplFiller.fill("{{missing}}", context(emptyMap()))
        assertEquals(1733500800000L, plan.traces.first().atMs)
    }

    @Test
    fun `留痕总数等于三个兜底分项之和`() {
        val plan = TplFiller.fill("{{m}}-{{bad key}}-{{n}}", context(mapOf("m" to "")))
        assertEquals(plan.missingCount + plan.invalidCount + plan.truncatedCount, plan.traceCount)
    }

    @Test
    fun `点路径键按整键查表缺失兜底`() {
        val plan = TplFiller.fill("[{{book.title}}]", context(mapOf("book" to "史记")))
        assertEquals("[]", plan.text)
        assertEquals(1, plan.missingCount)
    }

    @Test
    fun `填充不修改入参上下文`() {
        val vars = mutableMapOf("a" to "甲")
        val before = vars.toMap()
        TplFiller.fill("{{a}}", FillContext(vars, 1L))
        assertEquals(before, vars)
    }
}
