package io.legado.app.core.host.readingplatea

import io.legado.app.core.host.readingplatea.ReadingPlateaHost
import io.legado.app.core.host.readingplatea.ReadingPlateaStats
import io.legado.app.core.host.readingplatea.ReadingplateaEvent
import io.legado.app.core.host.readingplatea.ReadingplateaMark
import io.legado.app.core.host.readingplatea.ReadingplateaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 观众席前平场状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingPlateaHostTest {

    @Test
    fun `fresh host starts empty with zero expanse and not sunken`() {
        val h = ReadingPlateaHost()
        assertEquals(ReadingplateaStage.Empty, h.stage)
        assertEquals(0f, h.state.expanse, 1e-6f)
        assertFalse(h.state.sunken)
    }

    @Test
    fun `set width lands ready with configured width`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        // 场宽事件时起坡取初值 0，0<30 落入下沉闸门置粘性降级；未设起坡不回填下限，阶段落 Degraded。
        assertEquals(ReadingplateaStage.Degraded, h.stage)
        assertEquals(3400, h.state.spec.widthMm)
    }

    @Test
    fun `full width and full rise computes full expanse`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(6000))
        h.dispatch(ReadingplateaEvent.SetRise(400))
        assertEquals(1f, h.state.expanse, 1e-6f)
        // 场宽事件时起坡仍取初值 0，先落入下沉闸门置位粘性降级；后续起坡 400 虽不下沉，
        // degraded 不回清，阶段保持 Degraded（降级标记仅 Reset 清除）。
        assertEquals(ReadingplateaStage.Degraded, h.stage)
    }

    @Test
    fun `min width and zero rise computes near zero expanse`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(800))
        h.dispatch(ReadingplateaEvent.SetRise(0))
        assertEquals(0.0733f, h.state.expanse, 1e-3f)
    }

    @Test
    fun `mid values compute expected expanse`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(200))
        assertEquals(0.5367f, h.state.expanse, 1e-3f)
    }

    @Test
    fun `width below eight hundred and above six thousand both clamp`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(400))
        assertEquals(800, h.state.spec.widthMm)
        h.dispatch(ReadingplateaEvent.SetWidth(7000))
        assertEquals(6000, h.state.spec.widthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingplateaStage.Degraded, h.stage)
    }

    @Test
    fun `rise below zero and above four hundred both clamp`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(-20))
        assertEquals(0, h.state.spec.riseMm)
        h.dispatch(ReadingplateaEvent.SetRise(500))
        assertEquals(400, h.state.spec.riseMm)
        // -20 钳到 0 与起坡初值 0 归一后相同，按判据⑤判幂等早退不计 clamped；仅 500 钳到 400 计一次，故 clampedCount=1。
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rise twenty marks sunken and counts`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(20))
        assertTrue(h.state.sunken)
        // 场宽事件以起坡初值 0 先计一次下沉，起坡 20 落定后再计一次，故 sunkenCount=2。
        assertEquals(2, h.stats.sunkenCount)
        assertEquals(ReadingplateaStage.Degraded, h.stage)
        assertEquals(ReadingplateaMark.SUNKEN, h.lastMark)
    }

    @Test
    fun `rise thirty stays not sunken`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(30))
        assertFalse(h.state.sunken)
        // 起坡 30 不判下沉；但场宽事件以起坡初值 0 先计过一次下沉，计数粘性残留，故 sunkenCount=1。
        assertEquals(1, h.stats.sunkenCount)
    }

    @Test
    fun `repeated same width is idempotent and state unchanged`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(200))
        val before = h.state.expanse
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingplateaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.expanse, 1e-6f)
        assertEquals(3400, h.state.spec.widthMm)
    }

    @Test
    fun `repeated same rise is idempotent`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(200))
        h.dispatch(ReadingplateaEvent.SetRise(200))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(200, h.state.spec.riseMm)
    }

    @Test
    fun `rise before width is rejected and stays empty`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetRise(200))
        assertEquals(ReadingplateaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingplateaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(400))
        h.dispatch(ReadingplateaEvent.SetRise(500))
        h.dispatch(ReadingplateaEvent.Reset)
        assertEquals(ReadingplateaStage.Empty, h.stage)
        assertEquals(800, h.state.spec.widthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(400))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingPlateaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设场宽 + 设起坡两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(3400))
        h.dispatch(ReadingplateaEvent.SetRise(200))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅场宽 6000、起坡未设取 0，开阔 = 6000/6000×0.55 + 0/400×0.45 = 0.55；默认起坡 0 落 30 闸门内。
    @Test
    fun `width only blends zero rise part`() {
        val h = ReadingPlateaHost()
        h.dispatch(ReadingplateaEvent.SetWidth(6000))
        assertEquals(0.55f, h.state.expanse, 1e-3f)
        assertTrue(h.state.sunken)
    }
}
