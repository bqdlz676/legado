package io.legado.app.core.host.inkdag

import io.legado.app.core.host.inkdag.DagEvent
import io.legado.app.core.host.inkdag.DagMark
import io.legado.app.core.host.inkdag.DagStage
import io.legado.app.core.host.inkdag.DagStroke
import io.legado.app.core.host.inkdag.InkPoint
import io.legado.app.core.host.inkdag.InkdagHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔画接续成链单测：断言均为具体值——改坏行为即变红。
 */
class InkdagHostTest {

    private fun p(x: Int, y: Int): InkPoint = InkPoint(x, y)

    private fun stroke(id: String, vararg pts: InkPoint): DagStroke = DagStroke(id, pts.toList())

    private fun hostReady(strokes: List<DagStroke>, thresholdSq: Long): InkdagHost {
        val h = InkdagHost()
        h.dispatch(DagEvent.GraphReady(strokes, thresholdSq))
        return h
    }

    @Test
    fun `two strokes touching end to start form one chain`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(10, 0), p(20, 0)),
            ),
            0L,
        )
        assertEquals(listOf(listOf("a", "b")), h.state.chains)
        assertTrue(h.state.isolated.isEmpty())
        assertEquals(1, h.stats.chainCount)
    }

    @Test
    fun `strokes beyond threshold stay isolated`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("c", p(100, 100), p(110, 100)),
            ),
            0L,
        )
        assertTrue(h.state.chains.isEmpty())
        assertEquals(listOf("a", "c"), h.state.isolated)
    }

    @Test
    fun `three strokes chain in writing order`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(10, 0), p(20, 0)),
                stroke("c", p(20, 0), p(30, 0)),
            ),
            0L,
        )
        assertEquals(listOf(listOf("a", "b", "c")), h.state.chains)
        assertEquals(2, h.stats.mergedCount)
    }

    @Test
    fun `isolated single strokes listed separately`() {
        val h = hostReady(
            listOf(
                stroke("x", p(0, 0), p(5, 5)),
                stroke("y", p(50, 50), p(55, 55)),
                stroke("z", p(90, 0), p(95, 5)),
            ),
            0L,
        )
        assertTrue(h.state.chains.isEmpty())
        assertEquals(3, h.state.isolated.size)
        assertEquals(3, h.stats.isolatedCount)
    }

    @Test
    fun `start to end reverse pair still connects`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(20, 0), p(10, 0)),
            ),
            0L,
        )
        assertEquals(listOf(listOf("a", "b")), h.state.chains)
    }

    @Test
    fun `threshold zero only exact touch connects`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(11, 0), p(21, 0)),
            ),
            0L,
        )
        assertTrue(h.state.chains.isEmpty())
        assertEquals(2, h.state.isolated.size)
    }

    @Test
    fun `negative threshold marked invalid`() {
        val h = InkdagHost()
        h.dispatch(
            DagEvent.GraphReady(
                listOf(stroke("a", p(0, 0), p(1, 1))),
                -1L,
            ),
        )
        assertEquals(DagMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `empty stroke list lands Empty`() {
        val h = hostReady(emptyList(), 1L)
        assertEquals(DagStage.Empty, h.stage)
        assertTrue(h.state.chains.isEmpty())
        assertTrue(h.state.isolated.isEmpty())
    }

    @Test
    fun `empty point stroke rejected and others still chained`() {
        val h = hostReady(
            listOf(
                stroke("bad"),
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(10, 0), p(20, 0)),
            ),
            0L,
        )
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(listOf(listOf("a", "b")), h.state.chains)
        assertEquals(DagStage.Degraded, h.stage)
    }

    @Test
    fun `two disconnected pairs yield two chains`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(10, 0), p(20, 0)),
                stroke("c", p(0, 50), p(10, 50)),
                stroke("d", p(10, 50), p(20, 50)),
            ),
            0L,
        )
        assertEquals(2, h.state.chains.size)
        assertEquals(listOf("a", "b"), h.state.chains[0])
        assertEquals(listOf("c", "d"), h.state.chains[1])
    }

    @Test
    fun `boundary distance equal threshold connects`() {
        val h = hostReady(
            listOf(
                stroke("a", p(0, 0), p(10, 0)),
                stroke("b", p(13, 0), p(23, 0)),
            ),
            9L,
        )
        assertEquals(1, h.state.chains.size)
    }

    @Test
    fun `isolated ids sorted ascending`() {
        val h = hostReady(
            listOf(
                stroke("z", p(80, 0), p(85, 0)),
                stroke("m", p(40, 0), p(45, 0)),
                stroke("a", p(0, 0), p(5, 0)),
            ),
            0L,
        )
        assertEquals(listOf("a", "m", "z"), h.state.isolated)
    }

    @Test
    fun `data missing lands Failed`() {
        val h = InkdagHost()
        h.dispatch(DagEvent.DataMissing("LOAD_FAIL"))
        assertEquals(DagStage.Failed, h.stage)
        assertEquals("LOAD_FAIL", h.reason)
    }

    @Test
    fun `reset returns to Empty`() {
        val h = hostReady(
            listOf(stroke("a", p(0, 0), p(10, 0)), stroke("b", p(10, 0), p(20, 0))),
            0L,
        )
        h.dispatch(DagEvent.Reset)
        assertEquals(DagStage.Empty, h.stage)
        assertTrue(h.state.chains.isEmpty())
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkdagHost()
        h.dispatch(DagEvent.DataMissing("LOAD_FAIL"))
        h.dispatch(DagEvent.Reset)
        assertEquals(DagStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(DagMark.PLAIN, h.lastMark)
    }

    @Test
    fun `negative threshold keeps prior graph`() {
        val h = hostReady(
            listOf(stroke("a", p(0, 0), p(10, 0)), stroke("b", p(10, 0), p(20, 0))),
            0L,
        )
        h.dispatch(DagEvent.GraphReady(listOf(stroke("c", p(0, 0), p(1, 1))), -1L))
        assertEquals(1, h.state.chains.size)
        assertEquals(DagMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }
}
