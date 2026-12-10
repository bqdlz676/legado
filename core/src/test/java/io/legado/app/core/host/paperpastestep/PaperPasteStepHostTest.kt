package io.legado.app.core.host.paperpastestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 糊纸分阶 Host/Stats 单测：覆盖五阶归属、四档划分、边界归属与幂等。
 */
class PaperPasteStepHostTest {

    private val host = PaperPasteStepHost()
    private val stats = PaperPasteStepStats()

    @Test
    fun `零层归破篾`() {
        assertEquals(PasteStep.SPLIT, host.classify(0).stage)
    }

    @Test
    fun `负层数归破篾不抛异常`() {
        assertEquals(PasteStep.SPLIT, host.classify(-4).stage)
    }

    @Test
    fun `一层归扎架`() {
        assertEquals(PasteStep.FRAME, host.classify(1).stage)
    }

    @Test
    fun `边界二层归低阶扎架`() {
        val r = host.classify(2)
        assertEquals(PasteStep.FRAME, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `三层归糊纸`() {
        assertEquals(PasteStep.PASTE, host.classify(3).stage)
    }

    @Test
    fun `边界四层归低阶糊纸`() {
        val r = host.classify(4)
        assertEquals(PasteStep.PASTE, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `五层归描彩`() {
        assertEquals(PasteStep.PAINT, host.classify(5).stage)
    }

    @Test
    fun `边界六层归低阶描彩`() {
        val r = host.classify(6)
        assertEquals(PasteStep.PAINT, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `七层及以上归上烛`() {
        assertEquals(PasteStep.CANDLE, host.classify(7).stage)
        assertEquals(PasteStep.CANDLE, host.classify(12).stage)
    }

    @Test
    fun `一层档位为薄面`() {
        assertEquals(PaperTier.THIN, host.classify(1).tier)
    }

    @Test
    fun `二层档位为加固`() {
        assertEquals(PaperTier.REINFORCE, host.classify(2).tier)
    }

    @Test
    fun `三四层档位为夹光`() {
        assertEquals(PaperTier.GLARE, host.classify(3).tier)
        assertEquals(PaperTier.GLARE, host.classify(4).tier)
    }

    @Test
    fun `五层及以上档位为厚壁`() {
        assertEquals(PaperTier.THICK, host.classify(5).tier)
        assertEquals(PaperTier.THICK, host.classify(9).tier)
    }

    @Test
    fun `非边界层标记为不在边界`() {
        assertFalse(host.classify(3).onBoundary)
        assertFalse(host.classify(7).onBoundary)
    }

    @Test
    fun `超标定层数判超范围`() {
        assertTrue(host.isOverRange(STEP_LAYERS_MAX + 1))
        assertFalse(host.isOverRange(STEP_LAYERS_MAX))
    }

    // 上限界值成对：层数恰等于 STEP_LAYERS_MAX(20) 不判超范围；紧邻界外第一值 21 判超范围；
    // 手算：≥7 均落 CANDLE 阶、THICK 档，两例阶次档位一致，差别只在 isOverRange 标记。
    @Test
    fun `上限 20 与界外 21 的阶次档位一致仅超范围标记不同`() {
        val atMax = host.classify(STEP_LAYERS_MAX)
        val beyond = host.classify(STEP_LAYERS_MAX + 1)
        assertEquals(PasteStep.CANDLE, atMax.stage)
        assertEquals(PaperTier.THICK, atMax.tier)
        assertFalse(host.isOverRange(STEP_LAYERS_MAX))
        assertEquals(PasteStep.CANDLE, beyond.stage)
        assertEquals(PaperTier.THICK, beyond.tier)
        assertTrue(host.isOverRange(STEP_LAYERS_MAX + 1))
    }

    @Test
    fun `阶次前进判定为编号变大`() {
        assertTrue(host.advanced(1, 5))
        assertFalse(host.advanced(5, 1))
        assertFalse(host.advanced(3, 3))
    }

    @Test
    fun `汇总阶次条数可逐条核对`() {
        val results = host.classifyAll(listOf(0, 1, 2, 4, 6, 7))
        assertEquals(1, stats.countStage(results, PasteStep.SPLIT))
        assertEquals(2, stats.countStage(results, PasteStep.FRAME))
        assertEquals(1, stats.countStage(results, PasteStep.PASTE))
        assertEquals(1, stats.countStage(results, PasteStep.PAINT))
        assertEquals(1, stats.countStage(results, PasteStep.CANDLE))
    }

    @Test
    fun `同层数重复分阶结果一致幂等`() {
        val a = host.classify(4)
        val b = host.classify(4)
        assertEquals(a.stage, b.stage)
        assertEquals(a.tier, b.tier)
        assertEquals(a.onBoundary, b.onBoundary)
    }

    @Test
    fun `plan flow and next stage`() {
        val mid = host.plan(3)
        assertEquals(PasteStep.PASTE, mid.current)
        assertEquals(PasteStep.PAINT, mid.next)
        assertEquals(listOf(PasteStep.PAINT, PasteStep.CANDLE), mid.remaining)
        assertFalse(mid.done)

        val done = host.plan(7)
        assertTrue(done.done)
        assertEquals(null, done.next)
        assertTrue(done.remaining.isEmpty())

        // why：plan(1) 当前阶为 FRAME（层数 1≤边界2，PaperPasteStepHost.kt L42），next 取序号大于 FRAME 的第一阶 PASTE（L111-114）；旧值为旧主件行为。
        assertEquals(PasteStep.PASTE, host.nextStage(1))
        assertEquals(listOf(PasteStep.SPLIT, PasteStep.FRAME, PasteStep.PASTE, PasteStep.PAINT, PasteStep.CANDLE), host.flowOrder())
        assertEquals(4, host.gapBetween(PasteStep.SPLIT, PasteStep.CANDLE))
    }

    @Test
    fun `helpers boundaries ranges tiers`() {
        val table = host.boundaryTable()
        assertEquals(listOf(2, 4, 6), table.map { it.value })
        assertTrue(host.isBoundaryLayer(2))
        assertFalse(host.isBoundaryLayer(3))
        assertEquals(IntRange(1, 2), host.layerRangeOf(PasteStep.FRAME))
        assertEquals(4, host.tierRank(PaperTier.THICK))
        assertTrue(host.reachedStage(5, PasteStep.PAINT))
        assertFalse(host.reachedStage(3, PasteStep.PAINT))

        val later = host.laterStage(host.classify(1), host.classify(7))
        assertEquals(PasteStep.CANDLE, later.stage)
        assertEquals(8, host.suggestLayers(PasteStep.CANDLE))
        assertEquals(5, host.stageInfos().size)
    }
}
