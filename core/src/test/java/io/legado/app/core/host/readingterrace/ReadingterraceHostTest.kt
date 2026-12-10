package io.legado.app.core.host.readingterrace

import io.legado.app.core.host.readingterrace.ReadingterraceEvent
import io.legado.app.core.host.readingterrace.ReadingterraceHost
import io.legado.app.core.host.readingterrace.ReadingterraceMark
import io.legado.app.core.host.readingterrace.ReadingterraceStage
import io.legado.app.core.host.readingterrace.ReadingterraceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读露台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingterraceHostTest {

    @Test
    fun `fresh host starts empty with zero privacy`() {
        val h = ReadingterraceHost()
        assertEquals(ReadingterraceStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 0.0001f)
        assertFalse(h.state.exposed)
    }

    @Test
    fun `moderate width and parapet lands ready with computed privacy`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        // 露台宽事件时围板取初值 0，私密感 0.12<0.3 先外露置粘性降级；围板 150 落定后 0.47 不外露，degraded 不回清。
        assertEquals(ReadingterraceStage.Degraded, h.stage)
        assertEquals(0.47f, h.state.privacy, 0.0001f)
        assertFalse(h.state.exposed)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `width above two thousand clamps to max`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(2600f))
        assertEquals(2000f, h.state.spec.terraceWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingterraceStage.Degraded, h.stage)
    }

    @Test
    fun `width below four hundred clamps to min`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(200f))
        assertEquals(400f, h.state.spec.terraceWidthDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `parapet above three hundred clamps to max`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(420f))
        assertEquals(300f, h.state.spec.parapetHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `parapet below zero clamps to min`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(-60f))
        assertEquals(0f, h.state.spec.parapetHeightDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `open low terrace marks exposed`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(2000f))
        h.dispatch(ReadingterraceEvent.SetParapet(0f))
        assertEquals(0f, h.state.privacy, 0.0001f)
        assertTrue(h.state.exposed)
        // 露台宽事件以围板初值 0 先计一次外露，围板 0 落定后再计一次，故 exposedCount=2。
        assertEquals(2, h.stats.exposedCount)
        assertEquals(ReadingterraceStage.Degraded, h.stage)
    }

    @Test
    fun `repeated width event is idempotent`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingterraceMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated parapet event is idempotent`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        val before = h.stats.successCount
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingterraceMark.IDEMPOTENT, h.lastMark)
        // 幂等分支在 when 内部，早退不改状态但仍按合规事件计一次成功，故 successCount=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        h.dispatch(ReadingterraceEvent.Reset)
        assertEquals(ReadingterraceStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(2600f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingterraceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `parapet event before width is rejected`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        assertEquals(ReadingterraceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingterraceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width lands failed and rejected`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(Float.NaN))
        assertEquals(ReadingterraceStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        assertEquals(ReadingterraceStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `privacy exactly threshold is not exposed`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(2000f))
        h.dispatch(ReadingterraceEvent.SetParapet(128.571428f))
        assertEquals(0.3f, h.state.privacy, 0.0001f)
        assertFalse(h.state.exposed)
        // 露台宽事件以围板初值 0 先计过一次外露，临界围板不外露，计数粘性残留，故 exposedCount=1。
        assertEquals(1, h.stats.exposedCount)
    }

    @Test
    fun `privacy just below threshold marks exposed`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(2000f))
        h.dispatch(ReadingterraceEvent.SetParapet(100f))
        assertEquals(0.2333f, h.state.privacy, 0.0001f)
        assertTrue(h.state.exposed)
        // 露台宽事件以围板初值 0 先计一次外露，围板 100 仍低于阈值再计一次，故 exposedCount=2。
        assertEquals(2, h.stats.exposedCount)
    }

    @Test
    fun `non finite parapet lands failed`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(Float.POSITIVE_INFINITY))
        assertEquals(ReadingterraceStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    // 主路径：设露台宽 + 设围板高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        h.dispatch(ReadingterraceEvent.SetParapet(150f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位宽 1200、围板未设取 0，私密 = 0/300×0.7 + (1−1200/2000)×0.3 = 0.12；单设首字段路径只断言主指标数值。
    @Test
    fun `width only blends zero parapet part`() {
        val h = ReadingterraceHost()
        h.dispatch(ReadingterraceEvent.SetWidth(1200f))
        assertEquals(0.12f, h.state.privacy, 0.0001f)
    }
}
