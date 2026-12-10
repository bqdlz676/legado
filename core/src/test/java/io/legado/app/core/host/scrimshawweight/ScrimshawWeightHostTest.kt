package io.legado.app.core.host.scrimshawweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 单测。
 * 覆盖：正常排序、TopK 截断、两套方案切换、贡献分解、空态、非法入参、幂等、并列次序。
 */
class ScrimshawWeightHostTest {

    private val host = ScrimshawWeightHost()
    private val stats = ScrimshawWeightStats()

    private fun item(id: String, area: Double, hours: Double) =
        ScrimshawWeightItem(id, area, hours)

    @Test
    fun `双件按综合分降序排列`() {
        // A 面积大工时少，B 面积小工时多；均衡口径下 B 综合分更高
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 10)
        assertTrue(r.isValid)
        assertEquals("B", r.ranks.first().id)
        assertEquals(1, r.ranks.first().rank)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0), item("C", 10.0, 1.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.ranks.size)
    }

    @Test
    fun `均衡方案两项权重各半`() {
        assertEquals(0.5, ScrimshawScheme.BALANCED.areaWeight, 1e-9)
        assertEquals(0.5, ScrimshawScheme.BALANCED.hourWeight, 1e-9)
    }

    @Test
    fun `精细优先方案工时权重七成`() {
        assertEquals(0.3, ScrimshawScheme.FINE_PRIORITY.areaWeight, 1e-9)
        assertEquals(0.7, ScrimshawScheme.FINE_PRIORITY.hourWeight, 1e-9)
    }

    @Test
    fun `贡献分解两段占比和约为一`() {
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 10)
        r.ranks.forEach { rank ->
            assertEquals(1.0, rank.areaShare + rank.hourShare, 1e-9)
        }
    }

    @Test
    fun `空批次返回空态不抛异常`() {
        val r = host.rank(emptyList(), ScrimshawScheme.BALANCED, 5)
        assertFalse(r.isValid)
        assertEquals(ScrimshawWeightCode.EMPTY_BATCH, r.status)
        assertTrue(r.ranks.isEmpty())
    }

    @Test
    fun `面积 NaN 判非有限值`() {
        val items = listOf(item("A", Double.NaN, 2.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 5)
        assertEquals(ScrimshawWeightCode.NOT_FINITE, r.status)
    }

    @Test
    fun `负工时判负值非法`() {
        val items = listOf(item("A", 100.0, -2.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 5)
        assertEquals(ScrimshawWeightCode.NEGATIVE_VALUE, r.status)
    }

    @Test
    fun `同批次同方案两次排序一致幂等`() {
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0))
        val first = host.rank(items, ScrimshawScheme.BALANCED, 10)
        val second = host.rank(items, ScrimshawScheme.BALANCED, 10)
        assertEquals(first.ranks.map { it.id }, second.ranks.map { it.id })
    }

    @Test
    fun `并列分时按 id 升序兜底`() {
        val items = listOf(item("b", 40.0, 4.0), item("a", 40.0, 4.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 10)
        assertEquals("a", r.ranks.first().id)
    }

    @Test
    fun `全零面积工时不除零且综合分为零`() {
        val items = listOf(item("A", 0.0, 0.0), item("B", 0.0, 0.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 10)
        assertTrue(r.isValid)
        r.ranks.forEach { rank ->
            assertEquals(0.0, rank.score, 1e-9)
            assertEquals(0.0, rank.areaShare, 1e-9)
        }
    }

    @Test
    fun `统计平均分在有效名次上计算`() {
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 10)
        val summary = stats.summarize(r)
        assertEquals(2, summary.total)
        assertTrue(summary.avgScore in 0.0..1.0)
    }

    @Test
    fun `K 值超件数自动夹紧`() {
        val items = listOf(item("A", 100.0, 2.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 99)
        assertEquals(1, r.topK.size)
    }

    @Test
    fun `两套方案切换榜首可以翻转`() {
        // A 面积大工时少，B 面积小工时多；均衡抬 A，精细优先抬 B
        val items = listOf(item("A", 100.0, 4.0), item("B", 30.0, 10.0))
        val balanced = host.rank(items, ScrimshawScheme.BALANCED, 10)
        val fine = host.rank(items, ScrimshawScheme.FINE_PRIORITY, 10)
        assertEquals("A", balanced.ranks.first().id)
        assertEquals("B", fine.ranks.first().id)
    }

    // 手算：负值判定 `area < 0.0 || hours < 0.0`，面积 -1 紧邻下界之外，落 NEGATIVE_VALUE。
    @Test
    fun `面积负判负值非法`() {
        val items = listOf(item("A", -1.0, 5.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 5)
        assertEquals(ScrimshawWeightCode.NEGATIVE_VALUE, r.status)
    }

    // 手算：非有限扫描先于大小比较，工时 +Inf 不命中负值但 `!isFinite()` 命中，落 NOT_FINITE。
    @Test
    fun `工时正无穷判非有限`() {
        val items = listOf(item("A", 100.0, Double.POSITIVE_INFINITY))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 5)
        assertEquals(ScrimshawWeightCode.NOT_FINITE, r.status)
    }

    @Test
    fun `TopK id 清单可回链`() {
        val items = listOf(item("A", 100.0, 2.0), item("B", 50.0, 5.0))
        val r = host.rank(items, ScrimshawScheme.BALANCED, 1)
        assertEquals(listOf("B"), stats.topIds(r))
    }
}
