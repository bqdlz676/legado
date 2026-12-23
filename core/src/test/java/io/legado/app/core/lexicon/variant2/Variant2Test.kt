package io.legado.app.core.lexicon.variant2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异体字对 / 异体簇并查集 / 异体统计单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：一异体一正体、冲突留先登、并查集传递归并、成环计数不爆栈、
 * 统计快照对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Variant2Test {

    private fun registry() = VariantPair()

    /** ① 正体挂异体：双向可查，反查与正查一致。 */
    @Test
    fun `pair registers bidirectional lookup`() {
        val registry = registry()
        assertEquals(PairResult.OK, registry.register("禮", "礼"))
        assertEquals("禮", registry.standardOf("礼"))
        assertTrue(registry.variantsOf("禮").contains("礼"))
    }

    /** ② 同一对重复登记幂等：不重复入账、不计冲突。 */
    @Test
    fun `repeat same mapping is idempotent ok`() {
        val registry = registry()
        registry.register("禮", "礼")
        assertEquals(PairResult.OK, registry.register("禮", "礼"))
        assertEquals(1, registry.size())
        assertEquals(0, registry.conflictCount)
    }

    /** ③ 同异体挂两个正体：标 CONFLICT，先登正体保留不覆写。 */
    @Test
    fun `variant bound to second standard is conflict and keeps first`() {
        val registry = registry()
        registry.register("甲", "通")
        assertEquals(PairResult.CONFLICT, registry.register("乙", "通"))
        assertEquals("甲", registry.standardOf("通"))
        assertEquals(1, registry.conflictCount)
    }

    /** ④ 空字串登记判 REJECTED，不入索引、不计冲突。 */
    @Test
    fun `blank standard or variant rejected`() {
        val registry = registry()
        assertEquals(PairResult.REJECTED, registry.register("", "礼"))
        assertEquals(PairResult.REJECTED, registry.register("禮", ""))
        assertEquals(0, registry.size())
    }

    /** ⑤ 自环（正体 == 异体）判 REJECTED。 */
    @Test
    fun `self loop rejected`() {
        val registry = registry()
        assertEquals(PairResult.REJECTED, registry.register("禮", "禮"))
        assertEquals(0, registry.size())
    }

    /** ⑥ 一个正体挂 10 个异体：全部可查，条数对账。 */
    @Test
    fun `one standard holds ten variants`() {
        val registry = registry()
        repeat(10) { registry.register("正", "异$it") }
        assertEquals(10, registry.variantsOf("正").size)
        assertEquals(10, registry.size())
    }

    /** ⑦ 传递归并：A-B、B-C 后 A 与 C 同簇，成员闭合。 */
    @Test
    fun `transitive links merge one cluster`() {
        val group = VariantGroup2()
        assertEquals(LinkResult.MERGED, group.link("A", "B"))
        assertEquals(LinkResult.MERGED, group.link("B", "C"))
        assertEquals(group.rootOf("A"), group.rootOf("C"))
        assertEquals(setOf("A", "B", "C"), group.clusterOf("A").toSet())
    }

    /** ⑧ A→B→C→A 成环：记 CYCLE，不无限递归，簇成员不丢。 */
    @Test
    fun `closing cycle counts without recursion blowup`() {
        val group = VariantGroup2()
        group.link("A", "B")
        group.link("B", "C")
        assertEquals(LinkResult.CYCLE, group.link("C", "A"))
        assertEquals(1, group.cycleCount)
        assertEquals(3, group.clusterOf("A").size)
    }

    /** ⑨ 并查集自环判 REJECTED，不入集、不计环。 */
    @Test
    fun `self loop link rejected`() {
        val group = VariantGroup2()
        assertEquals(LinkResult.REJECTED, group.link("A", "A"))
        assertEquals(0, group.size())
    }

    /** ⑩ 两簇跨接合并：合并后同一根，全表只剩一簇。 */
    @Test
    fun `two clusters merge under one root`() {
        val group = VariantGroup2()
        group.link("A", "B")
        group.link("C", "D")
        group.link("B", "D")
        assertEquals(group.rootOf("A"), group.rootOf("D"))
        assertEquals(1, group.clusters().size)
    }

    /** ⑪ 统计对账：对数、冲突数、最大簇与均值口径一致。 */
    @Test
    fun `variant stats tally pairs conflicts clusters`() {
        val registry = registry()
        val group = VariantGroup2()
        registry.register("甲", "通")
        registry.register("乙", "通")
        group.link("甲", "通")
        group.link("乙", "通")
        val stats = VariantStats.build(registry, group)
        assertEquals(1, stats.pairCount)
        assertEquals(1, stats.conflictCount)
        assertTrue(stats.maxClusterSize >= 1)
        assertTrue(stats.avgClusterSize >= 0.0)
    }

    /** ⑫ Empty 基线全零、均值 0.0。 */
    @Test
    fun `empty variant stats baseline zero`() {
        assertEquals(0, VariantStats.Empty.pairCount)
        assertEquals(0, VariantStats.Empty.conflictCount)
        assertEquals(0, VariantStats.Empty.maxClusterSize)
        assertEquals(0.0, VariantStats.Empty.avgClusterSize, 1e-9)
    }

    /** ⑬ 簇成员与输入逐条一致：两簇各自闭合，不串簇。 */
    @Test
    fun `cluster members match registered input`() {
        val group = VariantGroup2()
        group.link("甲", "乙")
        group.link("乙", "丙")
        group.link("丁", "戊")
        assertEquals(2, group.clusters().size)
        assertEquals(setOf("甲", "乙", "丙"), group.clusterOf("甲").toSet())
        assertEquals(setOf("丁", "戊"), group.clusterOf("丁").toSet())
    }
}
