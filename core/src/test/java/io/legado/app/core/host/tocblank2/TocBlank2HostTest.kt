package io.legado.app.core.host.tocblank2

import io.legado.app.core.host.tocblank2.Blank2Event
import io.legado.app.core.host.tocblank2.Blank2Stage
import io.legado.app.core.host.tocblank2.Blank2Row
import io.legado.app.core.host.tocblank2.TocBlank2Host
import io.legado.app.core.host.tocblank2.TocBlank2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录空态（tocblank2）单测：断言三种空态与失败态的文案键、建议键与统计口径。
 */
class TocBlank2HostTest {

    private fun host() = TocBlank2Host()

    private fun sample(): List<Blank2Row> = listOf(
        Blank2Row("r", "卷首", 1, ""),
        Blank2Row("a", "第一章", 2, "r"),
        Blank2Row("a1", "第一节", 3, "a"),
        Blank2Row("b", "第二章", 2, "r"),
    )

    @Test
    fun `empty rows settle empty with empty copy key`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(emptyList(), emptySet(), 1000L))
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals("toc.blank.empty", h.state.presentation.copyKey)
    }

    @Test
    fun `empty presentation carries empty suggestion key`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(emptyList(), emptySet(), 1000L))
        assertEquals("toc.blank.empty.hint", h.state.presentation.suggestion)
    }

    @Test
    fun `all collapsed resolves to collapsed copy key`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("r"), 1000L))
        assertEquals("toc.blank.collapsed", h.state.presentation.copyKey)
        assertEquals("toc.blank.collapsed.hint", h.state.presentation.suggestion)
    }

    @Test
    fun `all collapsed keeps only roots visible`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("r"), 1000L))
        assertEquals("toc.blank.collapsed", h.state.presentation.copyKey)
        assertTrue(h.state.collapsed.contains("r"))
    }

    @Test
    fun `illegal level zero resolves illegal copy key`() {
        val h = host()
        val raw = listOf(Blank2Row("x", "越界章", 0, ""))
        h.dispatch(Blank2Event.DataReady(raw, emptySet(), 1000L))
        assertEquals(Blank2Stage.Degraded, h.stage)
        assertEquals("toc.blank.illegal", h.state.presentation.copyKey)
    }

    @Test
    fun `missing parent reference resolves illegal`() {
        val h = host()
        val raw = listOf(Blank2Row("a", "孤章", 1, "ghost"))
        h.dispatch(Blank2Event.DataReady(raw, emptySet(), 1000L))
        assertEquals("toc.blank.illegal", h.state.presentation.copyKey)
        assertEquals("toc.blank.illegal.hint", h.state.presentation.suggestion)
    }

    @Test
    fun `normal rows resolve ready with blank copy key`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), emptySet(), 1000L))
        assertEquals(Blank2Stage.Ready, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertEquals("", h.state.presentation.suggestion)
    }

    @Test
    fun `data missing resolves failed copy key`() {
        val h = host()
        h.dispatch(Blank2Event.DataMissing("disk miss", 1000L))
        assertEquals(Blank2Stage.Failed, h.stage)
        assertEquals("toc.blank.failed", h.state.presentation.copyKey)
        assertEquals("toc.blank.failed.hint", h.state.presentation.suggestion)
    }

    @Test
    fun `failed state retains reason`() {
        val h = host()
        h.dispatch(Blank2Event.DataMissing("disk miss", 1000L))
        assertEquals("disk miss", h.reason)
    }

    @Test
    fun `partially collapsed still ready`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("a"), 1000L))
        assertEquals(Blank2Stage.Ready, h.stage)
        assertEquals("", h.state.presentation.copyKey)
    }

    @Test
    fun `reset returns to empty presentation`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("r"), 1000L))
        h.dispatch(Blank2Event.Reset)
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals("toc.blank.empty", h.state.presentation.copyKey)
    }

    @Test
    fun `illegal classification beats all collapsed`() {
        val h = host()
        val raw = listOf(
            Blank2Row("r", "卷首", 1, ""),
            Blank2Row("a", "孤章", 1, "ghost"),
        )
        h.dispatch(Blank2Event.DataReady(raw, setOf("r"), 1000L))
        assertEquals("toc.blank.illegal", h.state.presentation.copyKey)
    }

    @Test
    fun `collapsed set is retained in state`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("a", "r"), 1000L))
        assertEquals(setOf("a", "r"), h.state.collapsed)
    }

    @Test
    fun `empty count increments on empty data`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(emptyList(), emptySet(), 1000L))
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `collapsed count increments on all collapsed`() {
        val h = host()
        h.dispatch(Blank2Event.DataReady(sample(), setOf("r"), 1000L))
        assertEquals(1, h.stats.collapsedCount)
    }

    @Test
    fun `illegal count increments on illegal hierarchy`() {
        val h = host()
        val raw = listOf(Blank2Row("x", "越界章", 9, ""))
        h.dispatch(Blank2Event.DataReady(raw, emptySet(), 1000L))
        assertEquals(1, h.stats.illegalCount)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `failed count increments on data missing`() {
        val h = host()
        h.dispatch(Blank2Event.DataMissing("offline", 1000L))
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val snap: Map<String, Int> = TocBlank2Stats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("emptyCount"))
        assertTrue(snap.containsKey("collapsedCount"))
        assertTrue(snap.containsKey("illegalCount"))
        assertTrue(snap.containsKey("failedCount"))
    }

    @Test
    fun `parent cycle detected as illegal`() {
        val h = host()
        val raw = listOf(
            Blank2Row("a", "甲", 1, "b"),
            Blank2Row("b", "乙", 1, "a"),
        )
        h.dispatch(Blank2Event.DataReady(raw, emptySet(), 1000L))
        assertEquals("toc.blank.illegal", h.state.presentation.copyKey)
    }
}
