package io.legado.app.core.text.layout.tree

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节层级树压缩与折叠展开单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：前序序号与深度路径、后代递归计数、越界钳制、充足空间每格 ≥1、
 * 过密强制 1 并标 dense、节级折叠进父格、折叠格子集合、展开前 N 标 partial、
 * 空树安全、卷占双格、统计与输入一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TreeCompressKernelTest {

    /** 夹具：卷一含章一（两节）与章二；卷二含章三。 */
    private fun tree(): List<ChapterNode> {
        val sectionOne = ChapterNode(3, "节一", 0)
        val sectionTwo = ChapterNode(3, "节二", 10)
        val chapterOne = ChapterNode(2, "章一", 0, listOf(sectionOne, sectionTwo))
        val chapterTwo = ChapterNode(2, "章二", 20)
        val chapterThree = ChapterNode(2, "章三", 30)
        return listOf(
            ChapterNode(1, "卷一", 0, listOf(chapterOne, chapterTwo)),
            ChapterNode(1, "卷二", 25, listOf(chapterThree)),
        )
    }

    @Test
    fun `前序扁平化序号与深度路径正确`() {
        val entries = TreeFlatten.flatten(tree())

        assertEquals((0..6).toList(), entries.map { it.ordinal })
        assertEquals(
            listOf(
                listOf(1),
                listOf(1, 2),
                listOf(1, 2, 3),
                listOf(1, 2, 3),
                listOf(1, 2),
                listOf(1),
                listOf(1, 2),
            ),
            entries.map { it.path },
        )
    }

    @Test
    fun `后代递归计数正确空列表为零`() {
        val sectionOne = ChapterNode(3, "节一", 0)
        val sectionTwo = ChapterNode(3, "节二", 10)
        val chapterOne = ChapterNode(2, "章一", 0, listOf(sectionOne, sectionTwo))
        val chapterTwo = ChapterNode(2, "章二", 20)
        val volumeOne = ChapterNode(1, "卷一", 0, listOf(chapterOne, chapterTwo))
        val chapterThree = ChapterNode(2, "章三", 30)
        val volumeTwo = ChapterNode(1, "卷二", 25, listOf(chapterThree))

        assertEquals(0, sectionOne.descendantCount)
        assertEquals(2, chapterOne.descendantCount)
        assertEquals(4, volumeOne.descendantCount)
        assertEquals(0, chapterTwo.descendantCount)
        assertEquals(1, volumeTwo.descendantCount)
    }

    @Test
    fun `级别越界钳制并标 clamped`() {
        val dirty = listOf(
            ChapterNode(0, "零级卷", 0, listOf(ChapterNode(4, "四级节", 0))),
        )

        val entries = TreeFlatten.flatten(dirty)

        assertTrue(entries[0].clamped)
        assertEquals(1, entries[0].path.last())
        assertTrue(entries[1].clamped)
        assertEquals(3, entries[1].path.last())
    }

    @Test
    fun `空间充足时每格像素不小于一`() {
        val entries = TreeFlatten.flatten(tree())

        val plan = CompressPlan.plan(entries, availableHeight = 10000)

        assertTrue(plan.cellPx >= 1)
        assertFalse(plan.dense)
    }

    @Test
    fun `空间不足时像素强制一并标 dense`() {
        val entries = TreeFlatten.flatten(tree())

        val plan = CompressPlan.plan(entries, availableHeight = 2)

        assertTrue(plan.dense)
        assertEquals(1, plan.cellPx)
    }

    @Test
    fun `空间不足时节级折叠进父格卷章不折`() {
        val entries = TreeFlatten.flatten(tree())

        val plan = CompressPlan.plan(entries, availableHeight = 2)

        val folded = plan.cells.filter { it.folded }
        assertEquals(listOf(2, 3), folded.map { it.entry.ordinal })
        assertTrue(folded.all { it.cells == 0 })
        assertTrue(plan.cells.none { it.level == CompressPlan.LEVEL_CHAPTER && it.folded })
        assertTrue(plan.cells.none { it.level == CompressPlan.LEVEL_VOLUME && it.folded })
    }

    @Test
    fun `折叠格映射其子节点集合正确`() {
        val entries = TreeFlatten.flatten(tree())
        val plan = CompressPlan.plan(entries, availableHeight = 2)
        val expand = ExpandMap.build(plan)

        assertEquals(listOf(2, 3), expand.foldedChildrenOf(parentOrdinal = 1))
        assertEquals(1, expand.foldedCellCount)
        assertTrue(expand.foldedChildrenOf(parentOrdinal = 0).isEmpty())
    }

    @Test
    fun `展开放不下时只展开前 N 个并标 partial`() {
        val entries = TreeFlatten.flatten(tree())
        val plan = CompressPlan.plan(entries, availableHeight = 2)
        val expand = ExpandMap.build(plan)

        val decision = expand.expand(parentOrdinal = 1, remainingHeight = plan.cellPx)

        assertEquals(listOf(2), decision.shown)
        assertEquals(listOf(3), decision.hidden)
        assertTrue(decision.partial)
    }

    @Test
    fun `空树安全返回全零不抛异常`() {
        val entries = TreeFlatten.flatten(emptyList())
        val plan = CompressPlan.plan(entries, availableHeight = 100)
        val expand = ExpandMap.build(plan)
        val stats = TreeStatsFactory.summarize(entries, plan, expand)

        assertTrue(entries.isEmpty())
        assertEquals(0, plan.totalCells)
        assertEquals(0, plan.usedHeight)
        assertTrue(expand.foldedChildrenOf(parentOrdinal = 0).isEmpty())
        assertEquals(0, stats.nodeCount)
        assertEquals(0, stats.foldedCellCount)
    }

    @Test
    fun `空间充足时卷级占双格章级占单格`() {
        val entries = TreeFlatten.flatten(tree())

        val plan = CompressPlan.plan(entries, availableHeight = 10000)
        val byOrdinal = plan.cells.associateBy { it.entry.ordinal }

        assertEquals(2, byOrdinal.getValue(0).cells)
        assertEquals(2, byOrdinal.getValue(5).cells)
        assertEquals(1, byOrdinal.getValue(1).cells)
    }

    @Test
    fun `统计与输入节点层级标记一致`() {
        val entries = TreeFlatten.flatten(tree())
        val plan = CompressPlan.plan(entries, availableHeight = 2)
        val expand = ExpandMap.build(plan)
        expand.expand(parentOrdinal = 1, remainingHeight = plan.cellPx)

        val stats = TreeStatsFactory.summarize(entries, plan, expand)

        assertEquals(7, stats.nodeCount)
        assertEquals(mapOf(1 to 2, 2 to 3, 3 to 2), stats.byLevel)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.denseCount)
        assertEquals(2, stats.foldedCount)
        assertEquals(1, stats.partialCount)
        assertEquals(1, stats.foldedCellCount)
    }
}
