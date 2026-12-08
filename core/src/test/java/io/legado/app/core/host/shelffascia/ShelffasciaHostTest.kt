package io.legado.app.core.host.shelffascia

import io.legado.app.core.host.shelffascia.ShelffasciaEvent
import io.legado.app.core.host.shelffascia.ShelffasciaHost
import io.legado.app.core.host.shelffascia.ShelffasciaMark
import io.legado.app.core.host.shelffascia.ShelffasciaStage
import io.legado.app.core.host.shelffascia.ShelffasciaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 束带线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelffasciaHostTest {

    @Test
    fun `fresh host starts empty with zero stretch and no cut short`() {
        val h = ShelffasciaHost()
        assertEquals(ShelffasciaStage.Empty, h.stage)
        assertEquals(0f, h.state.stretch, 1e-4f)
        assertFalse(h.state.cutShort)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        assertTrue(h.stage != ShelffasciaStage.Empty)
        assertEquals(42f, h.state.spec.bandHeightMm, 1e-4f)
    }

    @Test
    fun `moderate height and projection land ready without cut short`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(60f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        // 60/120×0.7 + 25/50×0.3 = 0.35 + 0.15 = 0.50，出挑 25mm 不大于带高 60mm。
        assertEquals(0.50f, h.state.stretch, 1e-4f)
        assertFalse(h.state.cutShort)
        assertEquals(ShelffasciaStage.Ready, h.stage)
    }

    @Test
    fun `stretch blends height and projection parts`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(90f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        // 90/120×0.7 + 25/50×0.3 = 0.525 + 0.15 = 0.675。
        assertEquals(0.675f, h.state.stretch, 1e-4f)
    }

    @Test
    fun `height below six clamps to six and counts clamped`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(-5f))
        assertEquals(6f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelffasciaMark.CLAMPED, h.lastMark)
        assertEquals(ShelffasciaStage.Degraded, h.stage)
    }

    @Test
    fun `height above one hundred twenty clamps to one hundred twenty`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(150f))
        assertEquals(120f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below two millimeters clamps to two`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        h.dispatch(ShelffasciaEvent.SetProjection(0.1f))
        assertEquals(2f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection above fifty millimeters clamps to fifty`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        h.dispatch(ShelffasciaEvent.SetProjection(60f))
        assertEquals(50f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection exceeding height is flagged cut short`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(20f))
        h.dispatch(ShelffasciaEvent.SetProjection(30f))
        assertTrue(h.state.cutShort)
        assertEquals(1, h.stats.cutShortCount)
        assertEquals(ShelffasciaMark.CUTSHORT, h.lastMark)
        assertEquals(ShelffasciaStage.Degraded, h.stage)
    }

    @Test
    fun `height event keeps cut short without double count`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(20f))
        h.dispatch(ShelffasciaEvent.SetProjection(30f))
        assertTrue(h.state.cutShort)
        h.dispatch(ShelffasciaEvent.SetHeight(10f))
        assertTrue(h.state.cutShort)
        assertEquals(1, h.stats.cutShortCount)
    }

    @Test
    fun `cut short clears then re-enters counts second time`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(20f))
        h.dispatch(ShelffasciaEvent.SetProjection(30f))
        assertEquals(1, h.stats.cutShortCount)
        h.dispatch(ShelffasciaEvent.SetHeight(40f))
        assertFalse(h.state.cutShort)
        h.dispatch(ShelffasciaEvent.SetHeight(20f))
        assertTrue(h.state.cutShort)
        assertEquals(2, h.stats.cutShortCount)
    }

    @Test
    fun `projection equal to height does not cut short`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(30f))
        h.dispatch(ShelffasciaEvent.SetProjection(30f))
        assertFalse(h.state.cutShort)
        assertEquals(0, h.stats.cutShortCount)
    }

    @Test
    fun `repeating same height and projection is idempotent`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(60f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        h.dispatch(ShelffasciaEvent.SetHeight(60f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelffasciaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.50f, h.state.stretch, 1e-4f)
    }

    @Test
    fun `projection before height is rejected and stays empty`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        assertEquals(ShelffasciaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffasciaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(Float.NaN))
        assertEquals(ShelffasciaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffasciaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite projection enters failed`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        h.dispatch(ShelffasciaEvent.SetProjection(Float.POSITIVE_INFINITY))
        assertEquals(ShelffasciaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(60f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        h.dispatch(ShelffasciaEvent.Reset)
        assertEquals(ShelffasciaStage.Empty, h.stage)
        assertEquals(0f, h.state.stretch, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(150f))
        h.dispatch(ShelffasciaEvent.SetHeight(60f))
        assertEquals(ShelffasciaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(150f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        h.dispatch(ShelffasciaEvent.SetProjection(25f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelffasciaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：带高等于下限 6mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(6f))
        assertEquals(6f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(ShelffasciaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：出挑量等于上限 50mm 不钳制，不计 clamped。
    @Test
    fun `projection equal upper bound clamps neither`() {
        val h = ShelffasciaHost()
        h.dispatch(ShelffasciaEvent.SetHeight(42f))
        h.dispatch(ShelffasciaEvent.SetProjection(50f))
        assertEquals(50f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
