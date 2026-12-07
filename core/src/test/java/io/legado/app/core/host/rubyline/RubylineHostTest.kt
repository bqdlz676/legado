package io.legado.app.core.host.rubyline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubyline 行排纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubylineHostTest {

    @Test
    fun `fit row splits slack evenly and baseline below top pad`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 5, 1000L))
        assertEquals(RubylineStage.Ready, h.stage)
        assertEquals(RubyLineMark.FIT, h.lastMark)
        assertEquals(8, h.state.capacity)
        assertEquals(1, h.state.lineCount)
        assertEquals(5, h.state.topPad)
        assertEquals(5, h.state.bottomPad)
        assertEquals(25, h.state.baselineOffset)
    }

    @Test
    fun `odd slack remainder goes to bottom pad`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 31, 100, 12, 1, 1000L))
        assertEquals(5, h.state.topPad)
        assertEquals(6, h.state.bottomPad)
        assertEquals(25, h.state.baselineOffset)
    }

    @Test
    fun `tight line has zero vertical slack`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 20, 100, 12, 3, 1000L))
        assertEquals(RubylineStage.Ready, h.stage)
        assertEquals(RubyLineMark.TIGHT, h.lastMark)
        assertEquals(0, h.state.topPad)
        assertEquals(0, h.state.bottomPad)
        assertEquals(20, h.state.baselineOffset)
    }

    @Test
    fun `unit taller than line degrades overflow`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(30, 20, 100, 12, 3, 1000L))
        assertEquals(RubylineStage.Degraded, h.stage)
        assertEquals(RubyLineMark.OVERFLOW, h.lastMark)
        assertEquals(1, h.stats.overflowBatches)
    }

    @Test
    fun `non positive dimension fails`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(0, 20, 100, 12, 3, 1000L))
        assertEquals(RubylineStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero unit count lands empty`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 0, 1000L))
        assertEquals(RubylineStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
    }

    @Test
    fun `capacity divides width by unit width flooring`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 50, 12, 4, 1000L))
        assertEquals(4, h.state.capacity)
    }

    @Test
    fun `line count rounds up across capacity`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 10, 1000L))
        assertEquals(8, h.state.capacity)
        assertEquals(2, h.state.lineCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 5, 1000L))
        h.dispatch(RubylineEvent.Reset)
        assertEquals(RubylineStage.Empty, h.stage)
        assertEquals(0, h.state.lineCount)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `unit wider than row width degrades with zero capacity`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 10, 12, 2, 1000L))
        assertEquals(RubylineStage.Degraded, h.stage)
        assertEquals(0, h.state.capacity)
        assertEquals(0, h.state.lineCount)
    }

    @Test
    fun `rows share identical vertical metrics`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 33, 100, 12, 10, 1000L))
        assertEquals(2, h.state.rows.size)
        for (row in h.state.rows) {
            assertEquals(6, row.topPad)
            assertEquals(7, row.bottomPad)
            assertEquals(26, row.baselineOffset)
        }
    }

    @Test
    fun `tight batch stat increments on zero slack`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 20, 100, 12, 3, 1000L))
        assertEquals(1, h.stats.tightBatches)
        assertEquals(0, h.stats.overflowBatches)
    }

    @Test
    fun `stats snapshot baseline zeros and records fit`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 5, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fitBatches"])
        assertTrue(RubylineStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubylineHost()
        h.dispatch(RubylineEvent.Line(-1, 20, 100, 12, 3, 1000L))
        h.dispatch(RubylineEvent.Line(20, 30, 100, 12, 3, 2000L))
        assertEquals(RubylineStage.Failed, h.stage)
        assertEquals(RubyLineMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }
}
