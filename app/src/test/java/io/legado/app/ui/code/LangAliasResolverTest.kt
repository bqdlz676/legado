package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码块语言别名归一器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：js / ts / kt / py / sh / yml / md 短别名归一、大小写折叠、未知标识回退纯文本、
 * 空标识与 null 推断态、非法字符拒绝、超长拒绝（含 20 码元边界）、幂等、批量序稳定、
 * 同别名重复一致、规范名直归一、纯文本不可高亮、状态机事件迁移；断言全部落到具体
 * 规范名 / 分支类别 / 原因细节，不做非空类假断言。
 */
class LangAliasResolverTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun asAlias(state: LangAliasState): LangAliasState.AliasHit = when (state) {
        is LangAliasState.AliasHit -> state
        else -> fail("期望别名命中，实际：$state")
    }

    private fun asNormalized(state: LangAliasState): LangAliasState.Normalized = when (state) {
        is LangAliasState.Normalized -> state
        else -> fail("期望已归一，实际：$state")
    }

    private fun asFallback(state: LangAliasState): LangAliasState.FallbackPlainText = when (state) {
        is LangAliasState.FallbackPlainText -> state
        else -> fail("期望回退纯文本，实际：$state")
    }

    private fun asRejected(state: LangAliasState): LangAliasState.Rejected = when (state) {
        is LangAliasState.Rejected -> state
        else -> fail("期望拒绝，实际：$state")
    }

    // ---------- 短别名归一 ----------

    @Test
    fun `js canonical identifier lands in normalized state`() {
        val norm = asNormalized(LangAliasResolver.resolve("js"))

        assertEquals("js", norm.canonical)
        assertTrue(norm.highlightable)
    }

    @Test
    fun `ts alias resolves to typescript canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("ts"))

        assertEquals("typescript", hit.canonical)
        assertEquals("ts", hit.raw)
        assertTrue(hit.highlightable)
    }

    @Test
    fun `kt alias resolves to kotlin canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("kt"))

        assertEquals("kotlin", hit.canonical)
        assertTrue(hit.highlightable)
    }

    @Test
    fun `py alias resolves to python canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("py"))

        assertEquals("python", hit.canonical)
        assertTrue(hit.highlightable)
    }

    @Test
    fun `sh alias resolves to bash canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("sh"))

        assertEquals("bash", hit.canonical)
        assertTrue(hit.highlightable)
    }

    @Test
    fun `yml alias resolves to yaml canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("yml"))

        assertEquals("yaml", hit.canonical)
        assertTrue(hit.highlightable)
    }

    @Test
    fun `md alias resolves to markdown canonical`() {
        val hit = asAlias(LangAliasResolver.resolve("md"))

        assertEquals("markdown", hit.canonical)
        assertTrue(hit.highlightable)
    }

    // ---------- 大小写与规范名 ----------

    @Test
    fun `mixed case identifier folds to canonical case insensitively`() {
        // JavaScript 经别名表换算到 js → AliasHit；KOTLIN / PyThOn 折叠后即规范名 → Normalized。
        assertEquals("js", asAlias(LangAliasResolver.resolve("JavaScript")).canonical)
        assertEquals("kotlin", asNormalized(LangAliasResolver.resolve("KOTLIN")).canonical)
        assertEquals("python", asNormalized(LangAliasResolver.resolve("PyThOn")).canonical)
    }

    @Test
    fun `already canonical identifier lands in normalized state`() {
        val normalized = asNormalized(LangAliasResolver.resolve("kotlin"))

        assertEquals("kotlin", normalized.canonical)
        assertTrue(normalized.highlightable)
    }

    @Test
    fun `plaintext entry resolves but is not highlightable`() {
        val normalized = asNormalized(LangAliasResolver.resolve("plaintext"))

        assertEquals("plaintext", normalized.canonical)
        assertFalse(normalized.highlightable)
    }

    // ---------- 未知 / 空标识 ----------

    @Test
    fun `unknown identifier falls back to plain text with reason`() {
        val fallback = asFallback(LangAliasResolver.resolve("ruby"))

        assertEquals("ruby", fallback.raw)
        assertTrue(fallback.reason.contains("纯文本"))
        assertTrue(fallback.reason.contains("kotlin"))
    }

    @Test
    fun `empty identifier returns context inference state`() {
        val state = LangAliasResolver.resolve("")

        assertTrue(state is LangAliasState.EmptyIdentifier)
        assertTrue((state as LangAliasState.EmptyIdentifier).reason.contains("上下文"))
    }

    @Test
    fun `null identifier returns context inference state`() {
        val state = LangAliasResolver.resolve(null)

        assertTrue(state is LangAliasState.EmptyIdentifier)
        assertTrue((state as LangAliasState.EmptyIdentifier).reason.isNotBlank())
    }

    @Test
    fun `whitespace only identifier returns empty state`() {
        val state = LangAliasResolver.resolve("   \t ")

        assertTrue(state is LangAliasState.EmptyIdentifier)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `illegal character is rejected with character detail`() {
        val rejected = asRejected(LangAliasResolver.resolve("kot lin"))

        assertEquals(AliasRejectReason.ILLEGAL_CHARACTER, rejected.reason)
        assertTrue(rejected.detail.contains("空格") || rejected.detail.contains(" "))
    }

    @Test
    fun `slash in identifier is rejected as illegal character`() {
        val rejected = asRejected(LangAliasResolver.resolve("a/b"))

        assertEquals(AliasRejectReason.ILLEGAL_CHARACTER, rejected.reason)
        assertTrue(rejected.detail.contains("/"))
    }

    @Test
    fun `over long identifier is rejected too long with limit`() {
        val tooLong = "x".repeat(AliasConfig.default.maxIdentifierChars + 1)

        val rejected = asRejected(LangAliasResolver.resolve(tooLong))

        assertEquals(AliasRejectReason.TOO_LONG, rejected.reason)
        assertEquals(AliasConfig.default.maxIdentifierChars + 1, tooLong.length)
        assertTrue(rejected.detail.contains(AliasConfig.default.maxIdentifierChars.toString()))
    }

    @Test
    fun `identifier at length limit is not rejected by length`() {
        val atLimit = "a".repeat(AliasConfig.default.maxIdentifierChars)

        val state = LangAliasResolver.resolve(atLimit)

        assertFalse(state is LangAliasState.Rejected)
        assertTrue(state is LangAliasState.FallbackPlainText)
    }

    // ---------- 幂等 / 批量 / 重复 ----------

    @Test
    fun `resolution is idempotent for alias and canonical`() {
        val first = LangAliasResolver.resolve("kt")
        val hit = asAlias(first)

        val second = LangAliasResolver.resolve(hit.canonical)
        val normalized = asNormalized(second)
        val third = LangAliasResolver.resolve(normalized.canonical)

        assertEquals(normalized, third)
        assertEquals("kotlin", normalized.canonical)
    }

    @Test
    fun `batch resolution keeps input order and size`() {
        val input = listOf("ruby", "kt", null, "yml")

        val states = LangAliasResolver.resolveAll(input)

        assertEquals(input.size, states.size)
        assertTrue(states[0] is LangAliasState.FallbackPlainText)
        assertTrue(states[1] is LangAliasState.AliasHit)
        assertEquals("kotlin", (states[1] as LangAliasState.AliasHit).canonical)
        assertTrue(states[2] is LangAliasState.EmptyIdentifier)
        assertTrue(states[3] is LangAliasState.AliasHit)
        assertEquals("yaml", (states[3] as LangAliasState.AliasHit).canonical)
    }

    @Test
    fun `repeated aliases resolve to the same state`() {
        val states = LangAliasResolver.resolveAll(listOf("js", "js", "JS"))

        assertEquals(3, states.size)
        assertTrue(states.all { it is LangAliasState.Normalized && it.canonical == "js" })
    }

    // ---------- 状态机事件 ----------

    @Test
    fun `machine initial state is empty identifier and reset returns there`() {
        val initial = LangAliasMachine.initial()

        assertTrue(initial is LangAliasState.EmptyIdentifier)

        val afterResolve = LangAliasMachine.reduce(initial, LangAliasEvent.Resolve("py"))
        assertTrue(afterResolve is LangAliasState.AliasHit)

        val afterReset = LangAliasMachine.reduce(afterResolve, LangAliasEvent.Reset)
        assertTrue(afterReset is LangAliasState.EmptyIdentifier)
    }
}
