package io.legado.app.core.host.readingparlor

import io.legado.app.core.host.readingparlor.ReadingparlorEvent
import io.legado.app.core.host.readingparlor.ReadingparlorHost
import io.legado.app.core.host.readingparlor.ReadingparlorMark
import io.legado.app.core.host.readingparlor.ReadingparlorStage
import io.legado.app.core.host.readingparlor.ReadingparlorStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起居室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingparlorHostTest {

    @Test
    fun `fresh host starts empty with zero cosiness and no cramp`() {
        val h = ReadingparlorHost()
        assertEquals(ReadingparlorStage.Empty, h.stage)
        assertEquals(0f, h.state.cosiness, 1e-4f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set distance seeds condition and leaves host non empty`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        assertTrue(h.stage != ReadingparlorStage.Empty)
        assertEquals(1200f, h.state.spec.seatingDistanceDp, 1e-4f)
    }

    @Test
    fun `centered distance and full wall reach full cosiness without cramp`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(1f))
        // (1 − 0/2000)×0.5 + 1×0.5 = 0.5 + 0.5 = 1.0，不判局促。
        assertEquals(1f, h.state.cosiness, 1e-4f)
        assertFalse(h.state.cramped)
        assertEquals(ReadingparlorStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `worst legal distance and bare wall stay above cramp gate`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(400f))
        h.dispatch(ReadingparlorEvent.SetWall(0f))
        // (1 − 800/2000)×0.5 + 0 = 0.6×0.5 = 0.3；0.3 ≥ 0.25 不判局促。
        assertEquals(0.3f, h.state.cosiness, 1e-3f)
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `centered distance and half wall give mid cosiness`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(0.5f))
        assertEquals(0.75f, h.state.cosiness, 1e-3f)
    }

    @Test
    fun `distance below four hundred clamps to four hundred and counts clamped`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(-100f))
        assertEquals(400f, h.state.spec.seatingDistanceDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingparlorMark.CLAMPED, h.lastMark)
        assertEquals(ReadingparlorStage.Degraded, h.stage)
    }

    @Test
    fun `distance above two thousand clamps to two thousand`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(3000f))
        assertEquals(2000f, h.state.spec.seatingDistanceDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wall below zero clamps to zero`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(-0.3f))
        assertEquals(0f, h.state.spec.bookWallRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingparlorMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `wall above one clamps to one`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(1.5f))
        assertEquals(1f, h.state.spec.bookWallRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same distance and wall is idempotent`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(0.6f))
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(0.6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingparlorMark.IDEMPOTENT, h.lastMark)
        // 0.5 + 0.6×0.5 = 0.5 + 0.3 = 0.8。
        assertEquals(0.8f, h.state.cosiness, 1e-3f)
    }

    @Test
    fun `wall before distance is rejected and stays empty`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetWall(0.6f))
        assertEquals(ReadingparlorStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingparlorMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite distance enters failed and later events are rejected`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetDistance(Float.NaN))
        assertEquals(ReadingparlorStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingparlorEvent.SetDistance(2000f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingparlorMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite distance enters failed`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(Float.POSITIVE_INFINITY))
        assertEquals(ReadingparlorStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite wall enters failed`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingparlorStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(1f))
        h.dispatch(ReadingparlorEvent.Reset)
        assertEquals(ReadingparlorStage.Empty, h.stage)
        assertEquals(0f, h.state.cosiness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(-100f))
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        assertEquals(ReadingparlorStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(-100f))
        h.dispatch(ReadingparlorEvent.SetWall(0.6f))
        h.dispatch(ReadingparlorEvent.SetWall(0.6f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingparlorStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设座距 + 设墙比两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        h.dispatch(ReadingparlorEvent.SetWall(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设居中座距 1200、墙比未设取 0，舒适度 = (1−0/2000)×0.5 + 0×0.5 = 0.5，未设墙比不判局促。
    @Test
    fun `distance only blends zero wall part`() {
        val h = ReadingparlorHost()
        h.dispatch(ReadingparlorEvent.SetDistance(1200f))
        assertEquals(0.5f, h.state.cosiness, 1e-4f)
        assertFalse(h.state.cramped)
    }
}
