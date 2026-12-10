package io.legado.app.core.host.shelffleuron

import io.legado.app.core.host.shelffleuron.FleuronEvent
import io.legado.app.core.host.shelffleuron.FleuronStage
import io.legado.app.core.host.shelffleuron.FleuronVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 叶饰单测：正例（规格齐套落 Ready）/ 边界（钳制界、僵直临界、幂等）/
 * 非法（非有限浮点、复位）三类齐，断言均为具体值。
 */
class ShelffleuronHostTest {

    private fun host() = ShelffleuronHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(FleuronStage.Empty, h.stage)
        assertEquals(0, h.state.spec.lobes)
        assertEquals(0f, h.state.spec.midribCurve, 1e-6f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `set lobes only remains empty until curve set`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        assertEquals(FleuronStage.Empty, h.stage)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `set curve only remains empty until lobes set`() {
        val h = host()
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        assertEquals(FleuronStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        assertEquals(FleuronStage.Ready, h.stage)
        assertEquals(FleuronVerdict.PLAIN, h.lastMark)
        assertEquals(0.555f, h.state.liveliness, 1e-6f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `full spec at upper bound reaches one liveliness`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(24))
        h.dispatch(FleuronEvent.SetCurve(1f))
        assertEquals(FleuronStage.Ready, h.stage)
        assertEquals(1f, h.state.liveliness, 1e-6f)
    }

    @Test
    fun `lobes below lower bound clamps to three`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(1))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        // 旧 was 为旧主件行为，当前实现已修正：钳制置 degraded（主件 ShelffleuronHost.kt:124、130），stage 为 Degraded。
        assertEquals(FleuronStage.Degraded, h.stage)
        assertEquals(FleuronVerdict.CLAMPED, h.lastMark)
        assertEquals(3, h.state.spec.lobes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lobes above upper bound clamps to twenty four`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(40))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        assertEquals(24, h.state.spec.lobes)
        // 旧 was 为旧主件行为，当前实现已修正：越界叶瓣钳到 24 计一次 clamped（主件 ShelffleuronHost.kt:126）。
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curve below zero clamps to zero`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(-0.2f))
        assertEquals(0f, h.state.spec.midribCurve, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curve above one clamps to one`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(1.4f))
        assertEquals(1f, h.state.spec.midribCurve, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low curve marks rigid and degrades`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.1f))
        assertEquals(FleuronStage.Degraded, h.stage)
        assertEquals(FleuronVerdict.RIGID, h.lastMark)
        assertTrue(h.state.rigid)
        assertEquals(1, h.stats.rigidCount)
    }

    @Test
    fun `lobes dispatch after rigid curve does not double count rigid`() {
        val h = host()
        h.dispatch(FleuronEvent.SetCurve(0.1f))
        h.dispatch(FleuronEvent.SetLobes(12))
        assertEquals(1, h.stats.rigidCount)
        h.dispatch(FleuronEvent.SetLobes(15))
        assertEquals(1, h.stats.rigidCount)
    }

    @Test
    fun `curve at rigid threshold is not rigid`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.15f))
        assertFalse(h.state.rigid)
        assertEquals(FleuronStage.Ready, h.stage)
    }

    @Test
    fun `repeat lobes event counts idempotent`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        h.dispatch(FleuronEvent.SetLobes(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FleuronVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat curve event counts idempotent`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `nan curve settles failed with reason`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(Float.NaN))
        assertEquals(FleuronStage.Failed, h.stage)
        assertEquals(FleuronVerdict.INVALID, h.lastMark)
        assertEquals("midrib curve non-finite", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `infinite curve settles failed`() {
        val h = host()
        h.dispatch(FleuronEvent.SetCurve(Float.POSITIVE_INFINITY))
        assertEquals(FleuronStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        h.dispatch(FleuronEvent.Reset)
        assertEquals(FleuronStage.Empty, h.stage)
        assertEquals(0, h.state.spec.lobes)
        assertEquals(0f, h.state.spec.midribCurve, 1e-6f)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(FleuronEvent.SetLobes(12))
        h.dispatch(FleuronEvent.SetCurve(0.6f))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("rigidCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }
}
