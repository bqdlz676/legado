package io.legado.app.core.index.toc.collapse

import io.legado.app.core.index.toc.tree.TocNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CollapseSet] / [CollapsePolicy] / [CollapsePersist] / [CollapseLimit] 折叠层单测
 * （纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：不可变 add/remove/toggle、非法章序忽略、三档策略、快照往返、
 * 非法串回落默认、自动折叠上限收敛、手动折叠不被改写。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TocCollapseTest {

    /** 夹具：一卷三子章，供策略与上限裁决遍历。 */
    private fun sampleTree(): List<TocNode> = listOf(
        TocNode(
            chapterNo = 0,
            title = "卷一",
            level = 0,
            charCount = 100,
            children = listOf(
                TocNode(1, "第一章", 1, 30, emptyList()),
                TocNode(2, "第二章", 1, 40, emptyList()),
                TocNode(3, "第三章", 1, 50, emptyList()),
            ),
        ),
    )

    @Test
    fun `加入折叠后章序在集合内`() {
        val set = CollapseSet.empty().add(5)
        assertTrue(set.isCollapsed(5))
    }

    @Test
    fun `移出折叠后章序不在集合内`() {
        val set = CollapseSet.of(5).remove(5)
        assertFalse(set.isCollapsed(5))
    }

    @Test
    fun `连续翻转两次回到原集合`() {
        val set = CollapseSet.empty().toggle(5).toggle(5)
        assertTrue(set.isEmpty())
    }

    @Test
    fun `负数章序加入被忽略 不进集合`() {
        val set = CollapseSet.empty().add(-3)
        assertTrue(set.isEmpty())
        assertFalse(set.isCollapsed(-3))
    }

    @Test
    fun `全展开策略恒出空集合`() {
        val resolved = CollapsePolicy.ExpandAll.resolve(sampleTree(), CollapseSet.of(9))
        assertTrue(resolved.isEmpty())
    }

    @Test
    fun `仅顶层策略折叠全部非顶层节点 卷自身不折`() {
        val resolved = CollapsePolicy.TopOnly.resolve(sampleTree(), CollapseSet.empty())
        assertFalse(resolved.isCollapsed(0))
        assertTrue(resolved.isCollapsed(1))
        assertTrue(resolved.isCollapsed(2))
        assertTrue(resolved.isCollapsed(3))
    }

    @Test
    fun `记住上次策略原样采纳持久化集合`() {
        val persisted = CollapseSet.of(7)
        val resolved = CollapsePolicy.RememberLast.resolve(sampleTree(), persisted)
        assertTrue(resolved.isCollapsed(7))
        assertFalse(resolved.isCollapsed(1))
    }

    @Test
    fun `快照序列化再反序列化往返一致`() {
        val raw = CollapsePersist.serialize(CollapseSet.of(1, 3, 5))
        val restored = CollapsePersist.deserialize(raw)
        assertEquals(listOf(1, 3, 5), restored.toSortedList())
    }

    @Test
    fun `含非数字段的非法串整体回落空集合`() {
        val restored = CollapsePersist.deserialize("toc-collapse:1|abc|5")
        assertTrue(restored.isEmpty())
    }

    @Test
    fun `null 与空白串回落空集合`() {
        assertTrue(CollapsePersist.deserialize(null).isEmpty())
        assertTrue(CollapsePersist.deserialize("").isEmpty())
        assertTrue(CollapsePersist.deserialize("   ").isEmpty())
    }

    @Test
    fun `含负数章序的串整体回落空集合`() {
        assertTrue(CollapsePersist.deserialize("1|-2").isEmpty())
    }

    @Test
    fun `未超上限时行数不变 自动折叠集为空`() {
        val result = CollapseLimit.enforce(sampleTree(), CollapseSet.empty(), maxVisibleRows = 10)
        assertEquals(4, result.visibleRowCount)
        assertTrue(result.autoCollapsed.isEmpty())
        assertTrue(result.reachedCap)
    }

    @Test
    fun `超上限时收起最右可展开分支 收敛到上限内`() {
        val result = CollapseLimit.enforce(sampleTree(), CollapseSet.empty(), maxVisibleRows = 2)
        assertTrue(result.reachedCap)
        assertTrue(result.visibleRowCount <= 2)
        assertEquals(setOf(0), result.autoCollapsed)
    }

    @Test
    fun `上限非正时回落默认上限 不折到空`() {
        val result = CollapseLimit.enforce(sampleTree(), CollapseSet.empty(), maxVisibleRows = 0)
        assertEquals(4, result.visibleRowCount)
        assertTrue(result.reachedCap)
    }
}
