package io.legado.app.core.host.terrainrelief

import io.legado.app.core.host.terrainrelief.ReliefEvent
import io.legado.app.core.host.terrainrelief.ReliefMark
import io.legado.app.core.host.terrainrelief.ReliefSpec
import io.legado.app.core.host.terrainrelief.ReliefStage
import io.legado.app.core.host.terrainrelief.TerrainReliefHost
import io.legado.app.core.host.terrainrelief.TerrainReliefStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地形隆起状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class TerrainReliefHostTest {

    private val eps = 1e-4f

    private fun host() = TerrainReliefHost()

    private fun readyHost(): TerrainReliefHost {
        val h = TerrainReliefHost()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 3, 30f)))
        h.dispatch(ReliefEvent.SetViewport(100f, 100f))
        return h
    }

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(ReliefStage.Empty, h.stage)
        assertEquals(0, h.state.meshVertices)
        assertEquals(0f, h.state.cameraTiltDeg, eps)
    }

    @Test
    fun `spec clamps upper bounds and counts clamped`() {
        val h = host()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(100f, 150f, 9, 30f)))
        assertEquals(80f, h.state.spec.baseDp, eps)
        assertEquals(120f, h.state.spec.amplitudeDp, eps)
        assertEquals(5, h.state.spec.layers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReliefMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `spec clamps lower bounds and counts clamped`() {
        val h = host()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(-10f, -5f, 0, 30f)))
        assertEquals(0f, h.state.spec.baseDp, eps)
        assertEquals(0f, h.state.spec.amplitudeDp, eps)
        assertEquals(1, h.state.spec.layers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `azimuth normalizes out of range and counts normalized`() {
        val h = host()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 3, 400f)))
        assertEquals(40f, h.state.spec.lightAzimuthDeg, eps)
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 3, -30f)))
        assertEquals(330f, h.state.spec.lightAzimuthDeg, eps)
        assertEquals(2, h.stats.normalizedCount)
        assertEquals(ReliefMark.NORMALIZED, h.lastMark)
    }

    @Test
    fun `azimuth full circle wraps to zero`() {
        val h = host()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 3, 360f)))
        assertEquals(0f, h.state.spec.lightAzimuthDeg, eps)
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 3, 359.5f)))
        assertEquals(359.5f, h.state.spec.lightAzimuthDeg, eps)
    }

    @Test
    fun `tilt clamps upper bound and counts clamped`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetTilt(70f))
        assertEquals(60f, h.state.cameraTiltDeg, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt above forty five auto down one layer`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetTilt(50f))
        assertEquals(1, h.stats.autoDownCount)
        assertEquals(ReliefMark.AUTODOWN, h.lastMark)
        // 层数 3 降为 2：100x100 视口 1 段 × 2 层 × 120 = 240 顶点。
        assertEquals(240, h.state.meshVertices)
    }

    @Test
    fun `tilt under threshold keeps layers`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetTilt(30f))
        assertEquals(0, h.stats.autoDownCount)
        assertEquals(360, h.state.meshVertices)
    }

    @Test
    fun `mesh vertices estimated from area and layers`() {
        val h = readyHost()
        assertEquals(360, h.state.meshVertices)
        assertEquals(ReliefStage.Ready, h.stage)
    }

    @Test
    fun `mesh vertices capped at forty thousand and counts capped`() {
        val h = host()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(10f, 20f, 5, 30f)))
        h.dispatch(ReliefEvent.SetViewport(2000f, 2000f))
        assertEquals(40000, h.state.meshVertices)
        assertEquals(1, h.stats.cappedCount)
        assertEquals(ReliefMark.CAPPED, h.lastMark)
    }

    @Test
    fun `zero or negative viewport enters empty`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetViewport(0f, 100f))
        assertEquals(ReliefStage.Empty, h.stage)
        assertEquals(0, h.state.meshVertices)
        h.dispatch(ReliefEvent.SetViewport(-50f, 100f))
        assertEquals(ReliefStage.Empty, h.stage)
    }

    @Test
    fun `non finite tilt fails with reason`() {
        val h = host()
        h.dispatch(ReliefEvent.SetTilt(Float.NaN))
        assertEquals(ReliefStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetTilt(40f))
        h.dispatch(ReliefEvent.Reset)
        assertEquals(ReliefStage.Empty, h.stage)
        assertEquals(0, h.state.meshVertices)
        assertEquals(0f, h.state.cameraTiltDeg, eps)
    }

    @Test
    fun `degraded stage after clamp`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetSpec(ReliefSpec(100f, 150f, 9, 30f)))
        assertEquals(ReliefStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = readyHost()
        h.dispatch(ReliefEvent.SetTilt(50f))
        h.dispatch(ReliefEvent.SetViewport(2000f, 2000f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["autoDownCount"])
        assertEquals(1, snap["cappedCount"])
        val emptySnap = TerrainReliefStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
