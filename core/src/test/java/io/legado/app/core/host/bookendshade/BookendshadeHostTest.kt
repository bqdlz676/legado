package io.legado.app.core.host.bookendshade

import io.legado.app.core.host.bookendshade.BookendshadeEvent
import io.legado.app.core.host.bookendshade.BookendshadeHost
import io.legado.app.core.host.bookendshade.BookendshadeStats
import io.legado.app.core.host.bookendshade.ShadeMark
import io.legado.app.core.host.bookendshade.ShadeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书挡阴影状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookendshadeHostTest {

    private fun hostWith(count: Int): BookendshadeHost {
        val h = BookendshadeHost()
        h.dispatch(BookendshadeEvent.DataReady(count))
        return h
    }

    @Test
    fun `fresh host starts empty with no books`() {
        val h = BookendshadeHost()
        assertEquals(ShadeStage.Empty, h.stage)
        assertTrue(h.state.shades.isEmpty())
        assertEquals(0, h.state.totalBooks)
    }

    @Test
    fun `single book gets full endpoint intensity`() {
        val h = hostWith(1)
        assertEquals(ShadeStage.Ready, h.stage)
        assertEquals(1, h.state.shades.size)
        assertEquals(0, h.state.shades[0].index)
        assertEquals(0.35f, h.state.shades[0].intensity, 1e-6f)
    }

    @Test
    fun `two books both get full endpoint intensity`() {
        val h = hostWith(2)
        assertEquals(2, h.state.shades.size)
        assertEquals(0.35f, h.state.shades[0].intensity, 1e-6f)
        assertEquals(0.35f, h.state.shades[1].intensity, 1e-6f)
    }

    @Test
    fun `five books decay linearly toward middle`() {
        val h = hostWith(5)
        assertEquals(5, h.state.shades.size)
        assertEquals(0.35f, h.state.shades[0].intensity, 1e-6f)
        assertEquals(0.35f * (2f / 3f), h.state.shades[1].intensity, 1e-6f)
        assertEquals(0.35f * (1f / 3f), h.state.shades[2].intensity, 1e-6f)
        assertEquals(0.35f * (2f / 3f), h.state.shades[3].intensity, 1e-6f)
        assertEquals(0.35f, h.state.shades[4].intensity, 1e-6f)
    }

    @Test
    fun `eight books omit middle books at distance three or more`() {
        val h = hostWith(8)
        assertEquals(6, h.state.shades.size)
        assertEquals(0, h.state.shades[0].index)
        assertEquals(7, h.state.shades[5].index)
    }

    @Test
    fun `zero count is rejected and stays empty`() {
        val h = hostWith(0)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShadeMark.REJECTED, h.lastMark)
        assertEquals(ShadeStage.Empty, h.stage)
        assertTrue(h.state.shades.isEmpty())
    }

    @Test
    fun `negative count is rejected and stays empty`() {
        val h = hostWith(-3)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShadeStage.Empty, h.stage)
        assertEquals(0, h.state.totalBooks)
    }

    @Test
    fun `over forty books limited to three endpoint shades each side`() {
        val h = hostWith(41)
        assertEquals(6, h.state.shades.size)
        assertEquals(1, h.stats.limitedCount)
        assertEquals(ShadeMark.LIMITED, h.lastMark)
        assertEquals(ShadeStage.Degraded, h.stage)
    }

    @Test
    fun `forty books is not limited`() {
        val h = hostWith(40)
        assertEquals(0, h.stats.limitedCount)
        assertEquals(6, h.state.shades.size)
        assertEquals(ShadeStage.Ready, h.stage)
    }

    @Test
    fun `shades are sorted by index ascending`() {
        val h = hostWith(9)
        val indices = h.state.shades.map { it.index }
        assertEquals(indices, indices.sorted())
    }

    @Test
    fun `every intensity stays within zero to thirty five`() {
        val h = hostWith(30)
        assertTrue(h.state.shades.all { it.intensity >= 0f && it.intensity <= 0.35f })
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWith(41)
        h.dispatch(BookendshadeEvent.Reset)
        assertEquals(ShadeStage.Empty, h.stage)
        assertTrue(h.state.shades.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.limitedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(41)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["limitedCount"])
        val emptySnap = BookendshadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean small batch success counters`() {
        val h = hostWith(5)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["limitedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(5, h.state.totalBooks)
    }

    @Test
    fun `rejected count accumulates on repeated bad input`() {
        val h = BookendshadeHost()
        h.dispatch(BookendshadeEvent.DataReady(0))
        h.dispatch(BookendshadeEvent.DataReady(-2))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShadeStage.Empty, h.stage)
    }

    @Test
    fun `limited endpoint indices kept in order`() {
        val h = hostWith(41)
        val indices = h.state.shades.map { it.index }
        assertEquals(listOf(0, 1, 2, 38, 39, 40), indices)
        assertEquals(0.35f, h.state.shades.first().intensity, 1e-6f)
        assertEquals(0.35f, h.state.shades.last().intensity, 1e-6f)
    }
}
