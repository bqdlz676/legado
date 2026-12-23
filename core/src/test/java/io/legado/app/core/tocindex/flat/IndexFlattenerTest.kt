package io.legado.app.core.tocindex.flat

import io.legado.app.core.tocindex.flat.FlatResult.EmptyCatalog
import io.legado.app.core.tocindex.flat.FlatResult.Flattened
import io.legado.app.core.tocindex.flat.FlatResult.InvalidEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexFlattener] 线性索引展平单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：全展开序列、折叠隐藏、折叠区间、锚点稳定、空目录、id 非法、
 * 空标题占位、末兄弟 / 末章标记、叶子卷、确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class IndexFlattenerTest {

    /** 夹具快捷构造章条目。 */
    private fun chapter(id: String, title: String): FlatChapter = FlatChapter(chapterId = id, title = title)

    /** 夹具快捷构造卷分组。 */
    private fun volume(id: String, title: String, chapters: List<FlatChapter>): FlatVolume =
        FlatVolume(volumeId = id, title = title, chapters = chapters)

    /** 夹具快捷发起展平；时刻入参固定，本层不读系统钟。 */
    private fun flatten(
        volumes: List<FlatVolume>,
        expanded: Set<String> = emptySet(),
    ): FlatResult = IndexFlattener.flatten(volumes, expanded, 1000L)

    /** 夹具断言结果为 [Flattened] 并取出可见行；落非法态时直接由类型断言红。 */
    private fun flattened(
        volumes: List<FlatVolume>,
        expanded: Set<String> = emptySet(),
    ): Flattened = flatten(volumes, expanded) as Flattened

    @Test
    fun `全展开行序列缩进层级与原树一致`() {
        // 红点：展平漏行 / 多行、缩进算错层级差、顺序被重排，id 序列与缩进断言会红。
        val result = flattened(
            listOf(
                volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"))),
                volume("v2", "卷二", listOf(chapter("c3", "第三章"))),
            ),
            expanded = setOf("v1", "v2"),
        )

        assertEquals(5, result.rows.size)
        assertEquals(listOf("v1", "c1", "c2", "v2", "c3"), result.rows.map { it.entryId })
        assertEquals(listOf(0, 1, 1, 0, 1), result.rows.map { it.indent })
        assertEquals(listOf(0, 1, 1, 0, 1), result.rows.map { it.level })
        assertEquals(5, result.totalCount)
    }

    @Test
    fun `部分折叠隐藏章不入可见行`() {
        // 红点：折叠卷的章被误展开进列表，可见行数与 id 序列断言会红。
        val result = flattened(
            listOf(
                volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"))),
                volume("v2", "卷二", listOf(chapter("c3", "第三章"))),
            ),
        )

        assertEquals(2, result.rows.size)
        assertEquals(listOf("v1", "v2"), result.rows.map { it.entryId })
    }

    @Test
    fun `折叠行记录隐藏章数与半开折叠区间`() {
        // 红点：折叠子孙计数漏算、区间起止偏移，计数与区间断言会红。
        val result = flattened(
            listOf(
                volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"), chapter("c3", "第三章"))),
            ),
        )
        val row = result.rows.first()

        assertEquals(3, row.foldedChildCount)
        assertEquals(1..4, row.foldedRange)
        assertEquals(3, result.report.hiddenDescendantCount)
        assertEquals(1, result.report.foldedRangeCount)
    }

    @Test
    fun `锚点下标按全量预算折叠态不漂移`() {
        // 红点：折叠态下标退化成可见序下标，被隐藏子孙占掉的位次没保留，anchor 断言会红。
        val result = flattened(
            listOf(
                volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"))),
                volume("v2", "卷二", listOf(chapter("c3", "第三章"))),
            ),
        )

        assertEquals(0, result.rows[0].anchorIndex)
        assertEquals(3, result.rows[1].anchorIndex)
    }

    @Test
    fun `空目录落空目录态不降级兜底`() {
        // 红点：空表被猜成默认卷或落成功空行，类型断言会红。
        val result = flatten(emptyList())

        assertTrue(result is EmptyCatalog)
        assertTrue((result as EmptyCatalog).reason.isNotBlank())
    }

    @Test
    fun `空白卷 id 落非法态`() {
        // 红点：空白 id 卷被放行落行，类型断言会红。
        val result = flatten(listOf(volume(" ", "无题", emptyList())))

        assertTrue(result is InvalidEntry)
    }

    @Test
    fun `重复章 id 落非法态`() {
        // 红点：重复 id 被静默去重或放行，类型断言会红。
        val result = flatten(
            listOf(
                volume("v1", "卷一", listOf(chapter("d", "甲"), chapter("d", "乙"))),
            ),
        )

        assertTrue(result is InvalidEntry)
    }

    @Test
    fun `空标题占位补位不丢行`() {
        // 红点：空标题行被丢弃，或占位文案口径不符，标题与计数断言会红。
        val result = flattened(
            listOf(volume("v1", "  ", listOf(chapter("c1", "")))),
            expanded = setOf("v1"),
        )

        assertEquals("未命名·第1卷", result.rows[0].title)
        assertEquals("未命名·第1章", result.rows[1].title)
        assertEquals(2, result.report.blankTitleCount)
    }

    @Test
    fun `末兄弟与末章标记正确`() {
        // 红点：末兄弟 / 末章标记挂错行，逐项布尔断言会红。
        val result = flattened(
            listOf(
                volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"))),
                volume("v2", "卷二", listOf(chapter("c3", "第三章"))),
            ),
            expanded = setOf("v1", "v2"),
        )
        val rows = result.rows

        assertFalse(rows[0].isLastSibling)
        assertTrue(rows[2].isLastSibling)
        assertTrue(rows[3].isLastSibling)
        assertTrue(rows[4].isLastChapter)
        assertFalse(rows[3].isLastChapter)
    }

    @Test
    fun `叶子卷不可展开`() {
        // 红点：空章列表卷被标可展开，布尔断言会红。
        val result = flattened(listOf(volume("v1", "卷一", emptyList())))
        val row = result.rows.first()

        assertFalse(row.canExpand)
        assertFalse(row.expanded)
    }

    @Test
    fun `同输入两次展平逐行一致确定性`() {
        // 红点：展平结果依赖集合遍历序或可变状态，两次结果不一致，assertEquals 会红。
        val tree = listOf(
            volume("v1", "卷一", listOf(chapter("c1", "第一章"), chapter("c2", "第二章"))),
            volume("v2", "卷二", listOf(chapter("c3", "第三章"))),
        )
        val first = flattened(tree, expanded = setOf("v1"))
        val second = flattened(tree, expanded = setOf("v1"))

        assertEquals(first.rows, second.rows)
        assertEquals(first.totalCount, second.totalCount)
    }
}
