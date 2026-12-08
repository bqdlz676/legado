package io.legado.app.core.host.inkshade

import io.legado.app.core.host.inkshade.InkshadeEvent
import io.legado.app.core.host.inkshade.InkshadeHost
import io.legado.app.core.host.inkshade.InkshadeMark
import io.legado.app.core.host.inkshade.InkshadeStage
import io.legado.app.core.host.inkshade.InkshadeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨阴状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkshadeHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no dead black`() {
        val h = InkshadeHost()
        assertEquals(InkshadeStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.deadBlack)
    }

    @Test
    fun `set area seeds condition and leaves host non empty`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        assertTrue(h.stage != InkshadeStage.Empty)
        assertEquals(0.5f, h.state.spec.shadowAreaRatio, 1e-4f)
    }

    @Test
    fun `broad light stays readable without dead black`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(1f))
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        // 1×0.6 + 0.5×0.4 = 0.6 + 0.2 = 0.8，灰度不超 0.92，不判死黑。
        assertEquals(0.8f, h.state.depth, 1e-4f)
        assertFalse(h.state.deadBlack)
        assertEquals(InkshadeStage.Ready, h.stage)
    }

    @Test
    fun `heavy gray ink yields deep shade and dead black`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(0.95f))
        // 0.5×0.6 + 0.95×0.4 = 0.3 + 0.38 = 0.68，灰度 > 0.92 判死黑。
        assertEquals(0.68f, h.state.depth, 1e-4f)
        assertTrue(h.state.deadBlack)
        assertEquals(1, h.stats.deadBlackCount)
        assertEquals(InkshadeMark.DEAD_BLACK, h.lastMark)
        assertEquals(InkshadeStage.Degraded, h.stage)
    }

    @Test
    fun `medium shade lands at half depth`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        // 0.5×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.deadBlack)
    }

    @Test
    fun `grayness at ninety two percent does not dead black while ninety three does`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(0.92f))
        assertFalse(h.state.deadBlack)
        h.dispatch(InkshadeEvent.SetGrayness(0.93f))
        assertTrue(h.state.deadBlack)
    }

    @Test
    fun `area below zero clamps to zero and counts clamped`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(-0.2f))
        assertEquals(0f, h.state.spec.shadowAreaRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkshadeMark.CLAMPED, h.lastMark)
        assertEquals(InkshadeStage.Degraded, h.stage)
    }

    @Test
    fun `area above one clamps to one`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(1.5f))
        assertEquals(1f, h.state.spec.shadowAreaRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grayness below zero clamps to zero`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(-0.3f))
        assertEquals(0f, h.state.spec.inkGrayness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkshadeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `grayness above one clamps to one`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(1.4f))
        assertEquals(1f, h.state.spec.inkGrayness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same area and grayness is idempotent`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkshadeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `grayness before area is rejected and stays empty`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        assertEquals(InkshadeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkshadeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite area enters failed and later events are rejected`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(Float.NaN))
        assertEquals(InkshadeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkshadeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(1f))
        h.dispatch(InkshadeEvent.SetGrayness(0.5f))
        h.dispatch(InkshadeEvent.Reset)
        assertEquals(InkshadeStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(1.5f))
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        assertEquals(InkshadeStage.Degraded, h.stage)
        h.dispatch(InkshadeEvent.Reset)
        assertEquals(InkshadeStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(-0.2f))
        h.dispatch(InkshadeEvent.SetArea(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 幂等需 rawGray!=null（Host.kt:123），本用例未设灰度，第二次重复面积非幂等、再次计钳制 → clampedCount=2、idempotentCount=0
        assertEquals(2, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = InkshadeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names area field`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names area field 用例应产出 reason" }
        assertTrue(reason.contains("背光比"))
    }

    @Test
    fun `failed reason names grayness field`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(0.5f))
        h.dispatch(InkshadeEvent.SetGrayness(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names grayness field 用例应产出 reason" }
        assertTrue(reason.contains("灰度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkshadeHost()
        h.dispatch(InkshadeEvent.SetArea(Float.POSITIVE_INFINITY))
        h.dispatch(InkshadeEvent.Reset)
        assertEquals(InkshadeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkshadeMark.PLAIN, h.lastMark)
    }
}
