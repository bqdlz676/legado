package io.legado.app.ui2.toc

import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.SortMode
import io.legado.app.ui2.toc.state.sort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 三种排序口径、稳定性、卷头跟随子树、空表；输入列表不被原地修改。 */
class TocSortTest {

    private fun chapter(index: Int, title: String, chars: Int, children: List<ChapterNode> = emptyList()) =
        ChapterNode(index, title, chars, false, children)

    private fun sampleTree(): List<ChapterNode> = listOf(
        chapter(0, "甲", 60, listOf(
            chapter(1, "甲-子一", 90),
            chapter(2, "甲-子二", 30),
        )),
        chapter(3, "乙", 200),
        chapter(4, "丙", 120),
    )

    @Test
    fun `asc keeps original order`() {
        val result = sort(sampleTree(), SortMode.Asc)
        assertEquals(listOf("甲", "乙", "丙"), result.map { it.title })
    }

    @Test
    fun `desc reverses top level order`() {
        val result = sort(sampleTree(), SortMode.Desc)
        assertEquals(listOf("丙", "乙", "甲"), result.map { it.title })
    }

    @Test
    fun `by length orders char count descending`() {
        val result = sort(sampleTree(), SortMode.ByLength)
        // 卷头按子树总字数参与排序：甲合计 60+90+30=180，介于 乙200 与 丙120 之间。
        assertEquals(listOf("乙", "甲", "丙"), result.map { it.title })
    }

    @Test
    fun `equal lengths retain original order`() {
        val tree = listOf(chapter(0, "同长一", 50), chapter(1, "同长二", 50))
        val result = sort(tree, SortMode.ByLength)
        assertEquals(listOf("同长一", "同长二"), result.map { it.title })
    }

    @Test
    fun `volume children stay attached to parent after sort`() {
        val result = sort(sampleTree(), SortMode.ByLength)
        val jia = result.first { it.title == "甲" }
        assertEquals(listOf("甲-子一", "甲-子二"), jia.children.map { it.title })
    }

    @Test
    fun `empty list sorts to empty`() {
        assertTrue(sort(emptyList(), SortMode.ByLength).isEmpty())
    }

    @Test
    fun `single node survives every mode`() {
        val tree = listOf(chapter(0, "孤章", 10))
        assertEquals("孤章", sort(tree, SortMode.Asc)[0].title)
        assertEquals("孤章", sort(tree, SortMode.Desc)[0].title)
        assertEquals("孤章", sort(tree, SortMode.ByLength)[0].title)
    }

    @Test
    fun `by length volume aggregates descendant chars`() {
        val tree = listOf(
            chapter(0, "卷首", 10, listOf(chapter(1, "子一", 90), chapter(2, "子二", 30))),
            chapter(3, "长章", 200),
            chapter(4, "中章", 120),
        )
        val result = sort(tree, SortMode.ByLength)
        // 卷首合计 130，介于 200 与 120 之间。
        assertEquals(listOf("长章", "卷首", "中章"), result.map { it.title })
    }

    @Test
    fun `asc recursion keeps child order`() {
        val result = sort(sampleTree(), SortMode.Asc)
        assertEquals(listOf("甲-子一", "甲-子二"), result[0].children.map { it.title })
    }

    @Test
    fun `desc recursion reverses children`() {
        val result = sort(sampleTree(), SortMode.Desc)
        val jia = result.last()
        assertEquals(listOf("甲-子二", "甲-子一"), jia.children.map { it.title })
    }

    @Test
    fun `sort mode enum has three entries`() {
        assertEquals(3, SortMode.entries.size)
    }

    @Test
    fun `sort does not mutate input list`() {
        val input = sampleTree()
        val snapshot = input.map { it.title }
        sort(input, SortMode.ByLength)
        assertEquals(snapshot, input.map { it.title })
    }
}
