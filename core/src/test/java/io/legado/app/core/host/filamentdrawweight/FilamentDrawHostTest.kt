package io.legado.app.core.host.filamentdrawweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案切换、TopK、贡献分解、空批、NaN 与负值入参。
 */
class FilamentDrawHostTest {

    private fun entries() = listOf(
        FilamentDrawEntry("A", 80.0, 10.0),
        FilamentDrawEntry("B", 60.0, 5.0),
        FilamentDrawEntry("C", 90.0, 30.0)
    )

    @Test
    fun `均衡方案高出丝低断头批次居首`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        assertEquals(FilamentDrawStats.OK, stats.errorCode)
        assertEquals("A", stats.rows.first().batchId)
    }

    @Test
    fun `断头优先方案方案标记原样回传`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BREAK_FIRST, 3)
        assertEquals("断头优先", stats.schemeUsed.label)
    }

    @Test
    fun `TopK 截取前两名`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 2)
        assertEquals(2, stats.topK.size)
        assertEquals(stats.rows[0].batchId, stats.topK[0].batchId)
        assertEquals(stats.rows[1].batchId, stats.topK[1].batchId)
    }

    @Test
    fun `K 超过批长按整批取`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 99)
        assertEquals(3, stats.topK.size)
    }

    @Test
    fun `逐条出丝段与断头段占比之和为一`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        stats.rows.forEach {
            assertEquals(1.0, it.drawShare + it.breakShare, 1e-9)
            assertTrue(it.drawShare in 0.0..1.0)
            assertTrue(it.breakShare in 0.0..1.0)
        }
    }

    @Test
    fun `两次排序结果一致 幂等`() {
        val first = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        val second = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        assertEquals(first.rows.map { it.batchId }, second.rows.map { it.batchId })
    }

    @Test
    fun `空批次退回空错误码`() {
        val stats = FilamentDrawHost.rank(
            emptyList(),
            FilamentDrawScheme.BALANCED,
            3
        )
        assertEquals(FilamentDrawStats.ERR_EMPTY, stats.errorCode)
        assertTrue(stats.rows.isEmpty())
    }

    @Test
    fun `全批指标相同归一化为中性零点五`() {
        val same = listOf(
            FilamentDrawEntry("X", 50.0, 10.0),
            FilamentDrawEntry("Y", 50.0, 10.0)
        )
        val stats = FilamentDrawHost.rank(same, FilamentDrawScheme.BALANCED, 2)
        assertEquals(0.5, stats.rows[0].drawShare, 1e-9)
        assertEquals(0.5, stats.rows[0].breakShare, 1e-9)
    }

    @Test
    fun `含 NaN 指标退回非数值错误码`() {
        val bad = listOf(FilamentDrawEntry("A", Double.NaN, 10.0))
        val stats = FilamentDrawHost.rank(bad, FilamentDrawScheme.BALANCED, 1)
        assertEquals(FilamentDrawStats.ERR_NON_FINITE, stats.errorCode)
    }

    @Test
    fun `K 为零返回空 TopK`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 0)
        assertTrue(stats.topK.isEmpty())
    }

    @Test
    fun `高出丝率批次排在低出丝率之前`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        val a = stats.rows.first { it.batchId == "A" }
        val b = stats.rows.first { it.batchId == "B" }
        assertTrue(a.score > b.score)
    }

    @Test
    fun `高断头率批次被扣分`() {
        val balanced = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        val c = balanced.rows.first { it.batchId == "C" }
        assertTrue(c.score < 0.5)
    }

    @Test
    fun `总分落在负一到一区间`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BREAK_FIRST, 3)
        stats.rows.forEach {
            assertTrue(it.score >= -1.0 - 1e-9)
            assertTrue(it.score <= 1.0 + 1e-9)
        }
    }

    @Test
    fun `单批次名次为一`() {
        val single = listOf(FilamentDrawEntry("Z", 70.0, 8.0))
        val stats = FilamentDrawHost.rank(single, FilamentDrawScheme.BALANCED, 1)
        assertEquals(1, stats.rows.first().rank)
    }

    @Test
    fun `名次连续从一开始`() {
        val stats = FilamentDrawHost.rank(entries(), FilamentDrawScheme.BALANCED, 3)
        assertEquals(listOf(1, 2, 3), stats.rows.map { it.rank })
    }

    @Test
    fun `负指标退回负值错误码`() {
        val bad = listOf(FilamentDrawEntry("A", -5.0, 10.0))
        val stats = FilamentDrawHost.rank(bad, FilamentDrawScheme.BALANCED, 1)
        assertEquals(FilamentDrawStats.ERR_NEGATIVE_METRIC, stats.errorCode)
    }
}
