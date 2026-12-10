package io.legado.app.core.host.beaterweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `方案倾向差与首条非法定位`() {
        assertEquals(40.0, host.schemeGap(specs.first()), 1.0E-9)
        assertEquals(WeightSpec.WeightCode.OK, host.findInvalid(specs))
        val bad = listOf(WeightSpec("X", -10.0, 20.0))
        assertEquals(WeightSpec.WeightCode.INVALID_DENSITY, host.findInvalid(bad))
    }

    @Test
    fun `三方案对照倾向与榜单汇总`() {
        val compare = host.compareAll(specs)
        assertEquals(3, compare.size)
        assertEquals("经向", compare.first().leanSide)
        val summary = host.summarize(specs, WeightSpec.WeightScheme.BALANCED)
        assertEquals(3, summary.count)
        assertEquals(60.0, summary.topScore, 1.0E-9)
        assertEquals(160.0 / 3.0, summary.averageScore, 1.0E-9)
        assertEquals(1, summary.warpLeanCount)
        assertEquals(1, summary.weftLeanCount)
    }

    @Test
    fun `clampedTopK 空批与越界钳制`() {
        assertEquals(1, host.clampedTopK(emptyList(), 0))
        assertEquals(3, host.clampedTopK(specs, 50))
        assertEquals(1, host.clampedTopK(specs, 0))
    }

    @Test
    fun `模型纯函数占比差值与疏密分类`() {
        val a = specs.first()
        assertEquals(100.0, a.densitySum(), 1.0E-9)
        assertEquals(1.0, a.warpShareOfDensity(), 1.0E-9)
        assertEquals(100.0, a.densitySpread(), 1.0E-9)
        assertEquals(100.0, a.densityMax(), 1.0E-9)
        assertTrue(a.isWarpLeanDensity())
        assertFalse(a.isWeftLeanDensity())
        assertEquals("常规", a.densityCategory())
        // 契约补码线虚构成员：schemeWeightsValid 是 WeightSpec 实例方法（非伴生静态）；已按主源实际 API 改为实例调用，未新增主源成员。
        assertTrue(a.schemeWeightsValid(WeightSpec.WeightScheme.WARP_LEAN))
        assertTrue(a.validate() == WeightSpec.WeightCode.OK)
        assertTrue(a.diagnostics().isEmpty())
    }

    @Test
    fun `zero density is valid sparse boundary`() {
        val zero = WeightSpec("Z", 0.0, 0.0)
        assertEquals(WeightSpec.WeightCode.OK, zero.validate())
    }

    @Test
    fun `density category dense and sparse boundaries`() {
        assertEquals("稠密", WeightSpec("D", 100.0, 100.0).densityCategory())
        assertEquals("稀疏", WeightSpec("S", 30.0, 30.0).densityCategory())
    }

    @Test
    fun `正无穷合计回退未知档不落稠密`() {
        val inf = WeightSpec("I", Double.POSITIVE_INFINITY, 1.0)
        assertEquals("未知", inf.densityCategory())
        assertTrue(inf.densityCategory() != "稠密")
    }

    @Test
    fun `score band three thresholds`() {
        assertEquals("高", WeightStats.bandOf(70.0))
        assertEquals("中", WeightStats.bandOf(30.0))
        assertEquals("低", WeightStats.bandOf(29.0))
    }

    @Test
    fun `compare all weft lean side`() {
        val compare = host.compareAll(specs)
        assertEquals("纬向", compare.first { it.id == "B" }.leanSide)
    }

    @Test
    fun `invalid entry rank and top rank flag`() {
        assertEquals(-1, WeightStats.invalid().rank)
        val result = host.rank(specs, WeightSpec.WeightScheme.BALANCED, 10)
        assertTrue(result.ranked.first().isTopRank())
    }
}
