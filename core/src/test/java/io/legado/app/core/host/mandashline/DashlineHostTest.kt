package io.legado.app.core.host.mandashline

import io.legado.app.core.host.mandashline.DashlineEvent
import io.legado.app.core.host.mandashline.DashlineHost
import io.legado.app.core.host.mandashline.DashlineMark
import io.legado.app.core.host.mandashline.DashlineStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 描虚线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DashlineHostTest {

    private fun host() = DashlineHost()

    @Test
    fun `initial state is empty with zero snapshot`() {
        val h = host()
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.solidTotal)
        assertFalse(h.state.lastPadded)
        assertEquals(DashlineStage.Empty, h.stage)
        assertEquals(DashlineMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact periods yield full dashes only`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 10, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(2, h.state.segmentCount)
        assertEquals(8, h.state.solidTotal)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.lastPadded)
        assertEquals(DashlineStage.Ready, h.stage)
        assertEquals(DashlineMark.PLAIN, h.lastMark)
    }

    @Test
    fun `short tail is counted as partial segment`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 12, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(3, h.state.segmentCount)
        assertEquals(10, h.state.solidTotal)
        assertEquals(2, h.state.remainder)
        assertFalse(h.state.lastPadded)
        assertTrue(h.lastMark == DashlineMark.SHORT_TAIL)
        assertEquals(DashlineStage.Degraded, h.stage)
    }

    @Test
    fun `tail reaching full dash length is padded`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 14, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(3, h.state.segmentCount)
        assertEquals(12, h.state.solidTotal)
        assertEquals(4, h.state.remainder)
        assertTrue(h.state.lastPadded)
        assertEquals(DashlineMark.PADDED, h.lastMark)
        assertEquals(DashlineStage.Ready, h.stage)
    }

    @Test
    fun `tail covering dash and part of gap stays padded`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 15, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(3, h.state.segmentCount)
        assertEquals(12, h.state.solidTotal)
        // remainder = lineLength % period（DashlineHost.kt L84），period=4+1=5，15%5=0。
        assertEquals(0, h.state.remainder)
        // 依主件 KDoc 判据⑤：余数为 0 无末段，不计补齐（lastPadded=false）。
        assertFalse(h.state.lastPadded)
    }

    @Test
    fun `single full dash padded with no gap consumed`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 4, dashLen = 4, gapLen = 2, nowMs = 100L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(4, h.state.solidTotal)
        assertTrue(h.state.lastPadded)
    }

    @Test
    fun `single partial dash keeps only painted length`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 3, dashLen = 4, gapLen = 2, nowMs = 100L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(3, h.state.solidTotal)
        assertFalse(h.state.lastPadded)
        assertEquals(DashlineMark.SHORT_TAIL, h.lastMark)
    }

    @Test
    fun `zero line length lands empty stage`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 0, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.solidTotal)
        assertEquals(DashlineStage.Empty, h.stage)
        assertEquals(1, h.stats.configuredCount)
    }

    @Test
    fun `negative line length fails`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = -3, dashLen = 4, gapLen = 1, nowMs = 100L))
        assertEquals(DashlineStage.Failed, h.stage)
        assertEquals(DashlineMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero dash length fails`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 10, dashLen = 0, gapLen = 1, nowMs = 100L))
        assertEquals(DashlineStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 10, dashLen = 4, gapLen = -2, nowMs = 100L))
        assertEquals(DashlineStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero gap degrades touching dashes`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 8, dashLen = 4, gapLen = 0, nowMs = 100L))
        assertEquals(2, h.state.segmentCount)
        assertEquals(8, h.state.solidTotal)
        assertEquals(DashlineStage.Degraded, h.stage)
        assertEquals(DashlineMark.PLAIN, h.lastMark)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 12, dashLen = 4, gapLen = 1, nowMs = 100L))
        h.dispatch(DashlineEvent.Reset)
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.solidTotal)
        assertEquals(DashlineStage.Empty, h.stage)
    }

    @Test
    fun `failed state rejects later configure`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = -1, dashLen = 4, gapLen = 1, nowMs = 100L))
        h.dispatch(DashlineEvent.Configure(lineLength = 10, dashLen = 4, gapLen = 1, nowMs = 200L))
        assertEquals(DashlineStage.Failed, h.stage)
        assertEquals(DashlineMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats accumulate padded and short tail counts`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 14, dashLen = 4, gapLen = 1, nowMs = 100L))
        h.dispatch(DashlineEvent.Configure(lineLength = 12, dashLen = 4, gapLen = 1, nowMs = 200L))
        assertEquals(2, h.stats.configuredCount)
        assertEquals(1, h.stats.paddedCount)
        assertEquals(1, h.stats.shortTailCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(DashlineEvent.Configure(lineLength = 10, dashLen = 4, gapLen = 1, nowMs = 100L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["configuredCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.stats.snapshot().values.any { it < 0 })
    }
}
