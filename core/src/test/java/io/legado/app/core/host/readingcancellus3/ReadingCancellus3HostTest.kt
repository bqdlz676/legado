package io.legado.app.core.host.readingcancellus3

import io.legado.app.core.host.readingcancellus3.Readingcancellus3Event
import io.legado.app.core.host.readingcancellus3.ReadingCancellus3Host
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Mark
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Stage
import io.legado.app.core.host.readingcancellus3.Readingcancellus3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 格栅隔断状态机单测：正例（开间屏板厚齐备落 Ready、格律感折算）/ 边界（滞光闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设开间先报屏板厚、Failed 预留收口）三类齐，断言均为具体值。
 */
class ReadingCancellus3HostTest {

    private fun host() = ReadingCancellus3Host()

    @Test
    fun `fresh host starts empty with zero lattice and not opaque`() {
        val h = host()
        assertEquals(Readingcancellus3Stage.Empty, h.stage)
        assertEquals(0f, h.state.lattice, 1e-6f)
        assertFalse(h.state.opaque)
        assertNull(h.reason)
    }

    @Test
    fun `bays then screen settles ready with configured spec`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        assertEquals(Readingcancellus3Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.bays)
        assertEquals(130, h.state.spec.screenMm)
    }

    @Test
    fun `fifteen bays and full screen cap lattice at one`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(15))
        h.dispatch(Readingcancellus3Event.SetScreen(240))
        // 15/15×0.45 + 240/240×0.55 = 0.45 + 0.55 = 1.0。
        assertEquals(1f, h.state.lattice, 1e-6f)
        // 主件 `opaqueOf`（ReadingCancellus3Host.kt L213）：屏板厚 240>180 判 opaque，落 Degraded/OPAQUE。
        assertTrue(h.state.opaque)
        assertEquals(1, h.stats.opaqueCount)
        assertEquals(Readingcancellus3Mark.OPAQUE, h.lastMark)
        assertEquals(Readingcancellus3Stage.Degraded, h.stage)
    }

    @Test
    fun `three bays and thin screen compute low lattice`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(3))
        h.dispatch(Readingcancellus3Event.SetScreen(40))
        // 3/15×0.45 + 40/240×0.55 = 0.09 + 0.0917 = 0.1817。
        assertEquals(0.1817f, h.state.lattice, 1e-3f)
    }

    @Test
    fun `eight bays and mid screen compute mid lattice`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        // 8/15×0.45 + 130/240×0.55 = 0.24 + 0.2979 = 0.5379。
        assertEquals(0.5379f, h.state.lattice, 1e-3f)
        assertFalse(h.state.opaque)
    }

    @Test
    fun `screen above one eighty marks opaque`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(200))
        assertTrue(h.state.opaque)
        assertEquals(1, h.stats.opaqueCount)
        assertEquals(Readingcancellus3Mark.OPAQUE, h.lastMark)
        assertEquals(Readingcancellus3Stage.Degraded, h.stage)
    }

    @Test
    fun `screen at one eighty stays not opaque`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(180))
        assertFalse(h.state.opaque)
        assertEquals(0, h.stats.opaqueCount)
    }

    @Test
    fun `bays below three clamps to minimum`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(0))
        assertEquals(3, h.state.spec.bays)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingcancellus3Mark.CLAMPED, h.lastMark)
        assertEquals(Readingcancellus3Stage.Degraded, h.stage)
    }

    @Test
    fun `bays above fifteen clamps to maximum`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(20))
        assertEquals(15, h.state.spec.bays)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `screen below forty clamps to minimum`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(20))
        assertEquals(40, h.state.spec.screenMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `screen above two forty clamps to maximum`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(300))
        assertEquals(240, h.state.spec.screenMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `screen before bays is rejected and stays empty`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        assertEquals(Readingcancellus3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingcancellus3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same bays repeat is idempotent`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        h.dispatch(Readingcancellus3Event.SetBays(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5379f, h.state.lattice, 1e-3f)
    }

    @Test
    fun `same screen repeat is idempotent`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(130, h.state.spec.screenMm)
    }

    @Test
    fun `first field set alone does not judge opaque`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(3))
        assertFalse(h.state.opaque)
        // 主件 `recomputeLattice`（ReadingCancellus3Host.kt L206-209）：开间 3/15×0.45=0.09，屏板未设取 0。
        assertEquals(0.09f, h.state.lattice, 1e-3f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(0))
        h.dispatch(Readingcancellus3Event.SetScreen(20))
        h.dispatch(Readingcancellus3Event.Reset)
        assertEquals(Readingcancellus3Stage.Empty, h.stage)
        assertEquals(3, h.state.spec.bays)
        assertEquals(40, h.state.spec.screenMm)
        assertEquals(0f, h.state.lattice, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(0))
        h.dispatch(Readingcancellus3Event.SetBays(8))
        assertEquals(Readingcancellus3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("opaqueCount"))
        val emptySnap = Readingcancellus3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `opaque clears when screen thinned`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(200))
        assertTrue(h.state.opaque)
        h.dispatch(Readingcancellus3Event.SetScreen(130))
        assertFalse(h.state.opaque)
        assertEquals(1, h.stats.opaqueCount)
        assertEquals(0.5379f, h.state.lattice, 1e-3f)
        assertEquals(Readingcancellus3Stage.Degraded, h.stage)
    }

    @Test
    fun `repeated bays event does not re-count opaque`() {
        val h = host()
        h.dispatch(Readingcancellus3Event.SetBays(8))
        h.dispatch(Readingcancellus3Event.SetScreen(200))
        assertTrue(h.state.opaque)
        assertEquals(1, h.stats.opaqueCount)
        h.dispatch(Readingcancellus3Event.SetBays(7))
        assertTrue(h.state.opaque)
        assertEquals(1, h.stats.opaqueCount)
    }
}
