package io.legado.app.core.host.pierweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖排序顺序、TopK 截断、两套以上权重切换、
 * 贡献分解闭合、空态、非法入参与幂等。
 */
class PierWeightHostTest {

    private val host = PierWeightHost

    private fun sample(): List<PierWeightItem> = listOf(
        PierWeightItem("A", 100.0, 10.0),
        PierWeightItem("B", 40.0, 40.0),
        PierWeightItem("C", 70.0, 20.0)
    )

    @Test
    fun `均衡方案下重载桥段 B 排第一`() {
        val result = host.rank(sample(), PierWeightScheme.BALANCED)
        assertEquals(PierWeightResult.OK, result.code)
        assertEquals("B", result.top.first().id)
    }

    @Test
    fun `TopK 截断只保留前两条且名次连续`() {
        val result = host.rank(sample(), PierWeightScheme.BALANCED, k = 2)
        assertEquals(2, result.top.size)
        assertEquals(1, result.top[0].rank)
        assertEquals(2, result.top[1].rank)
    }

    @Test
    fun `K 大于总条数时返回全部条目`() {
        val result = host.rank(sample(), PierWeightScheme.BALANCED, k = 99)
        assertEquals(3, result.top.size)
    }

    @Test
    fun `跨径主导方案下长跨 A 排第一`() {
        val result = host.rank(sample(), PierWeightScheme.SPAN_FIRST)
        assertEquals("A", result.top.first().id)
    }

    @Test
    fun `荷载主导方案下重载 B 排第一`() {
        val result = host.rank(sample(), PierWeightScheme.LOAD_FIRST)
        assertEquals("B", result.top.first().id)
    }

    @Test
    fun `每条得分等于跨径分量加荷载分量`() {
        val result = host.rank(sample(), PierWeightScheme.BALANCED)
        for (score in result.top) {
            assertEquals(score.score, score.spanPart + score.loadPart, 1e-9)
        }
    }

    @Test
    fun `空列表返回空错误码且 TopK 为空`() {
        val result = host.rank(emptyList(), PierWeightScheme.BALANCED)
        assertEquals(PierWeightResult.ERR_EMPTY, result.code)
        assertTrue(result.top.isEmpty())
    }

    @Test
    fun `荷载为负返回非法条目错误码`() {
        val items = listOf(PierWeightItem("X", 50.0, -4.0))
        val result = host.rank(items, PierWeightScheme.BALANCED)
        assertEquals(PierWeightResult.ERR_INVALID_ITEM, result.code)
    }

    @Test
    fun `跨径为 NaN 返回非法条目错误码`() {
        val items = listOf(PierWeightItem("X", Double.NaN, 4.0))
        val result = host.rank(items, PierWeightScheme.BALANCED)
        assertEquals(PierWeightResult.ERR_INVALID_ITEM, result.code)
    }

    @Test
    fun `同批重复排序结果一致满足幂等`() {
        val first = host.rank(sample(), PierWeightScheme.BALANCED)
        val second = host.rank(sample(), PierWeightScheme.BALANCED)
        assertEquals(first.top.map { it.id }, second.top.map { it.id })
    }

    @Test
    fun `单条条目归一化后总分等于一`() {
        val items = listOf(PierWeightItem("S", 60.0, 15.0))
        val result = host.rank(items, PierWeightScheme.BALANCED)
        assertEquals(1.0, result.top.first().score, 1e-9)
    }

    @Test
    fun `结果保留所用方案名`() {
        val result = host.rank(sample(), PierWeightScheme.LOAD_FIRST)
        assertEquals("load_first", result.schemeName)
    }

    @Test
    fun `同分条目按编号升序保持稳定`() {
        val items = listOf(
            PierWeightItem("E", 50.0, 20.0),
            PierWeightItem("D", 50.0, 20.0)
        )
        val result = host.rank(items, PierWeightScheme.BALANCED)
        assertEquals("D", result.top[0].id)
        assertEquals("E", result.top[1].id)
    }

    @Test
    fun `权重和为二的自定义方案按比例归一不压成零分`() {
        val scheme = PierWeightScheme("custom", 2.0, 2.0)
        val result = host.rank(sample(), scheme)
        assertEquals(PierWeightResult.OK, result.code)
        assertTrue(result.top.first().score > 0.0)
    }

    @Test
    fun `排序结果总数等于输入条数`() {
        val result = host.rank(sample(), PierWeightScheme.BALANCED)
        assertEquals(3, result.total)
    }
}
