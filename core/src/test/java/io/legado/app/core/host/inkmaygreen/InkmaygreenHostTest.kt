package io.legado.app.core.host.inkmaygreen

import io.legado.app.core.host.inkmaygreen.InkmaygreenEvent
import io.legado.app.core.host.inkmaygreen.InkmaygreenHost
import io.legado.app.core.host.inkmaygreen.InkmaygreenMark
import io.legado.app.core.host.inkmaygreen.InkmaygreenStage
import io.legado.app.core.host.inkmaygreen.InkmaygreenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五月绿墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmaygreenHostTest {

    @Test
    fun `fresh host starts empty with zero verdancy and no chalk`() {
        val h = InkmaygreenHost()
        assertEquals(InkmaygreenStage.Empty, h.stage)
        assertEquals(0f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `set buckthorn seeds condition and lands ready`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        assertEquals(InkmaygreenStage.Ready, h.stage)
        assertEquals(1f, h.state.spec.buckthornRatio, 1e-4f)
    }

    @Test
    fun `full buckthorn no lime yields full verdancy without chalk`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        h.dispatch(InkmaygreenEvent.SetLime(0f))
        // 1×0.6 + (1-0)×0.4 = 1.0。
        assertEquals(1f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.chalky)
        assertEquals(InkmaygreenStage.Ready, h.stage)
    }

    @Test
    fun `half buckthorn half lime computes half verdancy without chalk`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(0.5f))
        // 0.5×0.6 + 0.5×0.4 = 0.5；0.5 不大于阈值，不泛白。
        assertEquals(0.5f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `buckthorn below zero clamps to zero and counts clamped`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(-0.2f))
        assertEquals(0f, h.state.spec.buckthornRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmaygreenMark.CLAMPED, h.lastMark)
        assertEquals(InkmaygreenStage.Degraded, h.stage)
    }

    @Test
    fun `buckthorn above one clamps to one`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1.4f))
        assertEquals(1f, h.state.spec.buckthornRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime below zero clamps to zero`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(-0.3f))
        assertEquals(0f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmaygreenMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `lime above one clamps to one`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(1.8f))
        assertEquals(1f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime above half turns chalky and counts chalky`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        h.dispatch(InkmaygreenEvent.SetLime(0.6f))
        assertTrue(h.state.chalky)
        // 1×0.6 + 0.4×0.4 = 0.76。
        assertEquals(0.76f, h.state.verdancy, 1e-4f)
        assertEquals(1, h.stats.chalkyCount)
        assertEquals(InkmaygreenMark.CHALKY, h.lastMark)
        assertEquals(InkmaygreenStage.Degraded, h.stage)
    }

    @Test
    fun `lime exactly half does not chalk but above does`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(0.5f))
        assertFalse(h.state.chalky)
        h.dispatch(InkmaygreenEvent.SetLime(0.51f))
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
    }

    @Test
    fun `no buckthorn full lime yields zero verdancy`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0f))
        h.dispatch(InkmaygreenEvent.SetLime(1f))
        assertEquals(0f, h.state.verdancy, 1e-4f)
    }

    @Test
    fun `repeating same buckthorn and lime is idempotent`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        h.dispatch(InkmaygreenEvent.SetLime(0f))
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        h.dispatch(InkmaygreenEvent.SetLime(0f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkmaygreenMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.verdancy, 1e-4f)
    }

    @Test
    fun `lime before buckthorn is rejected and stays empty`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetLime(0.4f))
        assertEquals(InkmaygreenStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmaygreenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite buckthorn enters failed and later events are rejected`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(Float.NaN))
        assertEquals(InkmaygreenStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkmaygreenEvent.SetLime(0.4f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkmaygreenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite lime enters failed and later events are rejected`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(Float.POSITIVE_INFINITY))
        assertEquals(InkmaygreenStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(1f))
        h.dispatch(InkmaygreenEvent.SetLime(0f))
        h.dispatch(InkmaygreenEvent.Reset)
        assertEquals(InkmaygreenStage.Empty, h.stage)
        assertEquals(0f, h.state.verdancy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(-0.2f))
        h.dispatch(InkmaygreenEvent.SetBuckthorn(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkmaygreenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names buckthorn field`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(Float.NaN))
        assertTrue(h.reason!!.contains("键树汁"))
    }

    @Test
    fun `failed reason names lime field`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(0.5f))
        h.dispatch(InkmaygreenEvent.SetLime(Float.NaN))
        assertTrue(h.reason!!.contains("石灰"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmaygreenHost()
        h.dispatch(InkmaygreenEvent.SetBuckthorn(Float.POSITIVE_INFINITY))
        h.dispatch(InkmaygreenEvent.Reset)
        assertEquals(InkmaygreenStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmaygreenMark.PLAIN, h.lastMark)
    }
}
