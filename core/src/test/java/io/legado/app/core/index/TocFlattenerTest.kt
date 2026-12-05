package io.legado.app.core.index

import io.legado.app.core.index.TocFlattener.TocFlatResult.DuplicateNode
import io.legado.app.core.index.TocFlattener.TocFlatResult.EmptyCatalog
import io.legado.app.core.index.TocFlattener.TocFlatResult.Flattened
import io.legado.app.core.index.TocFlattener.TocFlatResult.LevelGap
import io.legado.app.core.index.TocFlattener.TocFlatResult.MissingId
import io.legado.app.core.index.TocFlattener.TocFlatResult.DepthOverflow
import io.legado.app.core.index.TocFlattener.TocNode
import io.legado.app.core.index.TocFlattener.TocFlatResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocFlattener] 目录树扁平化单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三层全展开、部分折叠、折叠子孙计数、空标题占位、空目录、层级断档、
 * 重复节点、id 缺失、深度超限、顺序保持、确定性、可展开 / 已展开标记、序号与末章标记、原始路径下标、
 * 折叠子树隐藏、根级层级非法、占位序号递增。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TocFlattenerTest {

    /** 夹具快捷构造树节点；子表默认空，标题默认非空。 */
    private fun node(
        id: String,
        title: String,
        level: Int,
        children: List<TocNode> = emptyList(),
    ): TocNode = TocNode(id = id, title = title, level = level, children = children)

    /** 夹具快捷发起展平；已展开集合默认空（整树折叠）。 */
    private fun flatten(
        roots: List<TocNode>,
        expanded: Set<String> = emptySet(),
    ): TocFlatResult = TocFlattener.flatten(roots, expanded)

    /** 夹具断言结果为 [Flattened] 并取出可见行；落非法态时直接由类型断言红。 */
    private fun flattened(
        roots: List<TocNode>,
        expanded: Set<String> = emptySet(),
    ): Flattened = flatten(roots, expanded) as Flattened

    /** 夹具构造指定深度的单链树：根层级 0，叶层级 depth-1；深度超限用例专用。 */
    private fun chain(depth: Int): TocNode {
        var leaf = node(id = "n${depth - 1}", title = "叶", level = depth - 1)
        for (index in depth - 2 downTo 0) {
            leaf = node(id = "n$index", title = "节$index", level = index, children = listOf(leaf))
        }
        return leaf
    }

    @Test
    fun `三层树全展开行数缩进层级与原树一致`() {
        // 红点：展平漏行 / 多行、缩进算错层级差、顺序被重排，行数或 indent 序列断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(
                        id = "a1",
                        title = "第一章",
                        level = 1,
                        children = listOf(node(id = "a1a", title = "第一节", level = 2)),
                    ),
                    node(id = "a2", title = "第二章", level = 1),
                ),
            ),
            node(id = "b", title = "卷二", level = 0),
        )
        val result = flattened(tree, expanded = setOf("a", "a1"))

        assertEquals(5, result.rows.size)
        assertEquals(listOf(0, 1, 2, 1, 0), result.rows.map { it.indent })
        assertEquals(listOf(0, 1, 2, 1, 0), result.rows.map { it.level })
        assertEquals(listOf("a", "a1", "a1a", "a2", "b"), result.rows.map { it.id })
        assertEquals(5, result.totalNodeCount)
    }

    @Test
    fun `部分折叠时未展开节点子级不进可见行`() {
        // 红点：折叠节点的子孙被误展开进列表，可见行数与 id 序列断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(id = "a1", title = "第一章", level = 1),
                    node(id = "a2", title = "第二章", level = 1),
                ),
            ),
            node(id = "b", title = "卷二", level = 0),
        )
        val result = flattened(tree)

        assertEquals(2, result.rows.size)
        assertEquals(listOf("a", "b"), result.rows.map { it.id })
    }

    @Test
    fun `折叠行记录被隐藏子孙总数`() {
        // 红点：折叠子孙计数漏算后代 / 把后代数成兄弟数，计数断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(
                        id = "a1",
                        title = "第一章",
                        level = 1,
                        children = listOf(node(id = "a1a", title = "第一节", level = 2)),
                    ),
                    node(id = "a2", title = "第二章", level = 1),
                ),
            ),
        )
        val collapsed = flattened(tree).rows.first()
        assertEquals(3, collapsed.foldedDescendantCount)

        val expanded = flattened(tree, expanded = setOf("a")).rows.first()
        assertEquals(0, expanded.foldedDescendantCount)
    }

    @Test
    fun `空标题节点按占位标题补位不丢行`() {
        // 红点：空标题节点被整行丢弃，或占位文案口径不符，行数与标题断言会红。
        val tree = listOf(
            node(id = "x", title = "   ", level = 0),
            node(id = "y", title = "卷二", level = 0),
        )
        val result = flattened(tree)

        assertEquals(2, result.rows.size)
        assertEquals("未命名·第1节", result.rows.first().title)
        assertEquals("卷二", result.rows[1].title)
    }

    @Test
    fun `空目录落空目录态不降级兜底`() {
        // 红点：空表被猜成默认树或落成功空行，类型断言会红。
        val result = flatten(roots = emptyList())

        assertTrue(result is EmptyCatalog)
        assertTrue((result as EmptyCatalog).reason.isNotBlank())
    }

    @Test
    fun `子层级跳级落层级断档态`() {
        // 红点：跳级被静默补虚或放行展平，类型断言会红。
        val tree = listOf(
            node(
                id = "p",
                title = "父",
                level = 0,
                children = listOf(node(id = "c", title = "跳级子", level = 2)),
            ),
        )
        val result = flatten(tree)

        assertTrue(result is LevelGap)
        assertEquals(2, (result as LevelGap).level)
        assertEquals(0, (result as LevelGap).parentLevel)
    }

    @Test
    fun `重复节点 id 落重复节点态`() {
        // 红点：重复 id 被静默去重或放行，类型与 id 断言会红。
        val tree = listOf(
            node(id = "dup", title = "甲", level = 0),
            node(id = "dup", title = "乙", level = 0),
        )
        val result = flatten(tree)

        assertTrue(result is DuplicateNode)
        assertEquals("dup", (result as DuplicateNode).id)
    }

    @Test
    fun `id 为空串落 id 缺失态`() {
        // 红点：空 id 节点被放行落行，类型断言会红。
        val tree = listOf(node(id = "", title = "无题", level = 0))
        val result = flatten(tree)

        assertTrue(result is MissingId)
        assertEquals(0, (result as MissingId).sourceOffset)
    }

    @Test
    fun `链路深度超上限落深度超限态`() {
        // 红点：深树被放行展平，类型断言会红；上限口径改动须同步本用例深度。
        val result = flatten(listOf(chain(TocFlattener.MAX_DEPTH + 1)))

        assertTrue(result is DepthOverflow)
        assertEquals(TocFlattener.MAX_DEPTH + 1, (result as DepthOverflow).depth)
    }

    @Test
    fun `可见行顺序保持原树前序`() {
        // 红点：兄弟顺序被排序 / 反转，id 序列断言会红。
        val tree = listOf(
            node(
                id = "c",
                title = "卷丙",
                level = 0,
                children = listOf(node(id = "c1", title = "丙一", level = 1)),
            ),
            node(id = "a", title = "卷甲", level = 0),
            node(id = "b", title = "卷乙", level = 0),
        )
        val result = flattened(tree, expanded = setOf("c"))

        assertEquals(listOf("c", "c1", "a", "b"), result.rows.map { it.id })
    }

    @Test
    fun `同输入两次展平逐行一致确定性`() {
        // 红点：展平结果依赖集合遍历序或可变状态，两次结果不一致，assertEquals 会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(id = "a1", title = "第一章", level = 1),
                    node(id = "a2", title = "第二章", level = 1),
                ),
            ),
            node(id = "b", title = "卷二", level = 0),
        )
        val first = flattened(tree, expanded = setOf("a"))
        val second = flattened(tree, expanded = setOf("a"))

        assertEquals(first.rows, second.rows)
        assertEquals(first.totalNodeCount, second.totalNodeCount)
    }

    @Test
    fun `可展开与已展开标记按子表和展开集合判定`() {
        // 红点：叶子被标可展开、折叠父被标已展开，或展开父标记反了，布尔断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(node(id = "a1", title = "第一章", level = 1)),
            ),
            node(id = "leaf", title = "卷二", level = 0),
        )
        val collapsed = flattened(tree).rows
        assertTrue(collapsed[0].canExpand)
        assertFalse(collapsed[0].expanded)
        assertFalse(collapsed[1].canExpand)
        assertFalse(collapsed[1].expanded)

        val opened = flattened(tree, expanded = setOf("a")).rows
        assertTrue(opened[0].canExpand)
        assertTrue(opened[0].expanded)
    }

    @Test
    fun `兄弟序号末兄弟与末章标记正确`() {
        // 红点：序号从 0 起、末兄弟 / 末章标记挂错行，逐项断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(id = "a1", title = "第一章", level = 1),
                    node(id = "a2", title = "第二章", level = 1),
                ),
            ),
            node(id = "b", title = "卷二", level = 0),
        )
        val rows = flattened(tree, expanded = setOf("a")).rows

        assertEquals(1, rows[0].ordinal)
        assertEquals(1, rows[1].ordinal)
        assertEquals(2, rows[2].ordinal)
        assertEquals(2, rows[3].ordinal)
        assertFalse(rows[1].isLastSibling)
        assertTrue(rows[2].isLastSibling)
        assertTrue(rows[3].isLastSibling)
        assertFalse(rows[2].isLastChapter)
        assertTrue(rows[3].isLastChapter)
    }

    @Test
    fun `原始路径下标按全树前序赋折叠态不漂移`() {
        // 红点：折叠态下标退化成可见序下标，被隐藏子孙占掉的位次没保留，offset 断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(
                        id = "a1",
                        title = "第一章",
                        level = 1,
                        children = listOf(node(id = "a1a", title = "第一节", level = 2)),
                    ),
                ),
            ),
            node(id = "b", title = "卷二", level = 0),
        )
        val rows = flattened(tree).rows

        assertEquals(0, rows[0].sourceOffset)
        assertEquals(3, rows[1].sourceOffset)
    }

    @Test
    fun `折叠子树节点不出现在可见行`() {
        // 红点：折叠子孙漏隐藏，子 id 仍出现在行序列，包含断言会红。
        val tree = listOf(
            node(
                id = "a",
                title = "卷一",
                level = 0,
                children = listOf(
                    node(
                        id = "a1",
                        title = "第一章",
                        level = 1,
                        children = listOf(node(id = "a1a", title = "第一节", level = 2)),
                    ),
                ),
            ),
        )
        val ids = flattened(tree).rows.map { it.id }

        assertEquals(listOf("a"), ids)
        assertFalse(ids.contains("a1"))
        assertFalse(ids.contains("a1a"))
    }

    @Test
    fun `根级层级非 0 落层级断档态`() {
        // 红点：根级跳级被放行展平，类型断言会红。
        val result = flatten(listOf(node(id = "r", title = "根", level = 1)))

        assertTrue(result is LevelGap)
        assertEquals(1, (result as LevelGap).level)
    }

    @Test
    fun `空标题占位序号随出现次序递增`() {
        // 红点：两个空标题占位序号相同或倒置，标题断言会红。
        val tree = listOf(
            node(id = "x", title = "", level = 0),
            node(
                id = "y",
                title = "卷二",
                level = 0,
                children = listOf(node(id = "z", title = "  ", level = 1)),
            ),
        )
        val rows = flattened(tree, expanded = setOf("y")).rows

        assertEquals("未命名·第1节", rows[0].title)
        assertEquals("未命名·第2节", rows[2].title)
    }
}
