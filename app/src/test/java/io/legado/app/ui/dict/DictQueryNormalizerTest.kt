package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictQueryNormalizer] 归一与候选键生成单测：逐规则与边界推演三态出口。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、归一串、键序列、码点与原因码，可失败。
 */
class DictQueryNormalizerTest {

    @Test
    fun `trims leading and trailing whitespace`() {
        val state = DictQueryNormalizer.normalize("  书  ")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("书", (state as DictQueryState.Normalized).normalized)
        assertEquals("  书  ", state.raw)
    }

    @Test
    fun `collapses consecutive internal whitespace into single space`() {
        val state = DictQueryNormalizer.normalize("读   者")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("读 者", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `fullwidth letters fold to halfwidth then lowercase`() {
        val state = DictQueryNormalizer.normalize("ＡｂＣ")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("abc", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `fullwidth digits fold to halfwidth`() {
        val state = DictQueryNormalizer.normalize("１２３")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("123", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `fullwidth space folds into ordinary space`() {
        val state = DictQueryNormalizer.normalize("Ａ　Ｂ")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("a b", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `ascii case is folded to lowercase`() {
        val state = DictQueryNormalizer.normalize("AbC")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("abc", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `zero width characters are stripped`() {
        val state = DictQueryNormalizer.normalize("书\u200B目\uFEFF")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("书目", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `control char is rejected with codepoint`() {
        val state = DictQueryNormalizer.normalize("书\u0001目")

        assertTrue(state is DictQueryState.Rejected)
        val rejected = state as DictQueryState.Rejected
        assertEquals(DictQueryRejectReason.CONTROL_CHAR, rejected.reason)
        assertEquals(DictQueryReasonCode.REJECTED, state.reasonCode)
        assertEquals(0x0001, rejected.offendingCodepoint)
        assertTrue(rejected.detail.contains("0001"))
        assertEquals("书\u0001目", rejected.raw)
    }

    @Test
    fun `nul control char is rejected with codepoint zero`() {
        val state = DictQueryNormalizer.normalize("\u0000词")

        assertTrue(state is DictQueryState.Rejected)
        val rejected = state as DictQueryState.Rejected
        assertEquals(DictQueryRejectReason.CONTROL_CHAR, rejected.reason)
        assertEquals(0, rejected.offendingCodepoint)
    }

    @Test
    fun `tab newline carriage return are whitespace not control`() {
        val state = DictQueryNormalizer.normalize("a\tb\nc\r")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("a b c", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `overlong input is rejected without truncation`() {
        val overlong = "a".repeat(DictQueryLimits.MAX_QUERY_LENGTH + 1)

        val state = DictQueryNormalizer.normalize(overlong)

        assertTrue(state is DictQueryState.Rejected)
        val rejected = state as DictQueryState.Rejected
        assertEquals(DictQueryRejectReason.TOO_LONG, rejected.reason)
        assertEquals(DictQueryReasonCode.REJECTED, state.reasonCode)
        assertNull(rejected.offendingCodepoint)
        assertEquals(overlong.length, rejected.rawLength)
        assertTrue(rejected.detail.contains(DictQueryLimits.MAX_QUERY_LENGTH.toString()))
    }

    @Test
    fun `pure blank input clears`() {
        val state = DictQueryNormalizer.normalize("   \t\n　 ")

        assertTrue(state is DictQueryState.Cleared)
        assertEquals(DictQueryReasonCode.CLEARED, state.reasonCode)
        assertEquals("", (state as DictQueryState.Cleared).normalized)
    }

    @Test
    fun `empty string clears`() {
        val state = DictQueryNormalizer.normalize("")

        assertTrue(state is DictQueryState.Cleared)
        assertEquals("", state.raw)
    }

    @Test
    fun `single character normalizes to one key`() {
        val state = DictQueryNormalizer.normalize("词")

        assertTrue(state is DictQueryState.Normalized)
        val normalized = state as DictQueryState.Normalized
        assertEquals("词", normalized.normalized)
        assertEquals(1, normalized.keyCount)
        assertEquals(listOf("词"), normalized.keys)
    }

    @Test
    fun `cjk chars are kept untouched`() {
        val state = DictQueryNormalizer.normalize("山水")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("山水", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `mixed chinese and ascii keeps script order`() {
        val state = DictQueryNormalizer.normalize("Hello 世界")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("hello 世界", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `normalization is idempotent on second pass`() {
        val first = DictQueryNormalizer.normalize("  AbC\u200B １２  ")
        assertTrue(first is DictQueryState.Normalized)
        val firstNormalized = first as DictQueryState.Normalized

        val second = DictQueryNormalizer.normalize(firstNormalized.normalized)
        assertTrue(second is DictQueryState.Normalized)
        val secondNormalized = second as DictQueryState.Normalized

        assertEquals(firstNormalized.normalized, secondNormalized.normalized)
        assertEquals(firstNormalized.keys, secondNormalized.keys)
    }

    @Test
    fun `length exactly at limit is accepted`() {
        val atLimit = "a".repeat(DictQueryLimits.MAX_QUERY_LENGTH)

        val state = DictQueryNormalizer.normalize(atLimit)

        assertTrue(state is DictQueryState.Normalized)
        assertEquals(DictQueryLimits.MAX_QUERY_LENGTH,
            (state as DictQueryState.Normalized).normalized.length)
    }

    @Test
    fun `length one above limit is rejected`() {
        val overLimit = "b".repeat(DictQueryLimits.MAX_QUERY_LENGTH + 1)

        val state = DictQueryNormalizer.normalize(overLimit)

        assertTrue(state is DictQueryState.Rejected)
        assertEquals(DictQueryRejectReason.TOO_LONG,
            (state as DictQueryState.Rejected).reason)
    }

    @Test
    fun `candidate keys follow deterministic left to right order`() {
        val first = DictQueryNormalizer.normalize("foo bar baz")
        val second = DictQueryNormalizer.normalize("foo bar baz")

        assertTrue(first is DictQueryState.Normalized)
        val normalized = first as DictQueryState.Normalized
        assertEquals(listOf("foo bar baz", "foo", "bar", "baz"), normalized.keys)
        assertEquals(normalized.keys, (second as DictQueryState.Normalized).keys)
        assertEquals(4, normalized.keyCount)
    }

    @Test
    fun `duplicate token appears once in key sequence`() {
        val state = DictQueryNormalizer.normalize("foo foo")

        assertTrue(state is DictQueryState.Normalized)
        val keys = (state as DictQueryState.Normalized).keys
        assertEquals(listOf("foo foo", "foo"), keys)
    }

    @Test
    fun `rejected state keeps raw trace for control char`() {
        val raw = "x\u001fy"
        val state = DictQueryNormalizer.normalize(raw)

        assertTrue(state is DictQueryState.Rejected)
        assertEquals(raw, (state as DictQueryState.Rejected).raw)
    }
}
