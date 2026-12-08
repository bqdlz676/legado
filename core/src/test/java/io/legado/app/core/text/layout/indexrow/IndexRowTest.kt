package io.legado.app.core.text.layout.indexrow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章名索引分区单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ①–⑪：空章名剔出、未知层级回落、孤儿卷单独成组、上限非法回落、前缀裁切拼回、
 * 无前缀留痕、按卷归组层级保序、非连续同卷合并、空集与超上限、反查命中与种类标记、统计对账。
 */
class IndexRowTest {

    private fun chapter(id: String, title: String, volumeId: String? = null): Entry =
        Entry.of(id, title, volumeId = volumeId, levelRaw = "CHAPTER")

    @Test
    fun `空章名判invalid且剔出索引`() {
        val blank = Entry.of("blank", "   ", levelRaw = "CHAPTER")
        assertTrue(blank.invalid)

        val kept = chapter("kept", "第一回 甄士隐")
        val grouped = Grouped.group(listOf(blank, kept))
        val ids = grouped.groups.flatMap { it.rows }.map { it.entry.id }
        assertFalse(ids.contains("blank"))
        assertEquals(listOf("kept"), ids)
    }

    @Test
    fun `层级未知回落CHAPTER标assumed`() {
        val unknown = Entry.of("u1", "楔子", levelRaw = "PROLOGUE")
        assertEquals(RowLevel.CHAPTER, unknown.level)
        assertTrue(unknown.assumed)
    }

    @Test
    fun `无卷章标orphanVolume并单独成组`() {
        val orphan = chapter("o1", "序")
        assertTrue(orphan.orphanVolume)

        val sibling = chapter("c1", "第一回 甄士隐", volumeId = "volA")
        val grouped = Grouped.group(listOf(orphan, sibling))
        val orphanGroup = grouped.groups.first { it.rows.first().entry.id == "o1" }
        assertEquals(1, orphanGroup.rows.size)
        assertTrue(orphanGroup.rows.first().orphan)
    }

    @Test
    fun `前缀上限小于等于零判invalid回落默认八`() {
        val entry = Entry.of("p1", "第一千二百三十四回 贾宝玉", levelRaw = "CHAPTER")

        val zero = Split.split(entry, 0)
        assertTrue(zero.invalid)
        val negative = Split.split(entry, -3)
        assertTrue(negative.invalid)

        // 回落默认 8：九字前缀仍超上限，prefixCut 留痕且完整前缀留存。
        assertTrue(zero.prefixCut)
        assertEquals(9, zero.prefix.length)
    }

    @Test
    fun `前缀超上限标prefixCut且拼回逐字等于原文`() {
        val entry = Entry.of("p2", "第一千二百三十四回 贾宝玉神游", levelRaw = "CHAPTER")
        val row = Split.split(entry, 4)

        assertTrue(row.prefixCut)
        assertFalse(row.noPrefix)
        assertEquals("第一千二百三十四回", row.prefix)
        assertEquals(row.raw, row.prefix + row.body)
    }

    @Test
    fun `无前缀章名标noPrefix`() {
        val entry = chapter("n1", "序")
        val row = Split.split(entry)

        assertTrue(row.noPrefix)
        assertEquals("", row.prefix)
        assertEquals("序", row.body)
    }

    @Test
    fun `按卷归组组内WORK在前其余保序`() {
        val work = Entry.of("w1", "红楼梦", volumeId = "volA", levelRaw = "WORK")
        val chap2 = chapter("c2", "第二回 贾夫人", volumeId = "volA")
        val volume = Entry.of("v1", "第一卷 甄士隐", volumeId = "volA", levelRaw = "VOLUME")
        val chap1 = chapter("c1", "第一回 甄士隐", volumeId = "volA")

        val grouped = Grouped.group(listOf(work, chap2, volume, chap1))
        assertEquals(1, grouped.groups.size)
        val ids = grouped.groups.first().rows.map { it.entry.id }
        assertEquals(listOf("w1", "v1", "c2", "c1"), ids)
    }

