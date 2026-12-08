package io.legado.app.core.host.readingloft

import io.legado.app.core.host.readingloft.ReadingloftEvent
import io.legado.app.core.host.readingloft.ReadingloftHost
import io.legado.app.core.host.readingloft.ReadingloftMark
import io.legado.app.core.host.readingloft.ReadingloftStage
import io.legado.app.core.host.readingloft.ReadingloftStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读阁楼状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingloftHostTest {

    @Test
    fun `fresh host starts empty with zero headroom and no knock`() {
        val h = ReadingloftHost()
        assertEquals(ReadingloftStage.Empty, h.stage)
        assertEquals(0f, h.state.headroom, 1e-4f)
        assertFalse(h.state.knocksHead)
    }

    @Test
    fun `set clear height seeds condition and leaves host non empty`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        assertTrue(h.stage != ReadingloftStage.Empty)
        assertEquals(2000f, h.state.spec.clearHeightMm, 1e-4f)
    }

    @Test
    fun `tall loft and flat slope reach full headroom without knock`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2600f))
        h.dispatch(ReadingloftEvent.SetSlope(0f))
        // 1400/1400×0.7 + 1×0.3 = 0.7 + 0.3 = 1.0，不判碰头。
        assertEquals(1f, h.state.headroom, 1e-4f)
        assertFalse(h.state.knocksHead)
        assertEquals(ReadingloftStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `short loft and steep slope yield zero headroom and knock`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1200f))
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        // 0×0.7 + 0×0.3 = 0.0，余量 < 0.25 判碰头。
        assertEquals(0f, h.state.headroom, 1e-4f)
        assertTrue(h.state.knocksHead)
        assertEquals(1, h.stats.knocksHeadCount)
        assertEquals(ReadingloftMark.KNOCKS_HEAD, h.lastMark)
        assertEquals(ReadingloftStage.Degraded, h.stage)
    }

    @Test
    fun `headroom exactly at gate does not knock`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1700f))
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        // 500/1400×0.7 + 0 = 0.25，严格小于才碰头，闸门等号不成立。
        assertEquals(0.25f, h.state.headroom, 1e-4f)
        assertFalse(h.state.knocksHead)
    }

    @Test
    fun `headroom just below gate knocks`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1600f))
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        // 400/1400×0.7 = 0.2 < 0.25，判碰头。
        assertEquals(0.2f, h.state.headroom, 1e-3f)
        assertTrue(h.state.knocksHead)
        assertEquals(1, h.stats.knocksHeadCount)
    }

    @Test
    fun `height below twelve hundred clamps to twelve hundred`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1000f))
        assertEquals(1200f, h.state.spec.clearHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingloftMark.CLAMPED, h.lastMark)
        assertEquals(ReadingloftStage.Degraded, h.stage)
    }

    @Test
    fun `height above twenty six hundred clamps to twenty six hundred`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(3000f))
        assertEquals(2600f, h.state.spec.clearHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slope below zero clamps to zero`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(-5f))
        assertEquals(0f, h.state.spec.slopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingloftMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `slope above sixty clamps to sixty`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(70f))
        assertEquals(60f, h.state.spec.slopeDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and slope is idempotent`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingloftMark.IDEMPOTENT, h.lastMark)
        // 800/1400×0.7 + (1-0.5)×0.3 = 0.4 + 0.15 = 0.55。
        assertEquals(0.55f, h.state.headroom, 1e-3f)
    }

    @Test
    fun `slope before height is rejected and stays empty`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        assertEquals(ReadingloftStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingloftMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite slope enters failed and later events are rejected`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(Float.NaN))
        assertEquals(ReadingloftStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingloftEvent.SetClearHeight(2200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingloftMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(Float.POSITIVE_INFINITY))
        assertEquals(ReadingloftStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2600f))
        h.dispatch(ReadingloftEvent.SetSlope(0f))
        h.dispatch(ReadingloftEvent.Reset)
        assertEquals(ReadingloftStage.Empty, h.stage)
        assertEquals(0f, h.state.headroom, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1000f))
        h.dispatch(ReadingloftEvent.SetClearHeight(2600f))
        assertEquals(ReadingloftStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(3000f))
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingloftStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设净高 + 设斜顶角两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(2000f))
        h.dispatch(ReadingloftEvent.SetSlope(30f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设净高下限 1200、斜顶角未设取 0，余量 = 0×0.7 + 1×0.3 = 0.3，不碰头。
    @Test
    fun `height only blends zero slope part`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1200f))
        assertEquals(0.3f, h.state.headroom, 1e-4f)
        assertFalse(h.state.knocksHead)
    }

    @Test
    fun `knock persists across second legal submit and counts once`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1200f))
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        assertTrue(h.state.knocksHead)
        h.dispatch(ReadingloftEvent.SetClearHeight(1300f))
        assertTrue(h.state.knocksHead)
        assertEquals(1, h.stats.knocksHeadCount)
    }

    @Test
    fun `knock re-entry after clear counts a second transition`() {
        val h = ReadingloftHost()
        h.dispatch(ReadingloftEvent.SetClearHeight(1200f))
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        h.dispatch(ReadingloftEvent.SetSlope(0f))
        assertFalse(h.state.knocksHead)
        h.dispatch(ReadingloftEvent.SetSlope(60f))
        assertTrue(h.state.knocksHead)
        assertEquals(2, h.stats.knocksHeadCount)
    }
}
