package io.legado.app.core.host.annotlist

import io.legado.app.core.host.annotlist.AnnotEvent
import io.legado.app.core.host.annotlist.AnnotKind
import io.legado.app.core.host.annotlist.AnnotListHost
import io.legado.app.core.host.annotlist.AnnotListStats
import io.legado.app.core.host.annotlist.AnnotMark
import io.legado.app.core.host.annotlist.AnnotStage
import io.legado.app.core.host.annotlist.Annotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注列表状态机单测：逐条对照派单 §3 判据，断言均为具体值——改坏行为即变红。
 */
class AnnotListHostTest {

    private fun ann(
        id: String,
        bookId: String = "b1",
        chapter: Int = 0,
        offset: Int = 0,
        kind: AnnotKind = AnnotKind.HIGHLIGHT,
        note: String? = null,
    ): Annotation = Annotation(id, bookId, chapter, offset, kind, note)

    private fun hostWith(vararg items: Annotation): AnnotListHost {
        val h = AnnotListHost()
        h.dispatch(AnnotEvent.DataReady(items.toList()))
        return h
    }

    @Test
    fun `data ready sorts by book chapter offset kind ordinal`() {
        val h = hostWith(
            ann("a", "b1", 0, 1, AnnotKind.MARK),
            ann("b", "b1", 0, 1, AnnotKind.NOTE),
            ann("c", "b1", 0, 0, AnnotKind.HIGHLIGHT),
            ann("d", "b2", 0, 0, AnnotKind.UNDERLINE),
        )
        assertEquals(listOf("c", "b", "a", "d"), h.state.items.map { it.id })
    }

    @Test
    fun `empty kind filter shows all`() {
        val h = hostWith(
            ann("a", kind = AnnotKind.HIGHLIGHT),
            ann("b", kind = AnnotKind.NOTE),
        )
        h.dispatch(AnnotEvent.FilterKind(emptySet()))
        assertEquals(2, h.state.items.size)
        assertTrue(h.state.kindFilter.isEmpty())
    }

    @Test
    fun `kind filter shows only matching kinds`() {
        val h = hostWith(
            ann("a", kind = AnnotKind.HIGHLIGHT),
            ann("b", kind = AnnotKind.NOTE),
            ann("c", kind = AnnotKind.MARK),
        )
        h.dispatch(AnnotEvent.FilterKind(setOf(AnnotKind.NOTE, AnnotKind.MARK)))
        assertEquals(setOf("b", "c"), h.state.items.map { it.id }.toSet())
    }

    @Test
    fun `ask delete keeps list count unchanged`() {
        val h = hostWith(ann("a"), ann("b"), ann("c"))
        val before = h.state.items.size
        h.dispatch(AnnotEvent.AskDelete("b"))
        assertEquals(before, h.state.items.size)
        assertEquals("b", h.state.pendingDelete)
    }

    @Test
    fun `confirm delete removes after ask`() {
        val h = hostWith(ann("a"), ann("b"), ann("c"))
        h.dispatch(AnnotEvent.AskDelete("b"))
        h.dispatch(AnnotEvent.ConfirmDelete)
        assertEquals(setOf("a", "c"), h.state.items.map { it.id }.toSet())
        assertNull(h.state.pendingDelete)
    }

    @Test
    fun `cancel delete clears pending and keeps item`() {
        val h = hostWith(ann("a"), ann("b"))
        h.dispatch(AnnotEvent.AskDelete("b"))
        h.dispatch(AnnotEvent.CancelDelete)
        assertEquals(2, h.state.items.size)
        assertNull(h.state.pendingDelete)
    }

