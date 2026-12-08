package io.legado.app.core.host.readingpavement

import io.legado.app.core.host.readingpavement.ReadingpavementEvent
import io.legado.app.core.host.readingpavement.ReadingpavementHost
import io.legado.app.core.host.readingpavement.ReadingpavementMark
import io.legado.app.core.host.readingpavement.ReadingpavementStage
import io.legado.app.core.host.readingpavement.ReadingpavementStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读铺地状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpavementHostTest {

    @Test
    fun `fresh host starts empty with zero steadiness and not slippery`() {
        val h = ReadingpavementHost()
        assertEquals(ReadingpavementStage.Empty, h.stage)
        assertEquals(0f, h.state.steadiness, 1e-4f)
        assertFalse(h.state.slippery)
    }

    @Test
    fun `set joint seeds condition and leaves host non empty`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        assertTrue(h.stage != ReadingpavementStage.Empty)
        assertEquals(10f, h.state.spec.jointWidthMm, 1e-4f)
    }

    @Test
    fun `medium joint and seven tenths friction compute steady point six six`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        // 0.7×0.8 + (1−10/20)×0.2 = 0.56 + 0.1 = 0.66，不判打滑。
        assertEquals(0.66f, h.state.steadiness, 1e-4f)
        assertFalse(h.state.slippery)
        assertEquals(ReadingpavementStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `low friction slips and degrades`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.3f))
        // 0.3 < 0.35 判打滑。
        assertTrue(h.state.slippery)
        assertEquals(1, h.stats.slipperyCount)
        assertEquals(ReadingpavementMark.SLIPPERY, h.lastMark)
        assertEquals(ReadingpavementStage.Degraded, h.stage)
        assertEquals(0.34f, h.state.steadiness, 1e-3f)
    }

    @Test
    fun `joint reset after slip does not double count slippery`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.3f))
        assertEquals(1, h.stats.slipperyCount)
        // 缝宽重设：打滑持续，计数不再增加。
        h.dispatch(ReadingpavementEvent.SetJoint(12f))
        assertEquals(1, h.stats.slipperyCount)
        assertTrue(h.state.slippery)
    }

    @Test
    fun `friction thirty five does not slip`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.35f))
        // 严格小于才打滑，闸门等号不成立。
        assertFalse(h.state.slippery)
        assertEquals(ReadingpavementStage.Ready, h.stage)
    }

    @Test
    fun `friction thirty four slips`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.34f))
        assertTrue(h.state.slippery)
        assertEquals(1, h.stats.slipperyCount)
    }

    @Test
    fun `joint below zero clamps to zero`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(-5f))
        assertEquals(0f, h.state.spec.jointWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpavementMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpavementStage.Degraded, h.stage)
        assertFalse(h.state.slippery)
    }

    @Test
    fun `joint above twenty clamps to twenty`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(25f))
        assertEquals(20f, h.state.spec.jointWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `friction below point one clamps to point one`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.05f))
        assertEquals(0.1f, h.state.spec.frictionCoef, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpavementMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `friction above one clamps to one`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(1.2f))
        assertEquals(1f, h.state.spec.frictionCoef, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.slippery)
    }

    @Test
    fun `repeating same joint and friction is idempotent`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpavementMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.66f, h.state.steadiness, 1e-4f)
    }

    @Test
    fun `friction before joint is rejected and stays empty`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        assertEquals(ReadingpavementStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpavementMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite joint enters failed and later events are rejected`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingpavementStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpavementMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        h.dispatch(ReadingpavementEvent.Reset)
        assertEquals(ReadingpavementStage.Empty, h.stage)
        assertEquals(0f, h.state.steadiness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(25f))
        h.dispatch(ReadingpavementEvent.SetJoint(25f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpavementStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设缝宽 + 设摩擦两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(10f))
        h.dispatch(ReadingpavementEvent.SetFriction(0.7f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设缝宽下限 0、摩擦未设取 0，安稳度 = 0×0.8 + (1−0/20)×0.2 = 0.2，未设摩擦不判打滑。
    @Test
    fun `joint only blends zero friction part`() {
        val h = ReadingpavementHost()
        h.dispatch(ReadingpavementEvent.SetJoint(0f))
        assertEquals(0.2f, h.state.steadiness, 1e-4f)
        assertFalse(h.state.slippery)
    }
}
