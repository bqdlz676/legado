package io.legado.app.core.host.omennote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象条目单测：正例（归档、重复合并累加）/ 边界（空序列、年份缺省）/
 * 非法（源缺失、复位）三类齐，断言均为具体值。
 */
class OmennoteHostTest {

    private fun hostWith(vararg items: NoteItem): OmennoteHost {
        val h = OmennoteHost()
        h.dispatch(OmennoteEvent.NoteReady(items.toList(), 1796619104000L))
        return h
    }

    private fun item(omen: String, source: String, year: Int, response: String) =
        NoteItem(omen = omen, source = source, year = year, response = response)

    @Test
    fun `single note archives once with occurrence one`() {
        val h = hostWith(item("彗星", "春秋", 7, "占曰大水"))
        assertEquals(NoteStage.Ready, h.stage)
        assertEquals(1, h.state.entryCount)
        assertEquals(1, h.state.entries.first().occurrence)
    }

    @Test
    fun `duplicate same key merges and accumulates occurrence`() {
        val h = hostWith(
            item("彗星", "春秋", 1, "初见"),
            item("彗星", "春秋", 1, "再见"),
        )
        assertEquals(NoteStage.Ready, h.stage)
        assertEquals(1, h.state.entryCount)
        assertEquals(2, h.state.entries.first().occurrence)
        assertEquals(1, h.stats.mergedCount)
    }

    @Test
    fun `different omen keeps separate entries`() {
        val h = hostWith(
            item("彗星", "春秋", 1, "大水"),
            item("流星", "左传", 2, "山崩"),
        )
        assertEquals(2, h.state.entryCount)
        assertEquals("彗星", h.state.entries[0].omen)
        assertEquals("流星", h.state.entries[1].omen)
    }

    @Test
    fun `same omen different source keeps separate entries`() {
        val h = hostWith(
            item("白虹", "晋书", 3, "兵象"),
            item("白虹", "宋书", 3, "臣忧"),
        )
        assertEquals(2, h.state.entryCount)
        assertEquals("晋书", h.state.entries[0].source)
    }

    @Test
    fun `missing year degrades entry`() {
        val h = hostWith(item("妖星", "杂记", OmennoteHost.YEAR_MISSING, "不详"))
        assertEquals(NoteStage.Degraded, h.stage)
        assertEquals(0, h.state.entries.first().year)
    }

    @Test
    fun `empty item list settles empty`() {
        val h = OmennoteHost()
        h.dispatch(OmennoteEvent.NoteReady(emptyList(), 1L))
        assertEquals(NoteStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `note missing fails with reason`() {
        val h = hostWith(item("彗星", "春秋", 1, "大水"))
        h.dispatch(OmennoteEvent.NoteMissing("记录源断了"))
        assertEquals(NoteStage.Failed, h.stage)
        assertEquals("记录源断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(item("彗星", "春秋", 1, "大水"))
        h.dispatch(OmennoteEvent.Reset)
        assertEquals(NoteStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.entryCount)
    }

    @Test
    fun `response text survives in entry`() {
        val h = hostWith(item("星陨", "国语", 4, "岐山崩"))
        assertEquals("岐山崩", h.state.entries.first().response)
    }

    @Test
    fun `triple same key reaches occurrence three`() {
        val h = hostWith(
            item("日食", "尚书", 5, "避殿"),
            item("日食", "尚书", 5, "减膳"),
            item("日食", "尚书", 5, "赦罪"),
        )
        assertEquals(1, h.state.entryCount)
        assertEquals(3, h.state.entries.first().occurrence)
        assertEquals(2, h.stats.mergedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(
            item("彗星", "春秋", 1, "大水"),
            item("彗星", "春秋", 1, "再见"),
        )
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["entryCount"])
        assertEquals(1, snap["mergedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
        assertFalse(snap.values.any { it < 0 })
        val empty = OmennoteStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `noted at retains now ms`() {
        val h = hostWith(item("彗星", "春秋", 1, "大水"))
        h.dispatch(OmennoteEvent.NoteReady(listOf(item("流星", "左传", 2, "山崩")), 4242L))
        assertEquals(4242L, h.state.notedAt)
    }

    @Test
    fun `mixed batch counts duplicate pair and distinct entry`() {
        val h = hostWith(
            item("彗星", "春秋", 1, "甲"),
            item("彗星", "春秋", 1, "乙"),
            item("月食", "汉书", 6, "丙"),
        )
        assertEquals(2, h.state.entryCount)
        assertEquals(1, h.state.mergedCount)
        assertEquals(2, h.state.entries[0].occurrence)
        assertEquals(1, h.state.entries[1].occurrence)
    }

    @Test
    fun `last mark and reason track stage`() {
        val ready = hostWith(item("彗星", "春秋", 1, "大水"))
        assertEquals(NoteMark.PLAIN, ready.lastMark)
        assertEquals("", ready.reason)

        val degraded = hostWith(item("妖星", "杂记", OmennoteHost.YEAR_MISSING, "不详"))
        assertEquals(NoteMark.DEGRADED, degraded.lastMark)

        val failed = hostWith(item("彗星", "春秋", 1, "大水"))
        failed.dispatch(OmennoteEvent.NoteMissing("记录源断了"))
        assertEquals(NoteMark.INVALID, failed.lastMark)
        assertEquals("记录源断了", failed.reason)
    }

    @Test
    fun `event total accumulates and zero branches stay zero`() {
        val h = hostWith(item("彗星", "春秋", 1, "大水"))
        h.dispatch(OmennoteEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["unknownCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
    }
}