    @Test
    fun `confirm delete with no pending invalid and deletes nothing`() {
        val h = hostWith(ann("a"), ann("b"))
        h.dispatch(AnnotEvent.ConfirmDelete)
        assertEquals(AnnotMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(2, h.state.items.size)
    }

    @Test
    fun `ask delete unknown id invalid and pending unchanged`() {
        val h = hostWith(ann("a"), ann("b"))
        h.dispatch(AnnotEvent.AskDelete("a"))
        h.dispatch(AnnotEvent.AskDelete("nope"))
        assertEquals(AnnotMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("a", h.state.pendingDelete)
    }

    @Test
    fun `same position different kinds coexist`() {
        val h = hostWith(
            ann("a", "b1", 0, 5, AnnotKind.HIGHLIGHT),
            ann("b", "b1", 0, 5, AnnotKind.NOTE),
            ann("c", "b1", 0, 5, AnnotKind.MARK),
        )
        assertEquals(3, h.state.items.size)
    }

    @Test
    fun `duplicate id keeps first and counts deduped`() {
        val h = hostWith(
            ann("a", kind = AnnotKind.HIGHLIGHT, note = "首条"),
            ann("a", kind = AnnotKind.NOTE, note = "重复"),
        )
        assertEquals(1, h.state.items.size)
        assertEquals("首条", h.state.items.first().note)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(AnnotStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears annotations filter and pending`() {
        val h = hostWith(ann("a"), ann("b"))
        h.dispatch(AnnotEvent.FilterKind(setOf(AnnotKind.NOTE)))
        h.dispatch(AnnotEvent.AskDelete("a"))
        h.dispatch(AnnotEvent.Reset)
        assertEquals(AnnotStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertTrue(h.state.kindFilter.isEmpty())
        assertNull(h.state.pendingDelete)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(ann("a"))
        h.dispatch(AnnotEvent.DataMissing("批注源断了"))
        assertEquals(AnnotStage.Failed, h.stage)
        assertEquals("批注源断了", h.reason)
    }

    @Test
    fun `second ask delete replaces pending target`() {
        val h = hostWith(ann("a"), ann("b"), ann("c"))
        h.dispatch(AnnotEvent.AskDelete("a"))
        h.dispatch(AnnotEvent.AskDelete("c"))
        assertEquals("c", h.state.pendingDelete)
        h.dispatch(AnnotEvent.ConfirmDelete)
        assertEquals(setOf("a", "b"), h.state.items.map { it.id }.toSet())
    }

    @Test
    fun `delete under active filter keeps filter`() {
        val h = hostWith(
            ann("a", kind = AnnotKind.HIGHLIGHT),
            ann("b", kind = AnnotKind.NOTE),
        )
        h.dispatch(AnnotEvent.FilterKind(setOf(AnnotKind.HIGHLIGHT)))
        h.dispatch(AnnotEvent.AskDelete("a"))
        h.dispatch(AnnotEvent.ConfirmDelete)
        assertEquals(setOf(AnnotKind.HIGHLIGHT), h.state.kindFilter)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(ann("a"), ann("a"))
        h.dispatch(AnnotEvent.ConfirmDelete)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["invalidCount"])
        val empty = AnnotListStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `reset retains deduped and invalid counters but clears state`() {
        val h = hostWith(ann("a"), ann("a"))
        h.dispatch(AnnotEvent.AskDelete("nope"))
        h.dispatch(AnnotEvent.Reset)
        assertEquals(1, h.stats.snapshot()["dedupedCount"])
        assertEquals(1, h.stats.snapshot()["invalidCount"])
        assertTrue(h.state.items.isEmpty())
        assertTrue(h.state.kindFilter.isEmpty())
        assertNull(h.state.pendingDelete)
    }

    @Test
    fun `filter with no match lands empty with no match reason`() {
        val h = hostWith(ann("a", kind = AnnotKind.HIGHLIGHT))
        h.dispatch(AnnotEvent.FilterKind(setOf(AnnotKind.NOTE)))
        assertEquals(AnnotStage.Empty, h.stage)
        assertEquals(AnnotListHost.REASON_NO_MATCH, h.reason)
    }

    @Test
    fun `failed stage rejects later ask delete without clearing reason`() {
        val h = hostWith(ann("a"))
        h.dispatch(AnnotEvent.DataMissing("批注源断了"))
        h.dispatch(AnnotEvent.AskDelete("a"))
        assertEquals(AnnotStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("批注源断了", h.reason)
    }

    @Test
    fun `empty data ready and fresh host start empty`() {
        val h = AnnotListHost()
        h.dispatch(AnnotEvent.DataReady(emptyList()))
        assertEquals(AnnotStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `failed stage confirm delete marks invalid and keeps failed`() {
        val h = hostWith(ann("a"))
        h.dispatch(AnnotEvent.DataMissing("断了"))
        h.dispatch(AnnotEvent.ConfirmDelete)
        assertEquals(AnnotStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }
}
