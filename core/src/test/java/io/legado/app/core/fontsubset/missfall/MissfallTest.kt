package io.legado.app.core.fontsubset.missfall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字符子集 · 缺字检测 / 回落链序 / 全缺留痕 单测（纯 JVM，只用 org.junit）。
 * 覆盖：全覆 / 部分缺 / 全缺三态裁决、空集空链空白标识闸、主字体与回退名次、检测划分、标记留痕。
 */
class MissfallTest {

    private val systemTailId = "system-serif"

    private fun chain() = listOf(
        MissChain.FontSlot("primary", setOf(0x4E2D, 0x6587)),
        MissChain.FontSlot("fallback1", setOf(0x9E3D)),
    )

    // —— MissChain 回落裁决 ——

    @Test
    fun `resolve all covered yields AllCovered`() {
        val verdict = MissChain.resolve(listOf(0x4E2D, 0x9E3D), chain(), systemTailId)
        assertTrue(verdict is MissVerdict.AllCovered)
        assertEquals(2, (verdict as MissVerdict.AllCovered).tokens.size)
    }

    @Test
    fun `resolve partial missing lists sorted missing codepoints`() {
        val verdict = MissChain.resolve(listOf(0x4E2D, 0x1F600, 0x9E3D), chain(), systemTailId)
        assertTrue(verdict is MissVerdict.PartiallyMissing)
        assertEquals(listOf(0x1F600), (verdict as MissVerdict.PartiallyMissing).missing)
    }

    @Test
    fun `resolve all missing yields AllMissing`() {
        val verdict = MissChain.resolve(listOf(0x1F600, 0x2603), chain(), systemTailId)
        assertTrue(verdict is MissVerdict.AllMissing)
        assertEquals(2, (verdict as MissVerdict.AllMissing).missing.size)
    }

    @Test
    fun `resolve empty codepoint set rejected as insufficient data`() {
        val verdict = MissChain.resolve(emptyList(), chain(), systemTailId)
        assertTrue(verdict is MissVerdict.InsufficientData)
        assertEquals(MissVerdict.REASON_EMPTY_SET, (verdict as MissVerdict.InsufficientData).reason)
    }

    @Test
    fun `resolve empty chain rejected as insufficient data`() {
        val verdict = MissChain.resolve(listOf(0x4E2D), emptyList(), systemTailId)
        assertTrue(verdict is MissVerdict.InsufficientData)
        assertEquals(MissVerdict.REASON_EMPTY_CHAIN, (verdict as MissVerdict.InsufficientData).reason)
    }

    @Test
    fun `resolve blank holder rejected as insufficient data`() {
        val bad = listOf(MissChain.FontSlot("  ", setOf(0x4E2D)))
        val verdict = MissChain.resolve(listOf(0x4E2D), bad, systemTailId)
        assertTrue(verdict is MissVerdict.InsufficientData)
        assertEquals(MissVerdict.REASON_BLANK_HOLDER, (verdict as MissVerdict.InsufficientData).reason)
    }

    @Test
    fun `chain first slot wins primary rank`() {
        val verdict = MissChain.resolve(listOf(0x4E2D), chain(), systemTailId)
        val token = (verdict as MissVerdict.AllCovered).tokens.first()
        assertTrue(token.rank is FallbackRank.Primary)
        assertEquals("primary", token.holder)
    }

    @Test
    fun `chain second slot wins fallback rank`() {
        val verdict = MissChain.resolve(listOf(0x9E3D), chain(), systemTailId)
        val token = (verdict as MissVerdict.AllCovered).tokens.first()
        assertTrue(token.rank is FallbackRank.Fallback)
        assertEquals(1, (token.rank as FallbackRank.Fallback).rank)
    }

    // —— MissDetect 检测划分 ——

    @Test
    fun `detect splits covered and missing with counts`() {
        val report = MissDetect.detect(listOf(0x4E2D, 0x1F600, 0x9E3D), setOf(0x4E2D, 0x9E3D))
        assertEquals(listOf(0x4E2D, 0x9E3D), report.covered)
        assertEquals(listOf(0x1F600), report.missing)
        assertEquals(1, report.missingCount)
        assertFalse(report.allMissing)
    }

    @Test
    fun `detect marks all missing when nothing covered`() {
        val report = MissDetect.detect(listOf(0x1F600, 0x2603), emptySet())
        assertTrue(report.allMissing)
        assertEquals(2, report.missingCount)
    }

    // —— MissMark 标记留痕 ——

    @Test
    fun `mark stamps all missing verdict with injected nowMs`() {
        val verdict = MissChain.resolve(listOf(0x1F600), chain(), systemTailId)
        val report = MissMark.mark(verdict, nowMs = 1733587200000L)
        assertTrue(report.markedAll)
        assertEquals(MissMark.MISSING_MARK, report.mark)
        assertEquals(1733587200000L, report.recordedAtMs)
        assertEquals(1733587200000L, (report.verdict as MissVerdict.AllMissing).recordedAtMs)
    }

    @Test
    fun `mark partially missing does not mark all`() {
        val verdict = MissChain.resolve(listOf(0x4E2D, 0x1F600), chain(), systemTailId)
        val report = MissMark.mark(verdict, nowMs = 1733587200001L)
        assertFalse(report.markedAll)
        assertEquals("", report.mark)
    }

    @Test
    fun `mark all covered does not mark all`() {
        val verdict = MissChain.resolve(listOf(0x4E2D), chain(), systemTailId)
        val report = MissMark.mark(verdict, nowMs = 1733587200002L)
        assertFalse(report.markedAll)
        assertTrue(report.verdict is MissVerdict.AllCovered)
    }

    @Test
    fun `mark insufficient data echoes injected nowMs`() {
        val verdict = MissChain.resolve(emptyList(), chain(), systemTailId)
        val report = MissMark.mark(verdict, nowMs = 1733587200003L)
        assertEquals(1733587200003L, report.recordedAtMs)
        assertFalse(report.markedAll)
    }

    @Test
    fun `rank labels carry chinese display text`() {
        assertEquals("主字体", FallbackRank.Primary.label)
        assertEquals("回退2", FallbackRank.Fallback(2).label)
        assertEquals("系统兜底", FallbackRank.SystemTail.label)
        assertEquals("不可覆盖", FallbackRank.Unresolved.label)
    }
}
