package io.legado.app.core.host.latticeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 双权重排序包测试：排序正例、两套方案切换、TopK 截断、贡献分解、
// 空态/非法入参、幂等与同分兜底。只用 JUnit4 断言。

class LatticeWeightHostTest {

    private fun host() = LatticeWeightHost()

    @Test
    fun `均衡方案按总分降序`() {
        val h = host()
        val candidates = listOf(
            LatticeWeightCandidate("A", 0.90, 5),
            LatticeWeightCandidate("B", 0.20, 1)
        )
        val report = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 10)
        assertEquals(LatticeWeightErr.OK, report.err)
        assertEquals("A", report.entries.first().candidateId)
    }

    @Test
    fun `遮蔽优先方案与均衡方案名次互换`() {
        val h = host()
        // X 高遮蔽低用材，Y 低遮蔽高用材
        val candidates = listOf(
            LatticeWeightCandidate("X", 0.90, 1),
            LatticeWeightCandidate("Y", 0.30, 5)
        )
        val balanced = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 10)
        val first = h.buildReport(candidates, LatticeWeightScheme.OCCLUSION_FIRST, 10)
        assertEquals("Y", balanced.entries.first().candidateId)
        assertEquals("X", first.entries.first().candidateId)
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val h = host()
        val candidates = listOf(
            LatticeWeightCandidate("A", 0.80, 4),
            LatticeWeightCandidate("B", 0.70, 4),
            LatticeWeightCandidate("C", 0.60, 3),
            LatticeWeightCandidate("D", 0.50, 3)
        )
        val report = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 2)
        assertEquals(2, report.entries.size)
        assertEquals(1, report.entries.first().rank)
    }

    @Test
    fun `贡献分解两段份额之和为一`() {
        val h = host()
        val breakdown = h.score(
            LatticeWeightCandidate("A", 0.60, 3),
            LatticeWeightScheme.BALANCED
        )
        assertEquals(1.0, breakdown.occlusionShare + breakdown.materialShare, 1.0e-9)
    }

    @Test
    fun `加权遮蔽段等于权重乘遮蔽原始分`() {
        val h = host()
        val scheme = LatticeWeightScheme.OCCLUSION_FIRST
        val breakdown = h.score(LatticeWeightCandidate("A", 0.80, 2), scheme)
        assertEquals(scheme.occlusionWeight * 0.80, breakdown.weightedOcclusion, 1.0e-9)
    }

    @Test
    fun `空候选列表返回空报告不抛异常`() {
        val h = host()
        val state = h.rank(emptyList(), LatticeWeightScheme.BALANCED, 5)
        assertTrue(state is LatticeWeightState.Failed)
        assertEquals(LatticeWeightErr.EMPTY_CANDIDATES, (state as LatticeWeightState.Failed).err)
    }

    @Test
    fun `单候选入榜名次为一`() {
        val h = host()
        val report = h.buildReport(
            listOf(LatticeWeightCandidate("S", 0.5, 3)),
            LatticeWeightScheme.BALANCED,
            3
        )
        assertEquals(1, report.entries.size)
        assertEquals(1, report.entries.first().rank)
    }

    @Test
    fun `遮蔽比为 NaN 的候选计入非法并跳过`() {
        val h = host()
        val report = h.buildReport(
            listOf(
                LatticeWeightCandidate("Bad", Double.NaN, 3),
                LatticeWeightCandidate("Good", 0.5, 3)
            ),
            LatticeWeightScheme.BALANCED,
            10
        )
        assertEquals(1, report.invalidCount)
        assertEquals(1, report.validCount)
        assertEquals("Good", report.entries.first().candidateId)
    }

    @Test
    fun `用材等级为零判非法`() {
        val h = host()
        assertTrue(!h.isValid(LatticeWeightCandidate("X", 0.5, 0)))
    }

    @Test
    fun `用材等级超五判非法`() {
        val h = host()
        assertTrue(!h.isValid(LatticeWeightCandidate("X", 0.5, 6)))
    }

    @Test
    fun `遮蔽比超一判非法`() {
        val h = host()
        assertTrue(!h.isValid(LatticeWeightCandidate("X", 1.2, 3)))
    }

    @Test
    fun `同一批候选复算报告幂等一致`() {
        val h = host()
        val candidates = listOf(
            LatticeWeightCandidate("A", 0.7, 4),
            LatticeWeightCandidate("B", 0.4, 2)
        )
        val first = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 3)
        val second = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 3)
        assertEquals(first, second)
    }

    @Test
    fun `切换方案后同一候选总分改变`() {
        val h = host()
        val candidate = LatticeWeightCandidate("A", 0.9, 1)
        val balanced = h.score(candidate, LatticeWeightScheme.BALANCED).total
        val first = h.score(candidate, LatticeWeightScheme.OCCLUSION_FIRST).total
        assertTrue(first > balanced)
    }

    @Test
    fun `同分按标识升序兜底`() {
        val h = host()
        val candidates = listOf(
            LatticeWeightCandidate("b", 0.5, 3),
            LatticeWeightCandidate("a", 0.5, 3)
        )
        val report = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 10)
        assertEquals("a", report.entries.first().candidateId)
    }

    @Test
    fun `TopK 大于候选数时返回全部`() {
        val h = host()
        val candidates = listOf(
            LatticeWeightCandidate("A", 0.6, 3),
            LatticeWeightCandidate("B", 0.4, 2)
        )
        val report = h.buildReport(candidates, LatticeWeightScheme.BALANCED, 100)
        assertEquals(2, report.entries.size)
    }

    @Test
    fun `空态统计快照等于基准空值`() {
        val recorder = LatticeWeightStatsRecorder()
        assertEquals(LatticeWeightStats.Empty, recorder.snapshot())
    }

    @Test
    fun `统计折叠候选与方案次数`() {
        val recorder = LatticeWeightStatsRecorder()
        val h = host()
        val report = h.buildReport(
            listOf(
                LatticeWeightCandidate("A", 0.8, 5),
                LatticeWeightCandidate("Bad", 2.0, 3)
            ),
            LatticeWeightScheme.OCCLUSION_FIRST,
            2
        )
        recorder.recordReport(report)
        val stats = recorder.snapshot()
        assertEquals(2, stats.candidatesSeen)
        assertEquals(1, stats.rankedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.schemeFirst)
        assertEquals(1, stats.topKServed)
    }

    @Test
    fun `用材归一一级得零分五级得满分`() {
        val h = host()
        assertEquals(0.0, h.materialScore(1), 1.0e-9)
        assertEquals(1.0, h.materialScore(5), 1.0e-9)
    }
}
