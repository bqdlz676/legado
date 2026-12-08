package io.legado.app.core.host.inkprussian

import io.legado.app.core.host.inkprussian.InkprussianEvent
import io.legado.app.core.host.inkprussian.InkprussianMark
import io.legado.app.core.host.inkprussian.InkprussianStage
import io.legado.app.core.host.inkprussian.InkprussianHost
import io.legado.app.core.host.inkprussian.InkprussianStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 普鲁士蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkprussianHostTest {

    @Test
    fun `fresh host starts empty with zero depth and not bronzing`() {
        val h = InkprussianHost()
        assertEquals(InkprussianStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-6f)
        assertFalse(h.state.bronzing)
    }

    @Test
    fun `set iron lands ready with configured iron`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        assertEquals(InkprussianStage.Ready, h.stage)
        assertEquals(8, h.state.spec.ironParts)
    }

    @Test
    fun `full iron and full acid compute full depth`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(16))
        h.dispatch(InkprussianEvent.SetAcid(1f))
        assertEquals(1f, h.state.depth, 1e-6f)
        // acid=1 > 0.6 bronzing 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(InkprussianStage.Degraded, h.stage)
    }

    @Test
    fun `zero iron and zero acid compute zero depth`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(0))
        h.dispatch(InkprussianEvent.SetAcid(0f))
        assertEquals(0f, h.state.depth, 1e-6f)
    }

    @Test
    fun `mid values compute half depth`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        h.dispatch(InkprussianEvent.SetAcid(0.5f))
        assertEquals(0.5f, h.state.depth, 1e-6f)
    }

    @Test
    fun `iron below zero and above sixteen both clamp`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(-1))
        assertEquals(0, h.state.spec.ironParts)
        h.dispatch(InkprussianEvent.SetIron(20))
        assertEquals(16, h.state.spec.ironParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkprussianStage.Degraded, h.stage)
    }

    @Test
    fun `acid below zero and above one both clamp`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        h.dispatch(InkprussianEvent.SetAcid(-0.2f))
        assertEquals(0f, h.state.spec.acidRatio, 1e-6f)
        h.dispatch(InkprussianEvent.SetAcid(1.2f))
        assertEquals(1f, h.state.spec.acidRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high acid marks bronzing and counts`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        h.dispatch(InkprussianEvent.SetAcid(0.7f))
        assertTrue(h.state.bronzing)
        assertEquals(1, h.stats.bronzingCount)
        assertEquals(InkprussianStage.Degraded, h.stage)
        assertEquals(InkprussianMark.BRONZING, h.lastMark)
    }

    @Test
    fun `acid at sixty stays not bronzing`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        h.dispatch(InkprussianEvent.SetAcid(0.6f))
        assertFalse(h.state.bronzing)
        assertEquals(0, h.stats.bronzingCount)
    }

    @Test
    fun `repeated same iron is idempotent and state unchanged`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        val before = h.state.depth
        h.dispatch(InkprussianEvent.SetIron(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkprussianMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.depth, 1e-6f)
        assertEquals(8, h.state.spec.ironParts)
    }

    @Test
    fun `repeated same acid is idempotent`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(8))
        h.dispatch(InkprussianEvent.SetAcid(0.3f))
        h.dispatch(InkprussianEvent.SetAcid(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.acidRatio, 1e-6f)
    }

    @Test
    fun `nan acid fails the host`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(Float.NaN))
        assertEquals(InkprussianStage.Failed, h.stage)
        assertEquals(InkprussianMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite acid fails the host`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(Float.POSITIVE_INFINITY))
        assertEquals(InkprussianStage.Failed, h.stage)
        assertEquals(InkprussianMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `acid before iron is rejected`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(0.3f))
        assertEquals(InkprussianStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkprussianMark.REJECTED, h.lastMark)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(Float.NaN))
        h.dispatch(InkprussianEvent.SetIron(8))
        assertEquals(InkprussianStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkprussianMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(-1))
        h.dispatch(InkprussianEvent.SetAcid(1.2f))
        h.dispatch(InkprussianEvent.Reset)
        assertEquals(InkprussianStage.Empty, h.stage)
        assertEquals(0, h.state.spec.ironParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetIron(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkprussianStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names acid field`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(Float.NaN))
        assertTrue(h.reason!!.contains("酸比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkprussianHost()
        h.dispatch(InkprussianEvent.SetAcid(Float.POSITIVE_INFINITY))
        h.dispatch(InkprussianEvent.Reset)
        assertEquals(InkprussianStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkprussianMark.PLAIN, h.lastMark)
    }
}
