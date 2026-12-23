package io.legado.app.core.index.toc.tree

import io.legado.app.core.index.toc.tree.TocTree.FlatChapter
import io.legado.app.core.index.toc.tree.TocTree.TocTreeResult.Built
import io.legado.app.core.index.toc.tree.TocTree.TocTreeResult.EmptyCatalog
import io.legado.app.core.index.toc.tree.TocTree.TocTreeResult.Unacceptable
import io.legado.app.core.index.toc.tree.TreeFlatten.FlattenResult.Visible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocTree] / [TreeFlatten] / [TreeStats] 目录树层单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三层压树、章序 / 标题 / 字数原样透传、跳级修补、负层级钳根、
 * 倒退弹栈、空目录、章序非法 / 重复、折叠隐藏与子孙计数、统计快照、字数负数钳 0、缩进级。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TocTreeTest {

    /** 夹具：一卷两章的规整三层表。 */
    private fun sampleFlat(): List<FlatChapter> = listOf(
        FlatChapter(0, "卷一", 0, 100),
        FlatChapter(1, "第一章", 1, 50),
        FlatChapter(2, "第二章", 1, 60),
    )

    /** 夹具：由扁平表压树后取根节点。 */
    private fun buildRoots(flat: List<FlatChapter>): List<TocNode> {
        val result = TocTree.build(flat)
        assertTrue("规整表应压树成功", result is Built)
        return (result as Built).roots
    }

    @Test
    fun `规整三层表压成一棵树 两个直接子章`() {
        val roots = buildRoots(sampleFlat())
        assertEquals(1, roots.size)
        assertEquals(2, roots.first().children.size)
    }

    @Test
    fun `章序 标题 字数原样透传不丢字段`() {
        val roots = buildRoots(sampleFlat())
        val root = roots.first()
        assertEquals(0, root.chapterNo)
        assertEquals("卷一", root.title)
        assertEquals(100, root.charCount)
        val first = root.children.first()
        assertEquals(1, first.chapterNo)
        assertEquals("第一章", first.title)
        assertEquals(50, first.charCount)
        assertFalse(first.hasChildren)
    }

    @Test
    fun `层级跳级降级为父级加一并留修补痕`() {
        val result = TocTree.build(
            listOf(
                FlatChapter(0, "卷一", 0, 10),
                FlatChapter(1, "孤节", 2, 20),
            ),
        )
        assertTrue(result is Built)
        val built = result as Built
        assertEquals(1, built.repairs.size)
        assertEquals(2, built.repairs.first().fromLevel)
        assertEquals(1, built.repairs.first().toLevel)
        assertEquals(1, built.roots.first().children.first().level)
    }

    @Test
    fun `负层级钳到根级并留修补痕`() {
        val result = TocTree.build(listOf(FlatChapter(0, "残节", -1, 10)))
        assertTrue(result is Built)
        val built = result as Built
        assertEquals(1, built.repairs.size)
        assertEquals(TocTree.ROOT_LEVEL, built.roots.first().level)
    }

    @Test
    fun `层级倒退弹栈 第二卷挂回根级`() {
        val roots = buildRoots(
            listOf(
                FlatChapter(0, "卷一", 0, 10),
                FlatChapter(1, "章一", 1, 20),
                FlatChapter(2, "卷二", 0, 30),
            ),
        )
        assertEquals(2, roots.size)
        assertEquals(0, roots[1].level)
    }

    @Test
    fun `空表落空目录态 不猜默认树`() {
        val result = TocTree.build(emptyList())
        assertTrue(result is EmptyCatalog)
    }

    @Test
    fun `章序负数落不可受理`() {
        val result = TocTree.build(listOf(FlatChapter(-1, "章", 0, 10)))
        assertTrue(result is Unacceptable)
    }

    @Test
    fun `章序重复落不可受理`() {
        val result = TocTree.build(
            listOf(
                FlatChapter(1, "甲", 0, 10),
                FlatChapter(1, "乙", 0, 20),
            ),
        )
        assertTrue(result is Unacceptable)
    }

    @Test
    fun `全展开展平行数等于全树节点总数`() {
        val roots = buildRoots(sampleFlat())
        val visible = TreeFlatten.flatten(roots, emptySet())
        assertTrue(visible is Visible)
        val rows = (visible as Visible).rows
        assertEquals(3, rows.size)
        assertEquals(3, visible.totalNodeCount)
    }

    @Test
    fun `折叠卷后子树隐藏 折叠行记被折叠子孙数`() {
        val roots = buildRoots(sampleFlat())
        val visible = TreeFlatten.flatten(roots, setOf(0))
        assertTrue(visible is Visible)
        val rows = (visible as Visible).rows
        assertEquals(1, rows.size)
        assertTrue(rows.first().collapsed)
        assertEquals(2, rows.first().foldedDescendantCount)
    }

    @Test
    fun `统计快照出总章数 卷数 已读章数`() {
        val roots = buildRoots(sampleFlat())
        val stats = TreeStats.compute(roots, readChapterNos = setOf(0, 1))
        assertEquals(3, stats.totalChapters)
        assertEquals(1, stats.totalVolumes)
        assertEquals(2, stats.readChapterCount)
    }

    @Test
    fun `负字数钳到 0 不抛异常`() {
        val roots = buildRoots(listOf(FlatChapter(0, "残章", 0, -7)))
        assertEquals(0, roots.first().charCount)
    }

    @Test
    fun `子节缩进为层级差值 顶层缩进 0`() {
        val roots = buildRoots(sampleFlat())
        val visible = TreeFlatten.flatten(roots, emptySet()) as Visible
        assertEquals(0, visible.rows[0].indent)
        assertEquals(1, visible.rows[1].indent)
    }
}
