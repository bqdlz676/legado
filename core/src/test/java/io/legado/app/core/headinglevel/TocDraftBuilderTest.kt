package io.legado.app.core.headinglevel

import io.legado.app.core.headinglevel.level.HeadingNode
import io.legado.app.core.headinglevel.toc.TocDraftBuilder
import io.legado.app.core.headinglevel.toc.TocEntryDraft
import io.legado.app.core.headinglevel.toc.TocNumberStrip
import io.legado.app.core.headinglevel.toc.TocRepair
import org.junit.Assert.assertEquals
import org.junit.Test

// toc 子包验收：层级过滤、前缀去除、空标题回退、偏移修复计数、不丢条目、偏移保留
class TocDraftBuilderTest {

    private fun node(index: Int, title: String, level: Int, offset: Int) =
        HeadingNode(index = index, rawTitle = title, level = level, offset = offset)

    @Test
    fun `按可见层级过滤条目`() {
        val nodes = listOf(
            node(0, "卷一", 1, 0),
            node(1, "章一", 2, 10),
            node(2, "节一", 3, 20)
        )
        val entries = TocDraftBuilder.build(nodes, setOf(1, 3))
        assertEquals(2, entries.size)
        assertEquals(1, entries[0].level)
        assertEquals(3, entries[1].level)
    }

    @Test
    fun `剥离章编号前缀`() {
        val entries = TocDraftBuilder.build(listOf(node(0, "第十二章 归途", 2, 0)), setOf(2))
        assertEquals("归途", entries[0].title)
    }

    @Test
    fun `剥离节编号前缀与冒号`() {
        assertEquals("夜雨", TocNumberStrip.strip("第3节：夜雨"))
    }

    @Test
    fun `剥后为空回退原串`() {
        assertEquals("第十二章", TocNumberStrip.strip("第十二章"))
    }

    @Test
    fun `偏移非升序夹平并计数`() {
        val entries = listOf(
            TocEntryDraft("甲", 1, 10),
            TocEntryDraft("乙", 2, 5),
            TocEntryDraft("丙", 2, 20)
        )
        val (repaired, count) = TocRepair.repair(entries)
        assertEquals(1, count)
        assertEquals(10, repaired[1].offset)
        assertEquals(20, repaired[2].offset)
    }

    @Test
    fun `修复不丢条目且连续倒退全夹平`() {
        val entries = listOf(
            TocEntryDraft("甲", 1, 30),
            TocEntryDraft("乙", 2, 20),
            TocEntryDraft("丙", 2, 10)
        )
        val (repaired, count) = TocRepair.repair(entries)
        assertEquals(3, entries.size)
        assertEquals(3, repaired.size)
        assertEquals(2, count)
        assertEquals(30, repaired[1].offset)
        assertEquals(30, repaired[2].offset)
    }

    @Test
    fun `草稿保留原始偏移`() {
        val entries = TocDraftBuilder.build(listOf(node(0, "卷一 天地", 1, 42)), setOf(1))
        assertEquals(42, entries[0].offset)
    }

    @Test
    fun `未限定层级时保留全部`() {
        val nodes = listOf(node(0, "卷一", 1, 0), node(1, "章一", 2, 1))
        val entries = TocDraftBuilder.build(nodes, emptySet())
        assertEquals(2, entries.size)
    }
}
