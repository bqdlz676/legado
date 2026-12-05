package io.legado.app.core.text.layout.rebalance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 孤行回拨与末页均分单测。
 * 纯 JVM 夹具，不读资产、不联网、不依赖 core 既有兄弟包。
 */
class RebalanceTest {

    private fun page(capacity: Int, vararg paras: Int): RebalancePage =
        RebalancePage(capacity, paras.toMutableList())

    /** ① isFull / spare 计算：未满留余量，已满余量为零，超满余量夹到零。 */
    @Test
    fun `fill full and spare arithmetic`() {
        val half = PageFill(linesUsed = 6, linesCapacity = 10, firstPara = 0, lastPara = 0)
        assertFalse(half.invalid)
        assertFalse(half.isFull)
        assertEquals(4, half.spare)

        val full = PageFill(linesUsed = 10, linesCapacity = 10, firstPara = 0, lastPara = 0)
        assertTrue(full.isFull)
        assertEquals(0, full.spare)

        val over = PageFill(linesUsed = 12, linesCapacity = 10, firstPara = 0, lastPara = 0)
        assertTrue(over.isFull)
        assertEquals(0, over.spare)
    }

    /** ② capacity <=0 判 invalid：不抛，isFull 为假、余量记零。 */
    @Test
    fun `non positive capacity is invalid without throwing`() {
        val zero = PageFill(linesUsed = 3, linesCapacity = 0, firstPara = 1, lastPara = 1)
        assertTrue(zero.invalid)
        assertFalse(zero.isFull)
        assertEquals(0, zero.spare)

        val neg = PageFill(linesUsed = 3, linesCapacity = -3, firstPara = 1, lastPara = 1)
        assertTrue(neg.invalid)
        assertFalse(neg.isFull)
        assertEquals(0, neg.spare)
    }

