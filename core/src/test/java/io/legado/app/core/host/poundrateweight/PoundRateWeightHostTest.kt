package io.legado.app.core.host.poundrateweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正例 / 边界 / 非法 / 空态 / 幂等 / 等值归属六类齐。
 */
class PoundRateWeightHostTest {

    private val host = PoundRateWeightHost()

    private fun ready(state: PoundRateWeightState): PoundRateWeightState.Ready =
        state as PoundRateWeightState.Ready

    private fun invalid(state: PoundRateWeightState): PoundRateWeightState.Invalid =
        state as PoundRateWeightState.Invalid

    private val sample = listOf(
        PoundRateWeightItem("A", 20.0, 10.0),
        PoundRateWeightItem("B", 30.0, 20.0),
        PoundRateWeightItem("C", 10.0, 5.0)
    )

    @Test
    fun `均衡方案中段位均衡的 A 居首`() {
        val rows = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        assertEquals("A", rows.first().item.id)
    }

    @Test
    fun `出水优先方案省水的 C 居首`() {
        val rows = ready(host.rank(sample, PoundRateScheme.WATER_FIRST, 3)).rows
        assertEquals("C", rows.first().item.id)
    }

    @Test
    fun `每行两段占比之和为一`() {
        val rows = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        for (row in rows) {
            assertEquals(1.0, row.rateShare + row.waterShare, 1e-9)
        }
    }

    @Test
    fun `两段占比均非负`() {
        val rows = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        for (row in rows) {
            assertTrue(row.rateShare >= 0.0)
            assertTrue(row.waterShare >= 0.0)
        }
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val rows = ready(host.rank(sample, PoundRateScheme.BALANCED, 1)).rows
        assertEquals(1, rows.size)
    }

    @Test
    fun `空列表落 Empty 态`() {
        assertTrue(host.rank(emptyList(), PoundRateScheme.BALANCED, 3) is PoundRateWeightState.Empty)
    }

    @Test
    fun `负速率判非法`() {
        val bad = listOf(PoundRateWeightItem("X", -1.0, 5.0))
        assertEquals(PoundRateWeightCode.NEGATIVE, invalid(host.rank(bad, PoundRateScheme.BALANCED, 3)).code)
    }

    @Test
    fun `耗用含 NaN 判非有限`() {
        val bad = listOf(PoundRateWeightItem("X", 10.0, Double.NaN))
        assertEquals(PoundRateWeightCode.NOT_FINITE, invalid(host.rank(bad, PoundRateScheme.BALANCED, 3)).code)
    }

    // 特殊值 ±Inf：validate 先过 isFinite（Host:66），无穷不被归一化夹紧，落 NOT_FINITE。
    @Test
    fun `无穷速率与耗用判非有限`() {
        val infRate = listOf(PoundRateWeightItem("X", Double.POSITIVE_INFINITY, 5.0))
        assertEquals(PoundRateWeightCode.NOT_FINITE, invalid(host.rank(infRate, PoundRateScheme.BALANCED, 3)).code)
        val negInfUse = listOf(PoundRateWeightItem("Y", 10.0, Double.NEGATIVE_INFINITY))
        assertEquals(PoundRateWeightCode.NOT_FINITE, invalid(host.rank(negInfUse, PoundRateScheme.BALANCED, 3)).code)
    }

    @Test
    fun `全相等条目归一不除零且得分相等`() {
        val same = listOf(
            PoundRateWeightItem("X", 10.0, 5.0),
            PoundRateWeightItem("Y", 10.0, 5.0)
        )
        val rows = ready(host.rank(same, PoundRateScheme.BALANCED, 2)).rows
        assertEquals(rows[0].score, rows[1].score, 1e-12)
    }

    @Test
    fun `两次排序结果幂等`() {
        val first = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        val second = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        assertEquals(first.map { it.item.id }, second.map { it.item.id })
    }

    @Test
    fun `均衡方案权重各半`() {
        assertEquals(0.5, host.rateWeightOf(PoundRateScheme.BALANCED), 1e-12)
        assertEquals(0.5, host.waterWeightOf(PoundRateScheme.BALANCED), 1e-12)
    }

    @Test
    fun `出水优先方案水利占七成`() {
        assertEquals(0.3, host.rateWeightOf(PoundRateScheme.WATER_FIRST), 1e-12)
        assertEquals(0.7, host.waterWeightOf(PoundRateScheme.WATER_FIRST), 1e-12)
    }

    @Test
    fun `名次从一起且连续`() {
        val rows = ready(host.rank(sample, PoundRateScheme.BALANCED, 3)).rows
        assertEquals(1, rows.first().rank)
        for (i in rows.indices) {
            assertEquals(i + 1, rows[i].rank)
        }
    }

    @Test
    fun `极大数值条目可入算`() {
        val big = listOf(
            PoundRateWeightItem("X", 9000.0, 8000.0),
            PoundRateWeightItem("Y", 1.0, 1.0)
        )
        assertTrue(host.rank(big, PoundRateScheme.BALANCED, 2) is PoundRateWeightState.Ready)
    }

    @Test
    fun `两段贡献皆零时占比均分兜底`() {
        val edge = listOf(
            PoundRateWeightItem("X", 10.0, 20.0),
            PoundRateWeightItem("Y", 30.0, 5.0)
        )
        val rows = ready(host.rank(edge, PoundRateScheme.BALANCED, 2)).rows
        val zeroRow = rows.first { it.item.id == "X" }
        assertEquals(0.5, zeroRow.rateShare, 1e-12)
        assertEquals(0.5, zeroRow.waterShare, 1e-12)
    }

    @Test
    fun `得分高者排在前`() {
        val rows = ready(host.rank(sample, PoundRateScheme.WATER_FIRST, 3)).rows
        for (i in 1 until rows.size) {
            assertTrue(rows[i - 1].score >= rows[i].score)
        }
    }
}