    @Test
    fun `同卷非连续复现并回首次位置标merged`() {
        val c1 = chapter("c1", "第一回 甄士隐", volumeId = "volA")
        val c2 = chapter("c2", "第二回 贾夫人", volumeId = "volB")
        val c3 = chapter("c3", "第三回 托内兄", volumeId = "volA")

        val grouped = Grouped.group(listOf(c1, c2, c3))
        assertEquals(2, grouped.groups.size)

        val firstVolA = grouped.groups.first { it.volumeId == "volA" }
        assertTrue(firstVolA.merged)
        assertEquals(listOf("c1", "c3"), firstVolA.rows.map { it.entry.id })
        assertEquals(1, grouped.mergedCount)
    }

    @Test
    fun `空输入标empty组数超上限标overCap`() {
        val empty = Grouped.group(emptyList())
        assertTrue(empty.empty)
        assertTrue(empty.groups.isEmpty())

        val c1 = chapter("c1", "第一回", volumeId = "volA")
        val c2 = chapter("c2", "第二回", volumeId = "volB")
        val c3 = chapter("c3", "第三回", volumeId = "volC")
        val capped = Grouped.group(listOf(c1, c2, c3), cap = 2)
        assertTrue(capped.overCap)
        assertEquals(3, capped.groups.size)
    }

    @Test
    fun `反查命中给组号序号未命中返null并留种类标记`() {
        val work = Entry.of("w1", "红楼梦", levelRaw = "WORK")
        val orphan = chapter("o1", "序")
        val c1 = chapter("c1", "第一回 甄士隐", volumeId = "volA")
        val grouped = Grouped.group(listOf(work, orphan, c1))

        val hitC1 = requireNotNull(Lookup.lookup(grouped, "c1")) { "检索命中应非空" }
        assertEquals(2, hitC1.groupIndex)
        assertEquals(0, hitC1.rowIndex)
        assertFalse(hitC1.workHit)
        assertFalse(hitC1.orphanHit)

        assertNull(Lookup.lookup(grouped, "missing"))

        val hitWork = requireNotNull(Lookup.lookup(grouped, "w1")) { "检索命中应非空" }
        assertTrue(hitWork.workHit)
        assertFalse(hitWork.orphanHit)

        val hitOrphan = requireNotNull(Lookup.lookup(grouped, "o1")) { "检索命中应非空" }
        assertTrue(hitOrphan.orphanHit)
    }

    @Test
    fun `统计快照与输入逐项对账`() {
        val blank = Entry.of("blank", "", levelRaw = "CHAPTER")
        val unknown = Entry.of("u1", "楔子", levelRaw = "PROLOGUE")
        val work = Entry.of("w1", "红楼梦", levelRaw = "WORK")
        val orphan = chapter("o1", "序")
        val c1 = chapter("c1", "第一回 甄士隐", volumeId = "volA")
        val c2 = chapter("c2", "第二回 贾夫人", volumeId = "volB")

        val entries = listOf(blank, unknown, work, orphan, c1, c2)
        val grouped = Grouped.group(entries)
        val splits = entries.filter { it.title.isNotBlank() }.map { Split.split(it) }
        val hits = listOf(
            Lookup.lookup(grouped, "c1"),
            Lookup.lookup(grouped, "w1"),
            Lookup.lookup(grouped, "nope"),
        )
        val stats = IndexStats.summarize(entries, grouped, splits, hits)

        assertEquals(6, stats.entryCount)
        assertEquals(5, stats.groupedEntryCount)
        assertEquals(5, stats.groupCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(2, stats.orphanVolumeCount)
        assertEquals(0, stats.prefixCutCount)
        assertEquals(3, stats.noPrefixCount)
        assertEquals(0, stats.mergedCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(1, stats.missCount)
        assertEquals(1, stats.workHitCount)
        assertEquals(0, stats.orphanHitCount)
        assertEquals(1, stats.maxPerGroup)
        assertEquals(5, stats.splitCount)
        assertEquals(1f, stats.averagePerGroup, 1e-6f)
    }
}
