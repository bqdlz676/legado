package io.legado.app.core.a2.tagtree2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tagtree2 三件（Node / Rollup / TagTreeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：父子挂接保持同级次序；成环断链作根不死循环；
 * 空名标 invalid；子树计数与权重自底向上累加；负权重钳 0 标 negSum；
 * 画像收口节点数、层数、三项边界计数与平均子节点数。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class TagTree2Test {

    /** 正常：两层树挂接正确，同级顺序保持记录次序。 */
    @Test
    fun normalTreeLinksParentsAndOrder() {
        val records = listOf(
            NodeRecord("r", "根", null, 1.0),
            NodeRecord("c1", "子一", "r", 2.0),
            NodeRecord("c2", "子二", "r", 3.0),
            NodeRecord("g", "孙", "c1", 4.0),
        )
        val link = NodeLinker.link(records)
        assertEquals(4, link.nodeCount)
        assertEquals(1, link.roots.size)
        val root = link.roots[0]
        assertEquals(2, root.children.size)
        assertEquals("c1", root.children[0].id)
        assertEquals("c2", root.children[1].id)
        assertEquals("g", root.children[0].children[0].id)
        assertFalse(root.cyclic)
        assertFalse(root.invalid)
    }

    /** 非法输入：节点名为空白判 invalid，仍留在树内。 */
    @Test
    fun blankNameMarksInvalid() {
        val link = NodeLinker.link(listOf(NodeRecord("x", "   ", null, 0.0)))
        assertEquals(1, link.invalidCount)
        assertTrue(link.roots[0].invalid)
    }

    /** 边界：父子互挂成环，断链作根，回溯不死循环。 */
    @Test
    fun twoNodeCycleBrokenAsRoots() {
        val records = listOf(
            NodeRecord("a", "甲", "b", 0.0),
            NodeRecord("b", "乙", "a", 0.0),
        )
        val link = NodeLinker.link(records)
        assertEquals(2, link.cyclicCount)
        assertEquals(2, link.roots.size)
        assertTrue(link.roots.all { it.cyclic })
    }

    /** 边界：父标识指向不存在记录，按根处理，不误判成环。 */
    @Test
    fun danglingParentIsRootNotCyclic() {
        val link = NodeLinker.link(listOf(NodeRecord("x", "孤", "ghost", 0.0)))
        assertEquals(1, link.roots.size)
        assertFalse(link.roots[0].cyclic)
        assertEquals(0, link.cyclicCount)
    }

    /** 边界：同 id 重复记录保留首条，后出现的不覆盖次序与名称。 */
    @Test
    fun duplicateIdKeepsFirst() {
        val records = listOf(
            NodeRecord("d", "首条", null, 0.0),
            NodeRecord("d", "次条", null, 0.0),
        )
        val link = NodeLinker.link(records)
        assertEquals(1, link.nodeCount)
        assertEquals("首条", link.roots[0].name)
    }

    /** 正常：子树计数与权重自底向上累加到父节点。 */
    @Test
    fun rollupAccumulatesCountAndWeight() {
        val records = listOf(
            NodeRecord("r", "根", null, 1.0),
            NodeRecord("c1", "子一", "r", 2.0),
            NodeRecord("c2", "子二", "r", 3.0),
            NodeRecord("g", "孙", "c1", 4.0),
        )
        val link = NodeLinker.link(records)
        val rollup = Rollup.rollup(link.roots)
        assertEquals(4, rollup.nodeCount)
        val root = rollup.roots[0]
        assertEquals(4, root.subtreeCount)
        assertEquals(10.0, root.subtreeWeight, 1e-9)
        val c1 = root.children[0]
        assertEquals(2, c1.subtreeCount)
        assertEquals(6.0, c1.subtreeWeight, 1e-9)
    }

    /** 边界：自身权重为负，汇总标 negSum 并钳 0，负值不向上传导。 */
    @Test
    fun negativeOwnWeightClamped() {
        val link = NodeLinker.link(listOf(NodeRecord("n", "负", null, -5.0)))
        val rollup = Rollup.rollup(link.roots)
        assertEquals(1, rollup.negSumCount)
        val node = rollup.roots[0]
        assertTrue(node.negSum)
        assertEquals(0.0, node.subtreeWeight, 1e-9)
    }

    /** 边界：子树权重拖累父节点为负，父节点同样标 negSum 钳 0。 */
    @Test
    fun negativeFromChildrenClampsParent() {
        val records = listOf(
            NodeRecord("p", "父", null, 0.0),
            NodeRecord("c", "子", "p", -3.0),
        )
        val link = NodeLinker.link(records)
        val rollup = Rollup.rollup(link.roots)
        assertEquals(1, rollup.negSumCount)
        assertEquals(0.0, rollup.totalWeight, 1e-9)
    }

    /** 正常：画像收口树深与平均子节点数。 */
    @Test
    fun statsDepthAndAverageChildren() {
        val records = listOf(
            NodeRecord("r", "根", null, 0.0),
            NodeRecord("c1", "子一", "r", 0.0),
            NodeRecord("c2", "子二", "r", 0.0),
            NodeRecord("g", "孙", "c1", 0.0),
        )
        val link = NodeLinker.link(records)
        val rollup = Rollup.rollup(link.roots)
        val stats = TagTreeStatsOps.build(link, rollup)
        assertEquals(4, stats.nodeCount)
        assertEquals(3, stats.levelCount)
        assertEquals(0.75, stats.avgChildren, 1e-9)
    }

    /** 边界：空树画像归零基线，不除零、不抛错。 */
    @Test
    fun emptyTreeStatsBaseline() {
        val link = NodeLinker.link(emptyList())
        val rollup = Rollup.rollup(link.roots)
        val stats = TagTreeStatsOps.build(link, rollup)
        assertEquals(TagTreeStats.Empty, stats)
        assertEquals(0, stats.levelCount)
        assertEquals(0.0, stats.avgChildren, 1e-9)
    }

    /** 正常：invalid 节点挂在原父节点下，不被剔出树。 */
    @Test
    fun invalidNodeStillAttachedToParent() {
        val records = listOf(
            NodeRecord("p", "父", null, 0.0),
            NodeRecord("bad", "", "p", 0.0),
        )
        val link = NodeLinker.link(records)
        assertEquals(1, link.invalidCount)
        assertEquals("bad", link.roots[0].children[0].id)
    }

    /** 正常：汇总后同级次序与原树一致。 */
    @Test
    fun rollupPreservesChildOrder() {
        val records = listOf(
            NodeRecord("r", "根", null, 0.0),
            NodeRecord("z", "末", "r", 0.0),
            NodeRecord("a", "首", "r", 0.0),
        )
        val link = NodeLinker.link(records)
        val rollup = Rollup.rollup(link.roots)
        assertEquals("z", rollup.roots[0].children[0].id)
        assertEquals("a", rollup.roots[0].children[1].id)
    }
}
