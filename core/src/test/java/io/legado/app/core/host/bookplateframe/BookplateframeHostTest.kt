package io.legado.app.core.host.bookplateframe

import io.legado.app.core.host.bookplateframe.BookplateframeEvent
import io.legado.app.core.host.bookplateframe.BookplateframeHost
import io.legado.app.core.host.bookplateframe.BookplateframeMark
import io.legado.app.core.host.bookplateframe.BookplateframeStage
import io.legado.app.core.host.bookplateframe.BookplateframeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 书票框单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookplateframeHostTest {

    private fun host() = BookplateframeHost()

    @Test
    fun `initial state is empty with zero spec`() {
        val h = host()
        assertEquals(0f, h.state.spec.widthMm, 0.0001f)
        assertEquals(0f, h.state.aspect, 0.0001f)
        assertFalse(h.state.valid)
        assertEquals(BookplateframeStage.Empty, h.stage)
    }

    @Test
    fun `square size leaves ready with unit aspect`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        assertEquals(1.0f, h.state.aspect, 0.0001f)
        assertEquals(true, h.state.valid)
        assertEquals(BookplateframeStage.Ready, h.stage)
        assertEquals(2f, h.state.spec.innerPadMm, 0.0001f)
    }

    @Test
    fun `non positive dimension marks invalid with zero aspect`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(0f, 40f))
        assertFalse(h.state.valid)
        assertEquals(0f, h.state.aspect, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `set pad after invalid size is rejected`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(20f, 0f))
        h.dispatch(BookplateframeEvent.SetPad(6f))
        assertEquals(0f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(BookplateframeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pad rejected and keeps prior finite pad`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        h.dispatch(BookplateframeEvent.SetPad(Float.NaN))
        assertFalse(h.state.spec.innerPadMm.isNaN())
        assertEquals(2f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookplateframeMark.REJECTED, h.lastMark)
        h.dispatch(BookplateframeEvent.SetPad(Float.POSITIVE_INFINITY))
        assertFalse(h.state.spec.innerPadMm.isNaN())
        assertEquals(2f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `wide extreme aspect marks invalid`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(60f, 20f))
        assertEquals(3.0f, h.state.aspect, 0.0001f)
        assertFalse(h.state.valid)
        assertEquals(1, h.stats.extremeCount)
        assertEquals(BookplateframeMark.EXTREME, h.lastMark)
        assertEquals(BookplateframeStage.Degraded, h.stage)
    }

    @Test
    fun `narrow extreme aspect marks invalid`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(20f, 60f))
        assertEquals(0.3333f, h.state.aspect, 0.0001f)
        assertFalse(h.state.valid)
        assertEquals(1, h.stats.extremeCount)
    }

    @Test
    fun `aspect below lower bound clamps`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(5f, 100f))
        assertEquals(0.25f, h.state.aspect, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `aspect above upper bound clamps`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(100f, 5f))
        assertEquals(4.0f, h.state.aspect, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set pad below minimum clamps to lower bound`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        h.dispatch(BookplateframeEvent.SetPad(0.5f))
        assertEquals(2f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookplateframeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `set pad above upper bound clamps`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(20f, 20f))
        h.dispatch(BookplateframeEvent.SetPad(9f))
        assertEquals(5f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `resize reclamps existing pad to new upper bound`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        h.dispatch(BookplateframeEvent.SetPad(8f))
        h.dispatch(BookplateframeEvent.SetSize(16f, 16f))
        assertEquals(4f, h.state.spec.innerPadMm, 0.0001f)
        assertEquals(1, h.stats.reclampedCount)
        assertEquals(BookplateframeMark.RECLAMPED, h.lastMark)
    }

    @Test
    fun `reset restores empty frame`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        h.dispatch(BookplateframeEvent.SetPad(6f))
        h.dispatch(BookplateframeEvent.Reset)
        assertEquals(0f, h.state.spec.widthMm, 0.0001f)
        assertEquals(0f, h.state.aspect, 0.0001f)
        assertFalse(h.state.valid)
        assertEquals(BookplateframeStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot keys and empty companion`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(40f, 40f))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = BookplateframeStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `non finite size rejected`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(Float.POSITIVE_INFINITY, 40f))
        assertEquals(0f, h.state.spec.widthMm, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `mid aspect stays valid`() {
        val h = host()
        h.dispatch(BookplateframeEvent.SetSize(30f, 20f))
        assertEquals(1.5f, h.state.aspect, 0.0001f)
        assertEquals(true, h.state.valid)
        assertEquals(BookplateframeStage.Ready, h.stage)
    }
}