    /** ③ 孤行页被正确识别：页尾单挂一段一行，返回页序号与所属段。 */
    @Test
    fun `orphan page detected with page index and paragraph`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 0),
            page(10, 1, 1, 1, 1, 1, 1),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 2)
        assertEquals(1, hits.size)
        val hit = hits.first()
        assertEquals(1, hit.pageIndex)
        assertEquals(0, hit.paraId)
        assertEquals(1, hit.tailLines)
        assertFalse(hit.clamped)
    }

    /** ④ minTailLines <1 回落默认 2 并标 clamped。 */
    @Test
    fun `tail threshold below one clamps to default and flags`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 0),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 0)
        assertEquals(1, hits.size)
        assertTrue(hits.first().clamped)
        assertEquals(OrphanProbe.DEFAULT_MIN_TAIL, hits.first().minTailLines)

        val negHits = OrphanProbe.probe(pages, minTailLines = -5)
        assertTrue(negHits.first().clamped)
        assertEquals(2, negHits.first().minTailLines)
    }

    /** ⑤ 回拨后孤行页行数上升：同段首行足额拉回。 */
    @Test
    fun `pull back raises orphan page line count`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 0),
            page(10, 0, 0, 0, 1, 1, 1, 1, 1),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 2)
        val pulls = PullBack.pullBack(pages, hits, maxPullLines = 3)
        assertEquals(1, pulls.size)
        assertEquals(PullStatus.FILLED, pulls.first().status)
        assertEquals(3, pulls.first().linesPulled)
        assertEquals(4, pages[1].fill.linesUsed)
        assertEquals(5, pages[2].fill.linesUsed)
    }

    /** ⑥ 可拉量超限只拉一部分，标 partial。 */
    @Test
    fun `partial pull when source can spare only some`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 0),
            page(10, 0, 1, 1),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 2)
        val pulls = PullBack.pullBack(pages, hits, maxPullLines = 3)
        assertEquals(1, pulls.size)
        val pull = pulls.first()
        assertEquals(PullStatus.PARTIAL, pull.status)
        assertEquals(1, pull.linesPulled)
        assertEquals(2, pages[1].fill.linesUsed)
        assertEquals(2, pages[2].fill.linesUsed)
    }

    /** ⑦ 下一页仅挂该段时标 stuck，一行不动。 */
    @Test
    fun `stuck when next page holds only that paragraph`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 0),
            page(10, 0, 0, 0, 0),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 2)
        val pulls = PullBack.pullBack(pages, hits, maxPullLines = 3)
        assertEquals(1, pulls.size)
        assertEquals(PullStatus.STUCK, pulls.first().status)
        assertEquals(0, pulls.first().linesPulled)
        assertEquals(1, pages[1].fill.linesUsed)
        assertEquals(4, pages[2].fill.linesUsed)
    }

    /** ⑧ 末页过薄被均摊后行数上升：前序各让一行补齐阈值。 */
    @Test
    fun `even tail raises thin last page`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 1, 1, 1, 1, 1, 1, 1, 1, 1),
            page(10, 2, 2, 2, 2, 2, 2, 2, 2, 2),
            page(10, 3, 3),
        )
        val result = EvenTail.evenTail(pages, tailAvgMin = 5)
        assertEquals(TailStatus.BALANCED, result.status)
        assertEquals(2, result.beforeLines)
        assertEquals(5, result.afterLines)
        assertEquals(listOf(2, 1, 0), result.yieldedPages)
        assertEquals(5, pages[3].fill.linesUsed)
        assertEquals(8, pages[0].fill.linesUsed)
    }

    /** ⑨ 均摊后仍薄标 thin：凑不齐则整批不动，如实报告不改写。 */
    @Test
    fun `thin reported untouched when deficit cannot be met`() {
        val pages = listOf(
            page(10, 0, 0, 0),
            page(10, 1, 1),
        )
        val result = EvenTail.evenTail(pages, tailAvgMin = 5)
        assertEquals(TailStatus.THIN, result.status)
        assertEquals(2, result.beforeLines)
        assertEquals(2, result.afterLines)
        assertTrue(result.yieldedPages.isEmpty())
        assertEquals(2, pages[1].fill.linesUsed)
        assertEquals(3, pages[0].fill.linesUsed)
    }

    /** ⑩ 统计与输入一致：各计数器逐一对得上一轮探针/回拨/均摊结果。 */
    @Test
    fun `stats match inputs`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(0, 1, 1),
            page(10, 2),
            page(10, 2, 3, 3),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 0)
        val pulls = PullBack.pullBack(pages, hits, maxPullLines = 3)
        val even = EvenTail.evenTail(pages, tailAvgMin = 6)
        val stats = RebalanceStats.of(pages, hits, pulls, even)

        assertEquals(4, stats.pageCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.partialCount)
        assertEquals(0, stats.stuckCount)
        assertEquals(1, stats.thinCount)
        assertEquals(1, stats.totalPulledLines)
        assertEquals(2, stats.tailLinesBefore)
        assertEquals(2, stats.tailLinesAfter)
    }

    /** ⑪ 无孤行时不做任何改动：探针空、回拨空、页表行数不变。 */
    @Test
    fun `no mutation when there is no orphan`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1),
        )
        val hits = OrphanProbe.probe(pages, minTailLines = 2)
        assertTrue(hits.isEmpty())
        val pulls = PullBack.pullBack(pages, hits, maxPullLines = 3)
        assertTrue(pulls.isEmpty())
        assertEquals(10, pages[0].fill.linesUsed)
        assertEquals(10, pages[1].fill.linesUsed)

        val even = EvenTail.evenTail(pages, tailAvgMin = 5)
        assertEquals(TailStatus.BALANCED, even.status)
        assertEquals(10, pages[1].fill.linesUsed)
    }

    /** ⑫ 无效页与空页探针跳过；空输入不抛。 */
    @Test
    fun `invalid and empty pages skipped on empty input safe`() {
        val pages = listOf(
            page(0, 1, 1),
            RebalancePage(10),
            page(10, 2, 2, 2),
        )
        assertTrue(OrphanProbe.probe(pages, minTailLines = 2).isEmpty())
        assertTrue(OrphanProbe.probe(emptyList(), minTailLines = 2).isEmpty())
    }

    /** ⑬ 末页本就达标：直接 BALANCED，不找捐献页。 */
    @Test
    fun `already thick tail stays balanced`() {
        val pages = listOf(
            page(10, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            page(10, 1, 1, 1, 1, 1, 1, 1),
        )
        val result = EvenTail.evenTail(pages, tailAvgMin = 5)
        assertEquals(TailStatus.BALANCED, result.status)
        assertTrue(result.yieldedPages.isEmpty())
        assertEquals(7, pages[1].fill.linesUsed)
    }
}
