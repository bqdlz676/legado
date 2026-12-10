package io.legado.app.core.host.goldleaf

import io.legado.app.core.host.goldleaf.GoldleafEvent
import io.legado.app.core.host.goldleaf.GoldleafHost
import io.legado.app.core.host.goldleaf.GoldleafMark
import io.legado.app.core.host.goldleaf.GoldleafStage
import io.legado.app.core.host.goldleaf.GoldleafStats
import io.legado.app.core.host.goldleaf.LeafPatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 金箔贴面状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GoldleafHostTest {

    @Test
    fun `fresh host starts empty with zero sheen`() {
        val h = GoldleafHost()
        assertEquals(GoldleafStage.Empty, h.stage)
        assertTrue(h.state.patches.isEmpty())
        assertEquals(0f, h.state.sheen, 1e-4f)
        assertEquals(0f, h.state.lightAngle, 1e-4f)
    }

    @Test
    fun `ready patches compute sheen at zero angle`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(
            LeafPatch("标题", 0f),
            LeafPatch("边框", 0.2f),
        )))
        assertEquals(GoldleafStage.Ready, h.stage)
        assertEquals(0.9f, h.state.sheen, 1e-4f)
    }

    @Test
    fun `unknown region falls back to title and counts invalid`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("书签", 0.3f))))
        assertEquals("标题", h.state.patches[0].region)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GoldleafMark.INVALID, h.lastMark)
        assertEquals(GoldleafStage.Degraded, h.stage)
    }

    @Test
    fun `loss out of range is clamped both sides`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(
            LeafPatch("标题", 1.7f),
            LeafPatch("边框", -0.2f),
        )))
        assertEquals(1f, h.state.patches[0].loss, 1e-4f)
        assertEquals(0f, h.state.patches[1].loss, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(GoldleafMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `angle beyond cycle wraps modulo and counts wrapped`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("纹章", 0f))))
        h.dispatch(GoldleafEvent.SetLight(400f))
        assertEquals(40f, h.state.lightAngle, 1e-4f)
        h.dispatch(GoldleafEvent.SetLight(-30f))
        assertEquals(330f, h.state.lightAngle, 1e-4f)
        assertEquals(2, h.stats.wrappedCount)
        assertEquals(GoldleafMark.WRAPPED, h.lastMark)
    }

    @Test
    fun `empty patch list leaves sheen zero and counts empty`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(emptyList()))
        assertEquals(0f, h.state.sheen, 1e-4f)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(GoldleafMark.EMPTY, h.lastMark)
        assertEquals(GoldleafStage.Empty, h.stage)
    }

    @Test
    fun `perpendicular light cancels sheen`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0f))))
        h.dispatch(GoldleafEvent.SetLight(90f))
        assertEquals(0f, h.state.sheen, 1e-6f)
    }

    @Test
    fun `non finite angle enters failed with reason`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.SetLight(Float.NaN))
        assertEquals(GoldleafStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite loss enters failed with reason`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", Float.POSITIVE_INFINITY))))
        assertEquals(GoldleafStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0.1f))))
        h.dispatch(GoldleafEvent.SetLight(120f))
        h.dispatch(GoldleafEvent.Reset)
        assertEquals(GoldleafStage.Empty, h.stage)
        assertTrue(h.state.patches.isEmpty())
        assertEquals(0f, h.state.sheen, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0f))))
        h.dispatch(GoldleafEvent.SetLight(400f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["wrappedCount"])
        val emptySnap = GoldleafStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `degraded stage after wrapped angle`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0.2f))))
        h.dispatch(GoldleafEvent.SetLight(720f))
        assertEquals(GoldleafStage.Degraded, h.stage)
    }

    @Test
    fun `set light before data ready keeps empty and retains angle`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.SetLight(120f))
        assertEquals(GoldleafStage.Empty, h.stage)
        assertEquals(120f, h.state.lightAngle, 1e-4f)
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0f))))
        assertEquals(0.5f, h.state.sheen, 1e-4f)
    }

    @Test
    fun `event after failed is rejected`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.SetLight(Float.NEGATIVE_INFINITY))
        h.dispatch(GoldleafEvent.DataReady(listOf(LeafPatch("标题", 0f))))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GoldleafMark.REJECTED, h.lastMark)
    }

    // 边界 · 角度恰 360 回绕到 0；359 不回绕。
    @Test
    fun `angle boundary cycle wraps at three sixty not before`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.SetLight(360f))
        assertEquals(0f, h.state.lightAngle, 1e-4f)
        assertEquals(1, h.stats.wrappedCount)
        val h2 = GoldleafHost()
        h2.dispatch(GoldleafEvent.SetLight(359f))
        assertEquals(359f, h2.state.lightAngle, 1e-4f)
        assertEquals(0, h2.stats.wrappedCount)
        assertEquals(GoldleafMark.PLAIN, h2.lastMark)
    }

    // 边界 · 损耗 0 与 1 处于边界内不触发钳制。
    @Test
    fun `loss at zero and one not clamped`() {
        val h = GoldleafHost()
        h.dispatch(GoldleafEvent.DataReady(listOf(
            LeafPatch("标题", 0f),
            LeafPatch("纹章", 1f),
        )))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0f, h.state.patches[0].loss, 1e-4f)
        assertEquals(1f, h.state.patches[1].loss, 1e-4f)
    }
}
