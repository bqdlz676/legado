package io.legado.app.core.host.bargeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 船队排序包测试：覆盖两套权重、TopK 截断、贡献分解、边界（0/同值/极大/极小/NaN/负）、幂等与统计。
class BargeWeightHostTest {

    private val host = BargeWeightHost()

    private fun sampleFleet() = listOf(
        BargeVessel("v1", cargo = 100.0, voyage = 10.0),
        BargeVessel("v2", cargo = 50.0, voyage = 90.0),
        BargeVessel("v3", cargo = 80.0, voyage = 50.0)
    )

    @Test
    fun `均衡方案榜首为航程载重兼顾的船`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        assertEquals("v3", res.value.topK.first().vesselId)
    }

    @Test
    fun `载重优先方案榜首为载重最高的船`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.CARGO_FIRST, 3) as BargeWeightResult.Success
        assertEquals("v1", res.value.topK.first().vesselId)
    }

    @Test
    fun `TopK 截断为指定条数`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 2) as BargeWeightResult.Success
        assertEquals(2, res.value.topK.size)
        assertEquals(3, res.value.scores.size)
    }

    @Test
    fun `贡献分解两项之和等于总分`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        for (score in res.value.scores) {
            assertEquals(score.totalScore, score.cargoContrib + score.voyageContrib, 1e-9)
        }
    }

    @Test
    fun `全同值船队归一化为零分且不崩溃`() {
        val fleet = listOf(
            BargeVessel("a", 40.0, 40.0),
            BargeVessel("b", 40.0, 40.0)
        )
        val res = host.rank(fleet, BargeWeightScheme.BALANCED, 2) as BargeWeightResult.Success
        assertTrue(res.value.scores.all { it.totalScore == 0.0 })
    }

    @Test
    fun `空船队返回 E_EMPTY`() {
        val res = host.rank(emptyList(), BargeWeightScheme.BALANCED, 3)
        assertEquals(BargeWeightError.E_EMPTY, (res as BargeWeightResult.Failure).code)
    }

    @Test
    fun `载重 NaN 返回 E_NAN`() {
        val fleet = listOf(BargeVessel("x", Double.NaN, 20.0))
        val res = host.rank(fleet, BargeWeightScheme.BALANCED, 3)
        assertEquals(BargeWeightError.E_NAN, (res as BargeWeightResult.Failure).code)
    }

    @Test
    fun `航程负值返回 E_NEGATIVE`() {
        val fleet = listOf(BargeVessel("x", 20.0, -5.0))
        val res = host.rank(fleet, BargeWeightScheme.BALANCED, 3)
        assertEquals(BargeWeightError.E_NEGATIVE, (res as BargeWeightResult.Failure).code)
    }

    @Test
    fun `同一船队两次排序名次一致即幂等`() {
        val first = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        val second = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        assertEquals(
            first.value.scores.map { it.vesselId },
            second.value.scores.map { it.vesselId }
        )
    }

    @Test
    fun `并列时按原序号兜底次序稳定`() {
        val fleet = listOf(
            BargeVessel("z", 10.0, 10.0),
            BargeVessel("a", 10.0, 10.0)
        )
        val res = host.rank(fleet, BargeWeightScheme.BALANCED, 2) as BargeWeightResult.Success
        assertEquals("z", res.value.topK[0].vesselId)
        assertEquals("a", res.value.topK[1].vesselId)
    }

    @Test
    fun `极小运力值不崩溃`() {
        val fleet = listOf(
            BargeVessel("s1", 1.0e-9, 1.0e-9),
            BargeVessel("s2", 2.0e-9, 2.0e-9)
        )
        val res = host.rank(fleet, BargeWeightScheme.BALANCED, 2)
        assertTrue(res is BargeWeightResult.Success)
    }

    @Test
    fun `极大运力值归一化不溢出`() {
        val fleet = listOf(
            BargeVessel("h1", 1.0e9, 1.0e9),
            BargeVessel("h2", 2.0e9, 2.0e9)
        )
        val res = host.rank(fleet, BargeWeightScheme.CARGO_FIRST, 2) as BargeWeightResult.Success
        assertTrue(res.value.scores.all { it.totalScore in 0.0..1.0 })
    }

    @Test
    fun `两套权重方案均可跑出结果`() {
        val both = host.compareSchemes(sampleFleet())
        assertEquals(2, both.size)
        assertTrue(both.values.all { it is BargeWeightResult.Success })
    }

    @Test
    fun `统计平均得分非负且榜首标识正确`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        val stats = BargeWeightStatsHost().summarize(res.value)
        assertEquals(3, stats.total)
        assertTrue(stats.avgScore >= 0.0)
        assertEquals(res.value.topK.first().vesselId, stats.winnerId)
    }

    @Test
    fun `前列成员判定成立`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 2) as BargeWeightResult.Success
        val statsHost = BargeWeightStatsHost()
        assertTrue(statsHost.inTopK(res.value, res.value.topK.first().vesselId))
    }

    @Test
    fun `TopK 超过船队规模时取全量`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 10) as BargeWeightResult.Success
        assertEquals(3, res.value.topK.size)
    }

    @Test
    fun `winner leader margin and tie group settle on scores`() {
        val res = host.rank(sampleFleet(), BargeWeightScheme.BALANCED, 3) as BargeWeightResult.Success
        assertEquals("v3", host.winner(res.value)!!.vesselId)
        assertEquals(0.05, host.winnerMargin(res.value), 1e-9)
        assertEquals(1, host.tieGroupSize(res.value))
    }

    @Test
    fun `both schemes balance to unit weight`() {
        assertTrue(host.schemeIsBalanced(BargeWeightScheme.BALANCED))
        assertTrue(host.schemeIsBalanced(BargeWeightScheme.CARGO_FIRST))
    }
}
