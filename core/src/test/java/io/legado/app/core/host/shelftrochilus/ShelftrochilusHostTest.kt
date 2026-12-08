package io.legado.app.core.host.shelftrochilus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 涡卷纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftrochilusHostTest {

    private fun host() = ShelftrochilusHost()

    private fun turns(h: ShelftrochilusHost, n: Int) {
        h.dispatch(ShelftrochilusEvent.SetTurns(n))
    }

    private fun radius(h: ShelftrochilusHost, v: Float) {
        h.dispatch(ShelftrochilusEvent.SetRadius(v))
    }

    @Test
    fun `initial state empty with zero tightness`() {
        val h = host()
        assertFalse(h.state.uncoiled)
        assertEquals(0f, h.state.tightness, 1e-6f)
        assertEquals(1, h.state.spec.coilTurns)
        assertEquals(2f, h.state.spec.innerRadiusMm, 1e-6f)
        assertEquals(ShelftrochilusStage.Empty, h.stage)
    }

    @Test
    fun `set turns ready with plain mark`() {
        val h = host()
        turns(h, 4)
        assertEquals(4, h.state.spec.coilTurns)
        assertEquals(ShelftrochilusMark.PLAIN, h.lastMark)
        assertEquals(ShelftrochilusStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.7642857f, h.state.tightness, 1e-6f)
    }

    @Test
    fun `set radius after turns ready`() {
        val h = host()
        turns(h, 4)
        radius(h, 21f)
        assertEquals(21f, h.state.spec.innerRadiusMm, 1e-6f)
        assertEquals(ShelftrochilusMark.PLAIN, h.lastMark)
        assertEquals(ShelftrochilusStage.Ready, h.stage)
        assertEquals(0.5392857f, h.state.tightness, 1e-6f)
    }

    @Test
    fun `turns below min clamped to one`() {
        val h = host()
        turns(h, 0)
        assertEquals(1, h.state.spec.coilTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftrochilusMark.CLAMPED, h.lastMark)
        assertEquals(ShelftrochilusStage.Degraded, h.stage)
    }

    @Test
    fun `turns above max clamped to seven`() {
        val h = host()
        turns(h, 9)
        assertEquals(7, h.state.spec.coilTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftrochilusStage.Degraded, h.stage)
    }

    @Test
    fun `radius below min clamped to two`() {
        val h = host()
        turns(h, 4)
        radius(h, 1f)
        assertEquals(2f, h.state.spec.innerRadiusMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftrochilusMark.CLAMPED, h.lastMark)
        assertEquals(ShelftrochilusStage.Degraded, h.stage)
    }

    @Test
    fun `radius above max clamped to forty`() {
        val h = host()
        turns(h, 4)
        radius(h, 60f)
        assertEquals(40f, h.state.spec.innerRadiusMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftrochilusStage.Degraded, h.stage)
    }

    @Test
    fun `radius above gate uncoils and degrades`() {
        val h = host()
        turns(h, 4)
        radius(h, 31f)
        assertTrue(h.state.uncoiled)
        assertEquals(1, h.stats.uncoiledCount)
        assertEquals(ShelftrochilusMark.UNCOILED, h.lastMark)
        assertEquals(ShelftrochilusStage.Degraded, h.stage)
    }

    @Test
    fun `radius equal gate stays coiled`() {
        val h = host()
        turns(h, 4)
        radius(h, 30f)
        assertFalse(h.state.uncoiled)
        assertEquals(0, h.stats.uncoiledCount)
        assertEquals(ShelftrochilusStage.Ready, h.stage)
    }

    @Test
    fun `repeat same pair idempotent`() {
        val h = host()
        turns(h, 4)
        radius(h, 21f)
        turns(h, 4)
        assertEquals(1, h.stats.idempotentCount)
        // 幂等早退跳过 success（Host.kt:124-127,165-168）；turns 首事件 +radius 非幂等事件各计一次 success，successCount=2。
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelftrochilusMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `radius before turns rejected stays empty`() {
        val h = host()
        radius(h, 21f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftrochilusMark.REJECTED, h.lastMark)
        assertEquals(ShelftrochilusStage.Empty, h.stage)
    }

    @Test
    fun `nan radius fails invalid`() {
        val h = host()
        radius(h, Float.NaN)
        assertEquals(ShelftrochilusMark.INVALID, h.lastMark)
        assertEquals(ShelftrochilusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite radius fails invalid then reset clears`() {
        val h = host()
        turns(h, 4)
        radius(h, Float.POSITIVE_INFINITY)
        assertEquals(ShelftrochilusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelftrochilusEvent.Reset)
        assertEquals(ShelftrochilusStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        turns(h, 7)
        radius(h, 31f)
        h.dispatch(ShelftrochilusEvent.Reset)
        assertFalse(h.state.uncoiled)
        assertEquals(0f, h.state.tightness, 1e-6f)
        assertEquals(ShelftrochilusStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max tightness reaches one`() {
        val h = host()
        turns(h, 7)
        radius(h, 2f)
        assertEquals(1f, h.state.tightness, 1e-6f)
        assertFalse(h.state.uncoiled)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        turns(h, 4)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["uncoiledCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    // 主路径：圈数等于下限 1 不钳制，回读圈数，不计 clamped。
    @Test
    fun `turns equal lower bound clamps neither`() {
        val h = host()
        turns(h, 1)
        assertEquals(1, h.state.spec.coilTurns)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：内旋半径等于上限 40mm 不钳制，回读半径，不计 clamped（散卷标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `radius equal upper bound clamps neither`() {
        val h = host()
        turns(h, 4)
        radius(h, 40f)
        assertEquals(40f, h.state.spec.innerRadiusMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
