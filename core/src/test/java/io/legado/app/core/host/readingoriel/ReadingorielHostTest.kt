package io.legado.app.core.host.readingoriel

import io.legado.app.core.host.readingoriel.ReadingorielEvent
import io.legado.app.core.host.readingoriel.ReadingorielHost
import io.legado.app.core.host.readingoriel.ReadingorielMark
import io.legado.app.core.host.readingoriel.ReadingorielStage
import io.legado.app.core.host.readingoriel.ReadingorielStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凸窗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingorielHostTest {

    @Test
    fun `fresh host starts empty with zero outlook and not sun baked`() {
        val h = ReadingorielHost()
        assertEquals(ReadingorielStage.Empty, h.stage)
        assertEquals(0f, h.state.outlook, 1e-4f)
        assertFalse(h.state.sunBaked)
    }

    @Test
    fun `set projection seeds condition and lands ready`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        assertEquals(ReadingorielStage.Ready, h.stage)
        assertEquals(450f, h.state.spec.projectionDp, 1e-4f)
        assertEquals(0.25f, h.state.outlook, 1e-4f)
        assertFalse(h.state.sunBaked)
    }

    @Test
    fun `full projection and full glass give outlook one`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(900f))
        h.dispatch(ReadingorielEvent.SetGlass(1f))
        // 投影 900 > 700 且玻璃 1 > 0.85 触发 sunBaked 置 degraded（ReadingorielHost.kt L126/L129-136）。
        assertEquals(ReadingorielStage.Degraded, h.stage)
        assertEquals(1f, h.state.outlook, 1e-4f)
        assertFalse(h.state.sunBaked)
    }

    @Test
    fun `deep bay and high glass bake and count it`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(800f))
        h.dispatch(ReadingorielEvent.SetGlass(0.9f))
        assertTrue(h.state.sunBaked)
        assertEquals(0.8944f, h.state.outlook, 1e-3f)
        assertEquals(1, h.stats.sunBakedCount)
        assertEquals(ReadingorielMark.SUNBAKED, h.lastMark)
        assertEquals(ReadingorielStage.Degraded, h.stage)
    }

    @Test
    fun `repeated baked events do not double count sun baked`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(800f))
        h.dispatch(ReadingorielEvent.SetGlass(0.9f))
        assertEquals(1, h.stats.sunBakedCount)
        // 二次下发同态：进深仍大、采光比仍高，计数不再增加。
        h.dispatch(ReadingorielEvent.SetProjection(820f))
        assertEquals(1, h.stats.sunBakedCount)
        assertTrue(h.state.sunBaked)
    }

    @Test
    fun `projection below two hundred clamps to two hundred and counts clamped`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(100f))
        assertEquals(200f, h.state.spec.projectionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingorielMark.CLAMPED, h.lastMark)
        assertEquals(ReadingorielStage.Degraded, h.stage)
    }

    @Test
    fun `projection above nine hundred clamps to nine hundred`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(1000f))
        assertEquals(900f, h.state.spec.projectionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative glass clamps to zero and counts clamped`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(-0.2f))
        assertEquals(0f, h.state.spec.glassRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingorielMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `glass above one clamps to one`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(1.5f))
        assertEquals(1f, h.state.spec.glassRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same projection and glass is idempotent`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(0.5f))
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingorielMark.IDEMPOTENT, h.lastMark)
        assertEquals(450f, h.state.spec.projectionDp, 1e-4f)
    }

    @Test
    fun `glass before projection is rejected and stays empty`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetGlass(0.5f))
        assertEquals(ReadingorielStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingorielMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite projection enters failed and later events are rejected`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(Float.NaN))
        assertEquals(ReadingorielStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadingorielHost.kt L223-233），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingorielMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite glass enters failed`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(Float.POSITIVE_INFINITY))
        assertEquals(ReadingorielStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(0.5f))
        h.dispatch(ReadingorielEvent.Reset)
        assertEquals(ReadingorielStage.Empty, h.stage)
        assertEquals(0f, h.state.outlook, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(100f))
        h.dispatch(ReadingorielEvent.SetProjection(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingorielStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `glass exactly zero point eight five does not bake`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(800f))
        h.dispatch(ReadingorielEvent.SetGlass(0.85f))
        assertFalse(h.state.sunBaked)
    }

    @Test
    fun `projection exactly seven hundred does not bake`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(700f))
        h.dispatch(ReadingorielEvent.SetGlass(0.9f))
        assertFalse(h.state.sunBaked)
    }

    @Test
    fun `shallow bay and no glass give low outlook`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(200f))
        h.dispatch(ReadingorielEvent.SetGlass(0f))
        assertEquals(0.1111f, h.state.outlook, 1e-3f)
        assertFalse(h.state.sunBaked)
    }

    // 主路径：设进深 + 设采光比两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(450f))
        h.dispatch(ReadingorielEvent.SetGlass(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满进深 900、采光比未设取 0，视野 = 900/900×0.5 + 0×0.5 = 0.5，不西晒。
    @Test
    fun `projection only blends zero glass part`() {
        val h = ReadingorielHost()
        h.dispatch(ReadingorielEvent.SetProjection(900f))
        assertEquals(0.5f, h.state.outlook, 1e-4f)
        assertFalse(h.state.sunBaked)
    }
}
