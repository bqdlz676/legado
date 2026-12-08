package io.legado.app.core.host.relicnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 考据条目单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RelicnoteHostTest {

    private fun host() = RelicnoteHost()

    @Test
    fun `two valid sources yield Ready entry`() {
        val h = host()
        val state = h.note("n1", "铜炉", listOf(
            SourceRef("本草", "卷一", 3),
            SourceRef("艺文", "上篇", 11),
        ))
        val ready = state as RelicnoteState.Ready
        assertEquals("n1", ready.entry.relicId)
        assertEquals("铜炉", ready.entry.relicName)
        assertEquals(2, ready.entry.sources.size)
        assertEquals(0, ready.entry.missingSources)
    }

    @Test
    fun `duplicate source triple merged into one`() {
        val h = host()
        val state = h.note("n2", "玉杯", listOf(
            SourceRef("史记", "本纪", 7),
            SourceRef("史记", "本纪", 7),
        ))
        val ready = state as RelicnoteState.Ready
        assertEquals(1, ready.entry.sources.size)
    }

    @Test
    fun `valid sources preserve first appearance order`() {
        val h = host()
        val state = h.note("n3", "石砚", listOf(
            SourceRef("唐书", "志", 1),
            SourceRef("宋书", "志", 5),
        ))
        val ready = state as RelicnoteState.Ready
        assertEquals(listOf("唐书", "宋书"), ready.entry.sources.map { it.book })
    }

    @Test
    fun `blank chapter source counted missing and excluded`() {
        val h = host()
        val state = h.note("n4", "木简", listOf(
            SourceRef("逸周书", "  ", 2),
            SourceRef("国语", "周语", 9),
        ))
        val degraded = state as RelicnoteState.Degraded
        assertEquals(1, degraded.missingSources)
        assertEquals(1, degraded.entry.sources.size)
    }

    @Test
    fun `negative offset source counted missing`() {
        val h = host()
        val state = h.note("n5", "铁剑", listOf(SourceRef("越绝书", "外传记", -1)))
        val degraded = state as RelicnoteState.Degraded
        assertEquals(1, degraded.missingSources)
        assertTrue(degraded.entry.sources.isEmpty())
    }

    @Test
    fun `empty source list yields Degraded`() {
        val h = host()
        val state = h.note("n6", "瓷瓶", emptyList())
        val degraded = state as RelicnoteState.Degraded
        assertEquals(1, degraded.missingSources)
        assertTrue(degraded.entry.sources.isEmpty())
    }

    @Test
    fun `multiple missing sources all counted`() {
        val h = host()
        val state = h.note("n7", "铜镜", listOf(
            SourceRef("", "篇目", 0),
            SourceRef("拾遗记", "", 4),
            SourceRef("博物志", "杂说", 8),
        ))
        val degraded = state as RelicnoteState.Degraded
        assertEquals(2, degraded.missingSources)
        assertEquals(1, degraded.entry.sources.size)
    }

    @Test
    fun `degraded entry still exposes valid sources`() {
        val h = host()
        val state = h.note("n8", "漆器", listOf(
            SourceRef("盐铁论", "本议", 3),
            SourceRef("考工记", "", 0),
        ))
        val degraded = state as RelicnoteState.Degraded
        assertEquals("盐铁论", degraded.entry.sources.single().book)
        assertEquals(3, degraded.entry.sources.single().offset)
    }

    @Test
    fun `blank relic id yields Failed`() {
        val h = host()
        val state = h.note("", "铜炉", listOf(SourceRef("书", "章", 0)))
        val failed = state as RelicnoteState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank relic name yields Failed`() {
        val h = host()
        val state = h.note("n9", "  ", listOf(SourceRef("书", "章", 0)))
        assertTrue(state is RelicnoteState.Failed)
    }

    @Test
    fun `stats snapshot accumulates notes and misses`() {
        val h = host()
        h.note("n10", "铜炉", listOf(SourceRef("书", "章", 0)))
        h.note("n11", "玉杯", emptyList())
        val snap = h.stats().snapshot()
        assertEquals(2, snap.notes)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.misses)
    }

    @Test
    fun `stage maps Failed after invalid input`() {
        val h = host()
        h.note(" ", "铜炉", emptyList())
        assertEquals(RelicnoteStage.Failed, h.stage())
    }

    @Test
    fun `zero offset is kept valid at lower boundary`() {
        val h = host()
        val state = h.note("n12", "铜权", listOf(SourceRef("本草", "卷首", 0)))
        val ready = state as RelicnoteState.Ready
        assertEquals(1, ready.entry.sources.size)
        assertEquals(0, ready.entry.sources.single().offset)
        assertEquals(0, ready.entry.missingSources)
    }

    @Test
    fun `same triple deduped but distinct offset kept`() {
        val h = host()
        val state = h.note("n13", "玉圭", listOf(
            SourceRef("周礼", "考工", 2),
            SourceRef("周礼", "考工", 2),
            SourceRef("周礼", "考工", 9),
        ))
        val ready = state as RelicnoteState.Ready
        assertEquals(2, ready.entry.sources.size)
        assertEquals(listOf(2, 9), ready.entry.sources.map { it.offset })
    }
}
