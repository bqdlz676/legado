package io.legado.app.core.typeset.punct

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标点挤压数值层单测（纯 JVM，只用 org.junit）。
 * 覆盖：五类判定边界、回缩不超过半字、未闭合引号、成对识别、挤压总量上限削减。
 */
class PunctTypesetTest {

    private val charWidth = 100f

    // —— PunctClass 五类判定 ——

    @Test
    fun `open bracket classifies open`() {
        assertEquals(Kind.OPEN, PunctClass.classify(0xFF08)) // （
        assertEquals(Kind.OPEN, PunctClass.classify(0x5B))  // [
    }

    @Test
    fun `close punctuation classifies close`() {
        assertEquals(Kind.CLOSE, PunctClass.classify(0x3002)) // 。
        assertEquals(Kind.CLOSE, PunctClass.classify(0x2C))   // ,
        assertEquals(Kind.CLOSE, PunctClass.classify(0x3001)) // 、
    }

    @Test
    fun `middle dot classifies middle`() {
        assertEquals(Kind.MIDDLE, PunctClass.classify(0x00B7)) // ·
        assertEquals(Kind.MIDDLE, PunctClass.classify(0x30FB)) // ・
    }

    @Test
    fun `dash classifies hyphen`() {
        assertEquals(Kind.HYPHEN, PunctClass.classify(0x2014)) // —
        assertEquals(Kind.HYPHEN, PunctClass.classify(0x002D)) // -
    }

    @Test
    fun `quotation mark classifies quote`() {
        assertEquals(Kind.QUOTE, PunctClass.classify(0x201C)) // “
        assertEquals(Kind.QUOTE, PunctClass.classify(0x300D))  // 」
    }

    @Test
    fun `ordinary han character is other`() {
        assertEquals(Kind.OTHER, PunctClass.classify('汉'.code))
        assertFalse(PunctClass.isPunct('汉'.code))
        assertTrue(PunctClass.isPunct(0x3002))
    }

    @Test
    fun `middle class exposes code point ranges`() {
        assertTrue(PunctClass.rangesOf(Kind.MIDDLE).isNotEmpty())
        assertTrue(PunctClass.rangesOf(Kind.HYPHEN).isNotEmpty())
    }

    // —— PunctPair 配对识别 ——

    @Test
    fun `partner maps open to close`() {
        assertEquals(0x201D, PunctPair.partner(0x201C)) // “ → ”
        assertEquals(0x201C, PunctPair.partner(0x201D))
        assertTrue(PunctPair.isOpen(0x300C))
        assertTrue(PunctPair.isClose(0x300D))
    }

    @Test
    fun `matched quote pair recorded once with both ends`() {
        val hits = PunctPair.analyze("“世界”")
        val matched = hits.first { it.state == PairState.MATCHED }
        assertEquals(0, matched.index)
        assertEquals(3, matched.closeIndex)
        assertEquals(0x201C, matched.openCode)
        assertEquals(0x201D, matched.closeCode)
    }

    @Test
    fun `unclosed quote treated as open without throwing`() {
        val hits = PunctPair.analyze("“世界")
        val open = hits.first { it.state == PairState.UNCLOSED_OPEN }
        assertEquals(-1, open.closeCode)
        assertEquals(-1, open.closeIndex)
        assertEquals(Kind.OPEN, PunctPair.fallbackKind(PairState.UNCLOSED_OPEN))
    }

    @Test
    fun `orphan close recorded as orphan close`() {
        val hits = PunctPair.analyze("界”")
        val orphan = hits.first { it.state == PairState.ORPHAN_CLOSE }
        assertEquals(1, orphan.index)
        assertEquals(0x201D, orphan.closeCode)
        assertEquals(Kind.CLOSE, PunctPair.fallbackKind(PairState.ORPHAN_CLOSE))
    }

    // —— PunctSqueeze 回缩与压缩 ——

    @Test
    fun `head close retract equals half char`() {
        val amount = PunctSqueeze.headCloseRetract(0x3002, charWidth)
        assertEquals(50f, amount, 1e-6f)
    }

    @Test
    fun `tail open retract equals half char`() {
        val amount = PunctSqueeze.tailOpenRetract(0xFF08, charWidth)
        assertEquals(50f, amount, 1e-6f)
    }

    @Test
    fun `squeeze never exceeds half char`() {
        val compressed = PunctSqueeze.consecutiveCompress(10, charWidth)
        assertTrue(compressed <= charWidth * PunctSqueeze.MAX_SQUEEZE_RATIO + 1e-6f)
        assertTrue(compressed > 0f)
    }

    @Test
    fun `single punctuation compresses nothing`() {
        assertEquals(0f, PunctSqueeze.consecutiveCompress(1, charWidth), 1e-6f)
        assertEquals(0f, PunctSqueeze.headCloseRetract('汉'.code, charWidth), 1e-6f)
    }

    // —— PunctBudget 总量上限削减 ——

    @Test
    fun `budget is ratio of line width`() {
        val budget = PunctBudget.budgetFor(400f)
        assertEquals(100f, budget, 1e-6f)
    }

    @Test
    fun `over budget cuts low priority proposal to zero`() {
        val proposals = listOf(
            SqueezeProposal(index = 0, amount = 60f, priority = 10),
            SqueezeProposal(index = 1, amount = 60f, priority = 1),
        )
        val result = PunctBudget.allocate(proposals, lineWidth = 200f, maxRatio = 0.5f)
        assertEquals(60f, result.kept[0], 1e-6f)
        assertTrue(result.kept[1] < 60f)
        assertTrue(result.capped)
        assertTrue(result.dropped >= 1)
    }

    @Test
    fun `within budget keeps every proposal`() {
        val proposals = listOf(
            SqueezeProposal(index = 0, amount = 20f, priority = 1),
            SqueezeProposal(index = 1, amount = 30f, priority = 2),
        )
        val result = PunctBudget.allocate(proposals, lineWidth = 400f)
        assertFalse(result.capped)
        assertEquals(0, result.dropped)
        assertEquals(50f, result.totalAllocated, 1e-6f)
    }
}
