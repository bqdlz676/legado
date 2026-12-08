package io.legado.app.core.host.inkcite

import io.legado.app.core.host.inkcite.CiteEvent
import io.legado.app.core.host.inkcite.CiteMark
import io.legado.app.core.host.inkcite.CiteStage
import io.legado.app.core.host.inkcite.CiteStroke
import io.legado.app.core.host.inkcite.InkPoint
import io.legado.app.core.host.inkcite.InkciteHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 坐标反查单测：断言均为具体值——改坏行为即变红。
 */
class InkciteHostTest {

    private fun p(x: Int, y: Int): InkPoint = InkPoint(x, y)

    private fun cite(id: String, vararg pts: InkPoint): CiteStroke =
        CiteStroke(id, pts.toList())

    private fun hostWith(vararg strokes: CiteStroke): InkciteHost {
        val h = InkciteHost()
        h.dispatch(CiteEvent.IndexReady(strokes.toList()))
        return h
    }

    @Test
    fun `query at start endpoint returns position zero`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.Query(0, 0))
        assertEquals("a", h.state.hitId)
        assertEquals(0, h.state.position)
    }

    @Test
    fun `query at end endpoint returns position 1000`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.Query(10, 0))
        assertEquals("a", h.state.hitId)
        assertEquals(1000, h.state.position)
    }

    @Test
    fun `query midpoint of two point stroke returns 500`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.Query(5, 0))
        assertEquals(500, h.state.position)
    }

    @Test
    fun `nearest stroke chosen among two`() {
        val h = hostWith(
            cite("a", p(0, 0), p(10, 0)),
            cite("b", p(100, 100), p(110, 100)),
        )
        h.dispatch(CiteEvent.Query(4, 1))
        assertEquals("a", h.state.hitId)
    }

    @Test
    fun `empty index query lands Empty with empty hit id`() {
        val h = InkciteHost()
        h.dispatch(CiteEvent.Query(1, 1))
        assertEquals(CiteStage.Empty, h.stage)
        assertEquals("", h.state.hitId)
        assertEquals(-1, h.state.position)
        assertEquals(1, h.stats.missCount)
        assertEquals(InkciteHost.REASON_EMPTY, h.reason)
    }

    @Test
    fun `position stays within zero to thousand`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0), p(20, 0)))
        h.dispatch(CiteEvent.Query(7, 9))
        assertTrue(h.state.position in 0..1000)
    }

    @Test
    fun `index ready replaces prior index`() {
        val h = hostWith(cite("old", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.IndexReady(listOf(cite("new", p(100, 100), p(110, 100)))))
        h.dispatch(CiteEvent.Query(102, 101))
        assertEquals("new", h.state.hitId)
    }

    @Test
    fun `far point still returns nearest stroke not empty`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.Query(-80, 60))
        assertEquals("a", h.state.hitId)
        assertEquals(CiteStage.Ready, h.stage)
    }

    @Test
    fun `single point stroke position zero`() {
        val h = hostWith(cite("a", p(7, 7)))
        h.dispatch(CiteEvent.Query(7, 7))
        assertEquals("a", h.state.hitId)
        assertEquals(0, h.state.position)
    }

    @Test
    fun `two segment stroke near second segment gives 750`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0), p(20, 0)))
        h.dispatch(CiteEvent.Query(15, 0))
        assertEquals(750, h.state.position)
    }

    @Test
    fun `empty point stroke rejected from index`() {
        val h = hostWith(cite("bad"), cite("a", p(0, 0), p(10, 0)))
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(CiteEvent.Query(5, 0))
        assertEquals("a", h.state.hitId)
    }

    @Test
    fun `data missing lands Failed`() {
        val h = InkciteHost()
        h.dispatch(CiteEvent.DataMissing("LOAD_FAIL"))
        assertEquals(CiteStage.Failed, h.stage)
        assertEquals("LOAD_FAIL", h.reason)
    }

    @Test
    fun `reset returns to Empty`() {
        val h = hostWith(cite("a", p(0, 0), p(10, 0)))
        h.dispatch(CiteEvent.Reset)
        assertEquals(CiteStage.Empty, h.stage)
        assertEquals("", h.state.hitId)
    }

    @Test
    fun `query after Failed marked invalid`() {
        val h = InkciteHost()
        h.dispatch(CiteEvent.DataMissing("LOAD_FAIL"))
        h.dispatch(CiteEvent.Query(3, 3))
        assertEquals(CiteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkciteHost()
        h.dispatch(CiteEvent.DataMissing("LOAD_FAIL"))
        h.dispatch(CiteEvent.Reset)
        assertEquals(CiteStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(CiteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `duplicate id keeps first stroke`() {
        val h = hostWith(
            cite("x", p(0, 0), p(10, 0)),
            cite("x", p(100, 100), p(110, 100)),
        )
        h.dispatch(CiteEvent.Query(5, 0))
        assertEquals("x", h.state.hitId)
        assertEquals(500, h.state.position)
    }
}
