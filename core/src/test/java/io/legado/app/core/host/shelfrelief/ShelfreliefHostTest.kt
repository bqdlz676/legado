package io.legado.app.core.host.shelfrelief

import io.legado.app.core.host.shelfrelief.ReliefSpec
import io.legado.app.core.host.shelfrelief.ShelfreliefEvent
import io.legado.app.core.host.shelfrelief.ShelfreliefHost
import io.legado.app.core.host.shelfrelief.ShelfreliefMark
import io.legado.app.core.host.shelfrelief.ShelfreliefStage
import io.legado.app.core.host.shelfrelief.ShelfreliefStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架浮雕板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfreliefHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no wear`() {
        val h = ShelfreliefHost()
        assertEquals(ShelfreliefStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.worn)
        assertEquals(0.5f, h.state.spec.reliefHeightMm, 1e-4f)
        assertEquals(0f, h.state.spec.groundDensity, 1e-4f)
    }

    @Test
    fun `set height seeds condition and lands ready`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        assertEquals(ShelfreliefStage.Ready, h.stage)
        assertEquals(6f, h.state.spec.reliefHeightMm, 1e-4f)
        assertEquals(0.3f, h.state.depth, 1e-4f)
    }

    @Test
    fun `ground density blends into depth`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(0.5f))
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(0.2f))
        assertEquals(0.5f, h.state.spec.reliefHeightMm, 1e-4f)
        h.dispatch(ShelfreliefEvent.SetHeight(20f))
        assertEquals(12f, h.state.spec.reliefHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfreliefMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `ground out of range clamps to bounds`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(-0.2f))
        assertEquals(0f, h.state.spec.groundDensity, 1e-4f)
        h.dispatch(ShelfreliefEvent.SetGround(1.5f))
        assertEquals(1f, h.state.spec.groundDensity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low height flags worn and counts it`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(1.4f))
        h.dispatch(ShelfreliefEvent.SetGround(0f))
        assertTrue(h.state.worn)
        assertEquals(1, h.stats.wornCount)
        assertEquals(ShelfreliefMark.WORN, h.lastMark)
        assertEquals(ShelfreliefStage.Degraded, h.stage)
    }

    @Test
    fun `set ground before height is rejected and stays empty`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetGround(0.5f))
        assertEquals(ShelfreliefStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfreliefMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.groundDensity, 1e-4f)
    }

    @Test
    fun `repeating same height and ground is idempotent`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(0.5f))
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfreliefMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.groundDensity, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped height still counts clamped not idempotent`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(0.2f))
        h.dispatch(ShelfreliefEvent.SetHeight(0.2f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `height at exactly one point five does not wear`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(1.5f))
        h.dispatch(ShelfreliefEvent.SetGround(0f))
        assertFalse(h.state.worn)
        assertEquals(0, h.stats.wornCount)
    }

    @Test
    fun `max terms reach full depth`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(12f))
        h.dispatch(ShelfreliefEvent.SetGround(1f))
        assertEquals(1f, h.state.depth, 1e-4f)
        assertFalse(h.state.worn)
    }

    @Test
    fun `min terms keep minimal depth`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(0.5f))
        h.dispatch(ShelfreliefEvent.SetGround(0f))
        assertEquals(0.025f, h.state.depth, 1e-4f)
        assertTrue(h.state.worn)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(1f))
        h.dispatch(ShelfreliefEvent.SetGround(0.95f))
        h.dispatch(ShelfreliefEvent.Reset)
        assertEquals(ShelfreliefStage.Empty, h.stage)
        assertFalse(h.state.worn)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite ground enters failed and later events are rejected`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(Float.NaN))
        assertEquals(ShelfreliefStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfreliefEvent.SetHeight(7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfreliefMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(6f))
        h.dispatch(ShelfreliefEvent.SetGround(Float.POSITIVE_INFINITY))
        assertEquals(ShelfreliefStage.Failed, h.stage)
        h.dispatch(ShelfreliefEvent.Reset)
        assertEquals(ShelfreliefStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(0.2f))
        h.dispatch(ShelfreliefEvent.SetHeight(0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfreliefStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(ReliefSpec(0.5f, 0f), h.state.spec)
    }

    // 主路径：浮凸高等于下限 0.5mm 不钳制，回读高度，不计 clamped（磨平标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(0.5f))
        assertEquals(0.5f, h.state.spec.reliefHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：底纹密等于上限 1 不钳制，回读密度，不计 clamped。
    @Test
    fun `ground equal upper bound clamps neither`() {
        val h = ShelfreliefHost()
        h.dispatch(ShelfreliefEvent.SetHeight(12f))
        h.dispatch(ShelfreliefEvent.SetGround(1f))
        assertEquals(1f, h.state.spec.groundDensity, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
