package io.legado.app.core.host.beaterweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规格排序 Host 自测：覆盖三套权重、TopK 截断、贡献分解、非法入参与幂等。
 */
class WeightHostTest {

    private val host = WeightHost()

    private val specs = listOf(
        WeightSpec("A", 100.0, 0.0),
        WeightSpec("B", 0.0, 100.0),
        WeightSpec("C", 60.0, 60.0)
    )

    @Test
    fun `均衡权重下经纬兼备的 C 排第一`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        assertEquals(WeightSpec.WeightCode.OK, result.code)
        assertEquals("C", result.ranked.first().id)
    }

    @Test
    fun `经重方案下纯经密 A 压过纯纬密 B`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.WARP_LEAN, 10)
        assertEquals("A", result.ranked[0].id)
        assertEquals("B", result.ranked[2].id)
    }

    @Test
    fun `纬重方案下纯纬密 B 压过纯经密 A`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.WEFT_LEAN, 10)
        assertEquals("B", result.ranked[0].id)
        assertEquals("A", result.ranked[2].id)
    }

    @Test
    fun `TopK 截断到两条且名次从一开始`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 2)
        assertEquals(2, result.ranked.size)
        assertEquals(1, result.ranked[0].rank)
        assertEquals(2, result.ranked[1].rank)
    }

    @Test
    fun `K 大于候选数时返回全部`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 50)
        assertEquals(3, result.ranked.size)
    }

    @Test
    fun `空清单返回空榜单且对象非空`() {
        val result = host.rank(emptyList(), WeightSpec.WeightScheme.BALANCED, 5)
        assertEquals(WeightSpec.WeightCode.EMPTY_SPECS, result.code)
        assertNotNull(result.ranked)
        assertTrue(result.ranked.isEmpty())
    }

    @Test
    fun `K 为零或负数返回非法 K 码`() {
        assertEquals(WeightSpec.WeightCode.INVALID_K, host.rank(specs, WeightSpec.WeightScheme.BALANCED, 0).code)
        assertEquals(WeightSpec.WeightCode.INVALID_K, host.rank(specs, WeightSpec.WeightScheme.BALANCED, -3).code)
    }

    @Test
    fun `负密度返回非法密度码`() {
        val bad = listOf(WeightSpec("X", -10.0, 20.0))
        assertEquals(WeightSpec.WeightCode.INVALID_DENSITY, host.rank(bad, WeightSpec.WeightScheme.BALANCED, 5).code)
    }

    @Test
    fun `NaN 密度返回 NaN 密度码`() {
        val bad = listOf(WeightSpec("X", Double.NaN, 20.0))
        assertEquals(WeightSpec.WeightCode.NAN_DENSITY, host.rank(bad, WeightSpec.WeightScheme.BALANCED, 5).code)
    }

    @Test
    fun `贡献占比之和为一`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        assertTrue(result.ranked.all { it.sharesSumToOne() })
    }

    @Test
    fun `经纬贡献之和等于综合分`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.WARP_LEAN, 10)
        assertTrue(result.ranked.all { it.contribsMatchScore() })
    }

    @Test
    fun `同一入参两次排序一致幂等`() {
        val first = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        val second = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
    }

    @Test
    fun `同分按标识字典序升序确定次序`() {
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        val ids = result.ranked.map { it.id }
        assertTrue(ids.indexOf("A") < ids.indexOf("B"))
    }

    @Test
    fun `速算分值与榜单综合分一致`() {
        val spec = specs.first()
        val score = host.scoreOf(spec, WeightSpec.WeightScheme.WARP_LEAN)
        assertEquals(70.0, score, 1.0E-9)
    }

    @Test
    fun `裸值入口可正常出榜`() {
        val raw = listOf(Triple("X", 80.0, 20.0), Triple("Y", 20.0, 80.0))
        val result = host.rankRaw(raw, WeightSpec.WeightScheme.BALANCED, 5)
        assertEquals(WeightSpec.WeightCode.OK, result.code)
        assertEquals(2, result.ranked.size)
    }
}
