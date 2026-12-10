package io.legado.app.core.host.draftratioweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * draftratioweight 双权重排序单测（JUnit4）。
 * 覆盖正常排序、TopK、贡献分解、两套方案切换、非法剔除、空态与幂等。
 */
class DraftRatioWeightHostTest {

    private val host = DraftRatioWeightHost()
    private val stats = DraftRatioWeightStats()

    private fun fixture(): List<YarnBatch> = listOf(
        YarnBatch("A", 10.0, 0.10),
        YarnBatch("B", 8.0, 0.30),
        YarnBatch("C", 12.0, 0.05)
    )

    @Test
    fun `高产低断纱批次排在首位`() {
        val ranked = host.rankAll(fixture(), Scheme.BALANCED)
        assertEquals("C", ranked.first().batchId)
        assertEquals(1, ranked.first().rank)
    }

    @Test
    fun `均衡方案得分落在零到一之间`() {
        val ranked = host.rankAll(fixture(), Scheme.BALANCED)
        ranked.forEach { assertTrue(it.score in 0.0..1.0) }
    }

    @Test
    fun `断纱优先方案可切换且结果非空`() {
        val ranked = host.rankAll(fixture(), Scheme.BREAK_FIRST)
        assertEquals(3, ranked.size)
        assertEquals(Scheme.BREAK_FIRST, ranked.first().scheme)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val top = host.topK(fixture(), 2, Scheme.BALANCED)
        assertEquals(2, top.size)
        assertEquals(1, top.first().rank)
    }

    @Test
    fun `每条结果两段贡献占比之和接近一`() {
        val ranked = host.rankAll(fixture(), Scheme.BALANCED)
        ranked.forEach {
            assertTrue(Math.abs(it.contributionTotal - 1.0) < 1e-9)
        }
    }

    @Test
    fun `空批排序返回空表`() {
        assertTrue(host.rankAll(emptyList(), Scheme.BALANCED).isEmpty())
        assertTrue(host.topK(emptyList(), 3, Scheme.BREAK_FIRST).isEmpty())
    }

    @Test
    fun `负出纱量批次被剔除`() {
        val batches = fixture() + YarnBatch("D", -2.0, 0.2)
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertEquals(3, ranked.size)
        assertTrue(ranked.none { it.batchId == "D" })
    }

    @Test
    fun `断纱率超一被剔除`() {
        val batches = fixture() + YarnBatch("E", 6.0, 1.5)
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertTrue(ranked.none { it.batchId == "E" })
    }

    @Test
    fun `负断纱率被剔除`() {
        val batches = fixture() + YarnBatch("F", 6.0, -0.1)
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertTrue(ranked.none { it.batchId == "F" })
    }

    @Test
    fun `NaN 出纱量被剔除`() {
        val batches = fixture() + YarnBatch("G", Double.NaN, 0.2)
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertTrue(ranked.none { it.batchId == "G" })
    }

    @Test
    fun `空批号批次被剔除`() {
        val batches = fixture() + YarnBatch("  ", 6.0, 0.2)
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertEquals(3, ranked.size)
    }

    @Test
    fun `同一批数据重复排序批号序列一致幂等`() {
        val first = host.rankAll(fixture(), Scheme.BALANCED).map { it.batchId }
        val second = host.rankAll(fixture(), Scheme.BALANCED).map { it.batchId }
        assertEquals(first, second)
    }

    @Test
    fun `全部零出纱得分归零且占比不除零`() {
        val batches = listOf(YarnBatch("X", 0.0, 0.0), YarnBatch("Y", 0.0, 0.0))
        val ranked = host.rankAll(batches, Scheme.BREAK_FIRST)
        ranked.forEach {
            assertEquals(0.0, it.score, 1e-12)
            assertEquals(0.0, it.outShare, 1e-12)
            assertEquals(0.0, it.breakShare, 1e-12)
        }
    }

    @Test
    fun `汇总剔除计数与总条数对齐`() {
        val batches = fixture() + YarnBatch("D", -2.0, 0.2) + YarnBatch("E", 6.0, 1.5)
        val summary = stats.summarize(batches, Scheme.BALANCED)
        assertEquals(5, summary.totalCount)
        assertEquals(3, summary.validCount)
        assertEquals(2, summary.rejectedCount)
    }

    @Test
    fun `剔除原因分布按码计数`() {
        val batches = listOf(
            YarnBatch("D", -2.0, 0.2),
            YarnBatch("E", 6.0, 1.5),
            YarnBatch(" ", 6.0, 0.2)
        )
        val breakdown = stats.rejectBreakdown(batches)
        assertEquals(1, breakdown[RankConst.CODE_OUTPUT_BAD])
        assertEquals(1, breakdown[RankConst.CODE_BREAK_BAD])
        assertEquals(1, breakdown[RankConst.CODE_ID_BAD])
    }

    @Test
    fun `两套方案头名对比表可复现`() {
        val switch = stats.schemeSwitchTop(fixture())
        assertEquals(2, switch.size)
        assertTrue(switch.containsKey(Scheme.BALANCED.label))
        assertTrue(switch.containsKey(Scheme.BREAK_FIRST.label))
    }

    @Test
    fun `同分出纱量按批号升序稳定排列`() {
        val batches = listOf(YarnBatch("Z", 5.0, 0.2), YarnBatch("A", 5.0, 0.2))
        val ranked = host.rankAll(batches, Scheme.BALANCED)
        assertEquals("A", ranked.first().batchId)
        assertEquals("Z", ranked.last().batchId)
    }

    @Test
    fun `最偏出纱段批次在正常批上可定位`() {
        val driven = stats.mostOutputDriven(fixture(), Scheme.BREAK_FIRST)
        assertTrue(driven != null)
        assertTrue(driven!!.outShare >= 0.0)
    }

    @Test
    fun `剔除原因码按分支取确定值`() {
        assertEquals(RankConst.CODE_ID_BAD, host.rejectCode(YarnBatch(" ", 6.0, 0.2)))
        assertEquals(RankConst.CODE_OUTPUT_BAD, host.rejectCode(YarnBatch("D", -2.0, 0.2)))
        assertEquals(RankConst.CODE_BREAK_BAD, host.rejectCode(YarnBatch("E", 6.0, 1.5)))
    }

    @Test
    fun `归一化基准为零时不除零`() {
        assertEquals(0.0, host.normalizeOutput(5.0, 0.0), 1e-12)
        assertEquals(1.0, host.normalizeKeepBreak(0.0, 0.0), 1e-12)
    }

    @Test
    fun `TopK 零与超长按口径回退`() {
        assertTrue(host.topK(fixture(), 0, Scheme.BALANCED).isEmpty())
        assertEquals(3, host.topK(fixture(), 10, Scheme.BALANCED).size)
    }
}
