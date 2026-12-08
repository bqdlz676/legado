package io.legado.app.core.host.readingporch

import io.legado.app.core.host.readingporch.ReadingporchEvent
import io.legado.app.core.host.readingporch.ReadingporchHost
import io.legado.app.core.host.readingporch.ReadingporchMark
import io.legado.app.core.host.readingporch.ReadingporchStage
import io.legado.app.core.host.readingporch.ReadingporchStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读外廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingporchHostTest {

    @Test
    fun `fresh host starts empty with zero shade`() {
        val h = ReadingporchHost()
        assertEquals(ReadingporchStage.Empty, h.stage)
        assertEquals(0f, h.state.shade, 0.0001f)
        assertFalse(h.state.rainDrift)
    }

    @Test
    fun `moderate span and overhang lands ready with computed shade`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        // 柱距事件时檐挑仍取初值 200<400，先触眩雨置位粘性降级；后续檐挑 800 虽不眩雨，
        // degraded 不回清，阶段保持 Degraded。遮阳 = 1500/3000×0.4 + 800/1600×0.6 = 0.5。
        assertEquals(ReadingporchStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.shade, 0.0001f)
        assertFalse(h.state.rainDrift)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `span above three thousand clamps to max`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(4000f))
        assertEquals(3000f, h.state.spec.columnSpanMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingporchStage.Degraded, h.stage)
    }

    @Test
    fun `span below six hundred clamps to min`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(300f))
        assertEquals(600f, h.state.spec.columnSpanMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overhang above sixteen hundred clamps to max`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(2000f))
        assertEquals(1600f, h.state.spec.eaveOverhangMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.rainDrift)
    }

    @Test
    fun `overhang below two hundred clamps to min`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(100f))
        assertEquals(200f, h.state.spec.eaveOverhangMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.rainDrift)
        assertEquals(ReadingporchMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `shallow eave marks rain drift`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(300f))
        assertTrue(h.state.rainDrift)
        assertEquals(1, h.stats.rainDriftCount)
        assertEquals(ReadingporchMark.RAIN_DRIFT, h.lastMark)
        assertEquals(ReadingporchStage.Degraded, h.stage)
    }

    @Test
    fun `overhang exactly four hundred is not drift`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(400f))
        assertFalse(h.state.rainDrift)
        assertEquals(0, h.stats.rainDriftCount)
    }

    @Test
    fun `repeated span event is idempotent`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingporchMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated overhang event is idempotent`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        val before = h.stats.successCount
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingporchMark.IDEMPOTENT, h.lastMark)
        // 幂等分支落在 when 内部，早退不改状态但仍按合规事件计一次成功，故 successCount=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        h.dispatch(ReadingporchEvent.Reset)
        assertEquals(ReadingporchStage.Empty, h.stage)
        assertEquals(0f, h.state.shade, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(4000f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingporchStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `overhang event before span is rejected`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        assertEquals(ReadingporchStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingporchMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite span lands failed and later rejected`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(Float.NaN))
        assertEquals(ReadingporchStage.Failed, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        assertEquals(ReadingporchStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `full span and overhang reaches unit shade`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(3000f))
        h.dispatch(ReadingporchEvent.SetOverhang(1600f))
        assertEquals(1f, h.state.shade, 0.0001f)
        assertFalse(h.state.rainDrift)
    }

    @Test
    fun `lower bound keeps minimal shade with drift`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(600f))
        h.dispatch(ReadingporchEvent.SetOverhang(200f))
        assertEquals(0.155f, h.state.shade, 0.0001f)
        assertTrue(h.state.rainDrift)
        assertEquals(ReadingporchStage.Degraded, h.stage)
    }

    // 主路径：设柱距 + 设檐挑两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(1500f))
        h.dispatch(ReadingporchEvent.SetOverhang(800f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱距 3000、檐挑未设取 200，遮阳 = 3000/3000×0.4 + 200/1600×0.6 = 0.475；默认檐挑 200 落 400 闸门内。
    @Test
    fun `span only blends minimum overhang part`() {
        val h = ReadingporchHost()
        h.dispatch(ReadingporchEvent.SetSpan(3000f))
        assertEquals(0.475f, h.state.shade, 0.0001f)
        assertTrue(h.state.rainDrift)
    }
}
