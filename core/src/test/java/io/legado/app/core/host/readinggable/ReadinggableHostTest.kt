package io.legado.app.core.host.readinggable

import io.legado.app.core.host.readinggable.ReadinggableEvent
import io.legado.app.core.host.readinggable.ReadinggableHost
import io.legado.app.core.host.readinggable.ReadinggableMark
import io.legado.app.core.host.readinggable.ReadinggableStage
import io.legado.app.core.host.readinggable.ReadinggableStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读山墙状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggableHostTest {

    @Test
    fun `fresh host starts empty with zero headroom and not bumping`() {
        val h = ReadinggableHost()
        assertEquals(ReadinggableStage.Empty, h.stage)
        assertEquals(0f, h.state.headroom, 1e-4f)
        assertFalse(h.state.bump)
    }

    @Test
    fun `set gable seeds condition and lands ready`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        assertEquals(ReadinggableStage.Ready, h.stage)
        assertEquals(1f, h.state.headroom, 1e-4f)
        assertFalse(h.state.bump)
    }

    @Test
    fun `gable below two hundred clamps to two hundred and counts clamped`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(150f))
        assertEquals(200f, h.state.spec.gableHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggableMark.CLAMPED, h.lastMark)
        assertEquals(ReadinggableStage.Degraded, h.stage)
    }

    @Test
    fun `gable above six hundred clamps to six hundred`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(700f))
        assertEquals(600f, h.state.spec.gableHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seat above one twenty clamps to one twenty`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(150f))
        assertEquals(120f, h.state.spec.seatHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seat below forty clamps to forty and counts clamped`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(20f))
        assertEquals(40f, h.state.spec.seatHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggableMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `normal headroom keeps no bump`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        assertFalse(h.state.bump)
        assertEquals(0.7333f, h.state.headroom, 1e-3f)
    }

    @Test
    fun `worst case headroom stays above bump threshold`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(200f))
        // 最矮山墙配最高坐高：(200 - 120) / 200 = 0.4，仍高于 0.35，不碰头。
        h.dispatch(ReadinggableEvent.SetSeat(120f))
        assertFalse(h.state.bump)
        assertEquals(0.4f, h.state.headroom, 1e-4f)
    }

    @Test
    fun `repeating same gable and seat is idempotent`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        h.dispatch(ReadinggableEvent.SetGable(300f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggableMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set seat before gable is rejected and stays empty`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        assertEquals(ReadinggableStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggableMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gable enters failed and later events are rejected`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(Float.NaN))
        assertEquals(ReadinggableStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        // 主件 fail()（非有限值落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（ReadinggableHost.kt L221-231），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadinggableMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        h.dispatch(ReadinggableEvent.Reset)
        assertEquals(ReadinggableStage.Empty, h.stage)
        assertEquals(0f, h.state.headroom, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(700f))
        h.dispatch(ReadinggableEvent.SetGable(700f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggableStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设山墙 + 设坐高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        h.dispatch(ReadinggableEvent.SetSeat(80f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设山墙 300、坐高未设取 0，余量 = (300−0)/300 = 1.0，不碰头。
    @Test
    fun `gable only blends zero seat part`() {
        val h = ReadinggableHost()
        h.dispatch(ReadinggableEvent.SetGable(300f))
        assertEquals(1f, h.state.headroom, 1e-4f)
        assertFalse(h.state.bump)
    }
}
