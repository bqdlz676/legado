package io.legado.app.core.host.notefilter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 筛选组合单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class NoteFilterHostTest {

    private fun entry(
        id: String,
        kind: NoteFilterKind = NoteFilterKind.UNDERLINE,
        text: String = "",
        chapter: Int = 0,
        offset: Int = 0,
    ): FilterEntry = FilterEntry(id, kind, chapter, offset, text)

    private fun hostWith(vararg items: FilterEntry): NoteFilterHost {
        val h = NoteFilterHost()
        h.dispatch(FilterEvent.DataReady(items.toList()))
        return h
    }

    private fun hits(h: NoteFilterHost): List<FilterEntry> = when (val s = h.state) {
        is FilterState.Ready -> s.hits
        is FilterState.Degraded -> s.hits
        is FilterState.Empty -> emptyList()
        is FilterState.Failed -> emptyList()
    }

    private fun hitCount(h: NoteFilterHost): Int = when (val s = h.state) {
        is FilterState.Ready -> s.hitCount
        is FilterState.Degraded -> s.hitCount
        is FilterState.Empty -> -1
        is FilterState.Failed -> -1
    }

    private fun conditionCount(h: NoteFilterHost): Int = when (val s = h.state) {
        is FilterState.Ready -> s.conditionCount
        is FilterState.Degraded -> s.conditionCount
        is FilterState.Empty -> -1
        is FilterState.Failed -> -1
    }

    @Test
    fun `empty kind set shows all`() {
        val h = hostWith(
            entry("a", NoteFilterKind.UNDERLINE),
            entry("b", NoteFilterKind.THOUGHT),
            entry("c", NoteFilterKind.BOOKMARK),
        )
        h.dispatch(FilterEvent.ApplyKind(emptySet()))
        assertEquals(3, hits(h).size)
    }

    @Test
    fun `kind filter keeps only matching kinds`() {
        val h = hostWith(
            entry("a", NoteFilterKind.UNDERLINE),
            entry("b", NoteFilterKind.THOUGHT),
            entry("c", NoteFilterKind.BOOKMARK),
            entry("d", NoteFilterKind.THOUGHT),
        )
        h.dispatch(FilterEvent.ApplyKind(setOf(NoteFilterKind.THOUGHT)))
        assertEquals(setOf("b", "d"), hits(h).map { it.id }.toSet())
    }

    @Test
    fun `keyword filters by contains`() {
        val h = hostWith(
            entry("a", text = "江水东流"),
            entry("b", text = "青山依旧"),
            entry("c", text = "江流石不转"),
        )
        h.dispatch(FilterEvent.ApplyKeyword("江"))
        assertEquals(setOf("a", "c"), hits(h).map { it.id }.toSet())
    }

    @Test
    fun `kind and keyword intersection`() {
        val h = hostWith(
            entry("a", NoteFilterKind.UNDERLINE, "江水流"),
            entry("b", NoteFilterKind.THOUGHT, "江水流"),
            entry("c", NoteFilterKind.UNDERLINE, "青山"),
        )
        h.dispatch(FilterEvent.ApplyKind(setOf(NoteFilterKind.UNDERLINE)))
        h.dispatch(FilterEvent.ApplyKeyword("江"))
        assertEquals(listOf("a"), hits(h).map { it.id })
    }

    @Test
    fun `empty keyword shows all`() {
        val h = hostWith(
            entry("a", text = "甲"),
            entry("b", text = "乙"),
        )
        h.dispatch(FilterEvent.ApplyKeyword(""))
        assertEquals(2, hits(h).size)
    }

    @Test
    fun `hit count equals hits size`() {
        val h = hostWith(
            entry("a", NoteFilterKind.THOUGHT, "雪"),
            entry("b", NoteFilterKind.UNDERLINE, "雪"),
            entry("c", NoteFilterKind.BOOKMARK, "风"),
        )
        h.dispatch(FilterEvent.ApplyKeyword("雪"))
        assertEquals(hits(h).size, hitCount(h))
        assertEquals(2, hitCount(h))
    }

    @Test
    fun `condition count zero when no active`() {
        val h = hostWith(entry("a", text = "甲"))
        assertEquals(0, conditionCount(h))
    }

    @Test
    fun `condition count one kind only`() {
        val h = hostWith(entry("a", NoteFilterKind.THOUGHT))
        h.dispatch(FilterEvent.ApplyKind(setOf(NoteFilterKind.THOUGHT)))
        assertEquals(1, conditionCount(h))
    }

    @Test
    fun `condition count two when both active`() {
        val h = hostWith(entry("a", NoteFilterKind.THOUGHT, "甲"))
        h.dispatch(FilterEvent.ApplyKind(setOf(NoteFilterKind.THOUGHT)))
        h.dispatch(FilterEvent.ApplyKeyword("甲"))
        assertEquals(2, conditionCount(h))
    }

    @Test
    fun `no match yields Empty with no match reason`() {
        val h = hostWith(entry("a", text = "甲"))
        h.dispatch(FilterEvent.ApplyKeyword("不存在的词"))
        assertEquals(FilterStage.Empty, h.stage)
        assertEquals(NoteFilterHost.REASON_NO_MATCH, h.reason)
    }

    @Test
    fun `clear filter restores all`() {
        val h = hostWith(
            entry("a", NoteFilterKind.THOUGHT, "甲"),
            entry("b", NoteFilterKind.UNDERLINE, "乙"),
        )
        h.dispatch(FilterEvent.ApplyKind(setOf(NoteFilterKind.THOUGHT)))
        h.dispatch(FilterEvent.ApplyKeyword("甲"))
        assertEquals(1, hits(h).size)
        h.dispatch(FilterEvent.ClearFilter)
        assertEquals(2, hits(h).size)
        assertEquals(0, conditionCount(h))
    }

    @Test
    fun `data missing yields Failed with reason`() {
        val h = hostWith(entry("a"))
        h.dispatch(FilterEvent.DataMissing("批注源断了"))
        assertEquals(FilterStage.Failed, h.stage)
        assertEquals("批注源断了", h.reason)
    }

    @Test
    fun `duplicate id keeps first and counts deduped`() {
        val h = hostWith(
            entry("a", text = "首条"),
            entry("a", text = "重复"),
        )
        assertEquals(1, hits(h).size)
        assertEquals("首条", hits(h).first().text)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(FilterStage.Degraded, h.stage)
    }

    @Test
    fun `apply event under Failed stage marked invalid and snapshot kept`() {
        val h = hostWith(entry("a"))
        h.dispatch(FilterEvent.DataMissing("断了"))
        h.dispatch(FilterEvent.ApplyKeyword("词"))
        assertEquals(FilterMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FilterStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot baseline and counters`() {
        val h = hostWith(
            entry("a", chapter = -1),
            entry("a", text = "重复"),
        )
        val snap = h.stats.snapshot()
        // eventTotal 按 dispatch 事件计（NoteFilterHost.kt L51）：本批仅一次 DataReady，共 1，不按条目数计。
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["dedupedCount"])
        assertTrue(NoteFilterStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `negative offset rejected and snapshot six keys`() {
        val h = hostWith(entry("a", offset = -5))
        assertEquals(FilterStage.Empty, h.stage)
        assertEquals(NoteFilterHost.REASON_EMPTY, h.reason)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(6, h.stats.snapshot().size)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.missingChapterCount)
    }

    @Test
    fun `reset keeps rejection ledger`() {
        val h = hostWith(entry("a", chapter = -1))
        h.dispatch(FilterEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FilterStage.Empty, h.stage)
    }
}
