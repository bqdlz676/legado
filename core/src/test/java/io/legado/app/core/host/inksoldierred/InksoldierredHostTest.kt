package io.legado.app.core.host.inksoldierred

import io.legado.app.core.host.inksoldierred.SoldierredEvent
import io.legado.app.core.host.inksoldierred.SoldierredMark
import io.legado.app.core.host.inksoldierred.SoldierredStage
import io.legado.app.core.host.inksoldierred.InksoldierredHost
import io.legado.app.core.host.inksoldierred.InksoldierredStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 军服红状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksoldierredHostTest {

    @Test
    fun `fresh host starts empty with zero evenness and not blotchy`() {
        val h = InksoldierredHost()
        assertEquals(SoldierredStage.Empty, h.stage)
        assertEquals(0f, h.state.evenness, 1e-6f)
        assertFalse(h.state.blotchy)
    }

    @Test
    fun `set woad lands ready with configured woad`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        assertEquals(SoldierredStage.Ready, h.stage)
        assertEquals(9, h.state.spec.woadParts)
    }

    @Test
    fun `full woad and full alum computes full evenness`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(18))
        h.dispatch(SoldierredEvent.SetAlum(1f))
        assertEquals(1f, h.state.evenness, 1e-6f)
        // alumRatio=1 > 0.8 blotchy 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(SoldierredStage.Degraded, h.stage)
    }

    @Test
    fun `zero woad and zero alum computes zero evenness`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(0))
        h.dispatch(SoldierredEvent.SetAlum(0f))
        assertEquals(0f, h.state.evenness, 1e-6f)
    }

    @Test
    fun `mid values compute half evenness`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(0.5f))
        assertEquals(0.5f, h.state.evenness, 1e-4f)
    }

    @Test
    fun `woad below zero and above eighteen both clamp`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(-3))
        assertEquals(0, h.state.spec.woadParts)
        h.dispatch(SoldierredEvent.SetWoad(20))
        assertEquals(18, h.state.spec.woadParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SoldierredStage.Degraded, h.stage)
    }

    @Test
    fun `alum below zero and above one both clamp`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(-0.2f))
        assertEquals(0f, h.state.spec.alumRatio, 1e-6f)
        h.dispatch(SoldierredEvent.SetAlum(1.2f))
        assertEquals(1f, h.state.spec.alumRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy alum marks blotchy and counts`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(0.85f))
        assertTrue(h.state.blotchy)
        assertEquals(1, h.stats.blotchyCount)
        assertEquals(SoldierredStage.Degraded, h.stage)
        assertEquals(SoldierredMark.BLOTCHY, h.lastMark)
    }

    @Test
    fun `alum at eighty stays not blotchy`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(0.8f))
        assertFalse(h.state.blotchy)
        assertEquals(0, h.stats.blotchyCount)
    }

    @Test
    fun `repeated same woad is idempotent and state unchanged`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        val before = h.state.evenness
        h.dispatch(SoldierredEvent.SetWoad(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(SoldierredMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.evenness, 1e-6f)
        assertEquals(9, h.state.spec.woadParts)
    }

    @Test
    fun `repeated same alum is idempotent`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(0.3f))
        h.dispatch(SoldierredEvent.SetAlum(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.alumRatio, 1e-6f)
    }

    @Test
    fun `set alum before woad is rejected`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetAlum(0.3f))
        assertEquals(SoldierredStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SoldierredMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.alumRatio, 1e-6f)
    }

    @Test
    fun `nan alum fails the host`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(Float.NaN))
        assertEquals(SoldierredStage.Failed, h.stage)
        assertEquals(SoldierredMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite alum fails the host`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(Float.POSITIVE_INFINITY))
        assertEquals(SoldierredStage.Failed, h.stage)
        assertEquals(SoldierredMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(Float.NaN))
        h.dispatch(SoldierredEvent.SetWoad(12))
        assertEquals(SoldierredStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SoldierredMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(-3))
        h.dispatch(SoldierredEvent.SetAlum(1.2f))
        h.dispatch(SoldierredEvent.Reset)
        assertEquals(SoldierredStage.Empty, h.stage)
        assertEquals(0, h.state.spec.woadParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InksoldierredStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names alum field`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names alum field 用例应产出 reason" }
        assertTrue(reason.contains("明矾比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksoldierredHost()
        h.dispatch(SoldierredEvent.SetWoad(9))
        h.dispatch(SoldierredEvent.SetAlum(Float.POSITIVE_INFINITY))
        h.dispatch(SoldierredEvent.Reset)
        assertEquals(SoldierredStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(SoldierredMark.PLAIN, h.lastMark)
    }
}
