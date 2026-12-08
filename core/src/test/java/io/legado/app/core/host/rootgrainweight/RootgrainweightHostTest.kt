package io.legado.app.core.host.rootgrainweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正常排序、两档方案切换、TopK、贡献分解、空态与脏数据兜底。
 */
class RootgrainweightHostTest {

    private val host = RootgrainweightHost()
    private val statsHost = RootgrainweightStatsHost()

    private fun sample() = listOf(
        RootgrainweightPiece("a", 100.0, 6.0),
        RootgrainweightPiece("b", 40.0, 10.0),
        RootgrainweightPiece("c", 70.0, 3.0)
    )

    @Test
    fun `正常批次返回有效排序报告`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        assertEquals(RootgrainweightCode.OK, report.code)
        assertEquals(3, report.total)
        assertEquals(3, report.ranks.size)
    }

    @Test
    fun `名次从一连续编号`() {
        val report = host.rank(sample(), RootgrainweightScheme.AREA_FIRST)
        assertEquals(listOf(1, 2, 3), report.ranks.map { it.rank })
    }

    @Test
    fun `面积优先档把大料主件排前`() {
        val report = host.rank(sample(), RootgrainweightScheme.AREA_FIRST)
        assertEquals("a", report.ranks.first().id)
    }

    @Test
    fun `两套方案排序结果可切换且口径不同`() {
        val balanced = host.rank(sample(), RootgrainweightScheme.BALANCED)
        val areaFirst = host.rank(sample(), RootgrainweightScheme.AREA_FIRST)
        assertTrue(balanced.ranks.map { it.id } != areaFirst.ranks.map { it.id })
    }

    @Test
    fun `TopK 截断到指定件数`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        val top = host.topK(report.ranks, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `空批次返回空错误码`() {
        val report = host.rank(emptyList(), RootgrainweightScheme.BALANCED)
        assertEquals(RootgrainweightCode.ERR_EMPTY, report.code)
        assertTrue(report.ranks.isEmpty())
    }

    @Test
    fun `负面积返回单件错误码`() {
        val report = host.rank(
            listOf(RootgrainweightPiece("x", -5.0, 2.0)),
            RootgrainweightScheme.BALANCED
        )
        assertEquals(RootgrainweightCode.ERR_PIECE, report.code)
    }

    @Test
    fun `NaN 工时返回单件错误码`() {
        val report = host.rank(
            listOf(RootgrainweightPiece("x", 20.0, Double.NaN)),
            RootgrainweightScheme.BALANCED
        )
        assertEquals(RootgrainweightCode.ERR_PIECE, report.code)
    }

    @Test
    fun `空编号返回单件错误码`() {
        val report = host.rank(
            listOf(RootgrainweightPiece("  ", 20.0, 2.0)),
            RootgrainweightScheme.BALANCED
        )
        assertEquals(RootgrainweightCode.ERR_PIECE, report.code)
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        assertTrue(statsHost.shareBalanceOk(report.ranks))
    }

    @Test
    fun `归一化分值落在零到一之间`() {
        val report = host.rank(sample(), RootgrainweightScheme.AREA_FIRST)
        assertTrue(report.ranks.all { it.normArea in 0.0..1.0 })
        assertTrue(report.ranks.all { it.normHours in 0.0..1.0 })
    }

    @Test
    fun `空批次汇总返回零结构`() {
        val report = host.rank(emptyList(), RootgrainweightScheme.BALANCED)
        val s = statsHost.summarize(report)
        assertEquals(0, s.total)
        assertEquals(0.0, s.avgScore, 1e-12)
    }

    @Test
    fun `汇总给出得分区间与贡献均值`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        val s = statsHost.summarize(report)
        assertEquals(3, s.total)
        assertTrue(s.maxScore >= s.minScore)
        assertTrue(s.avgAreaShare in 0.0..1.0)
        assertTrue(s.avgHourShare in 0.0..1.0)
    }

    @Test
    fun `同分时按编号升序保证确定`() {
        val pieces = listOf(
            RootgrainweightPiece("b", 10.0, 10.0),
            RootgrainweightPiece("a", 10.0, 10.0)
        )
        val report = host.rank(pieces, RootgrainweightScheme.BALANCED)
        assertEquals("a", report.ranks[0].id)
        assertEquals("b", report.ranks[1].id)
    }

    @Test
    fun `全同值批次归一化不除零`() {
        val pieces = listOf(
            RootgrainweightPiece("x", 30.0, 4.0),
            RootgrainweightPiece("y", 30.0, 4.0)
        )
        val report = host.rank(pieces, RootgrainweightScheme.BALANCED)
        assertEquals(RootgrainweightCode.OK, report.code)
        assertTrue(report.ranks.all { it.normArea == 0.5 })
    }

    @Test
    fun `同一批次两次排序结果一致幂等`() {
        val first = host.rank(sample(), RootgrainweightScheme.BALANCED)
        val second = host.rank(sample(), RootgrainweightScheme.BALANCED)
        assertEquals(first.ranks.map { it.id }, second.ranks.map { it.id })
    }

    @Test
    fun `名次表得分单调不降序`() {
        val report = host.rank(sample(), RootgrainweightScheme.AREA_FIRST)
        assertTrue(statsHost.orderMonotonic(report.ranks))
    }

    @Test
    fun `TopK 非正返回空列表`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        assertTrue(host.topK(report.ranks, 0).isEmpty())
    }

    @Test
    fun `两套方案权重和均为一`() {
        assertTrue(kotlin.math.abs(RootgrainweightScheme.BALANCED.weightSum() - 1.0) < 1e-12)
        assertTrue(kotlin.math.abs(RootgrainweightScheme.AREA_FIRST.weightSum() - 1.0) < 1e-12)
    }

    @Test
    fun `zero area and hours sit on lower bound and stay valid`() {
        val report = host.rank(
            listOf(RootgrainweightPiece("z", 0.0, 0.0)),
            RootgrainweightScheme.BALANCED
        )
        assertEquals(RootgrainweightCode.OK, report.code)
        assertEquals(1, report.ranks.size)
    }

    @Test
    fun `topK beyond length returns full list`() {
        val report = host.rank(sample(), RootgrainweightScheme.BALANCED)
        val top = host.topK(report.ranks, 99)
        assertEquals(3, top.size)
    }
}
