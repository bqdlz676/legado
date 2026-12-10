package io.legado.app.core.host.readingcoenaculum

import io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumEvent
import io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumHost
import io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumMark
import io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumStage
import io.legado.app.core.host.readingcoenaculum.ReadingcoenaculumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 晚读厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcoenaculumHostTest {

    @Test
    fun `fresh host starts empty with zero spec and dim`() {
        val h = ReadingcoenaculumHost()
        assertEquals(ReadingcoenaculumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.tiers)
        assertEquals(0, h.state.spec.lamps)
        assertEquals(0f, h.state.comfort, 1e-6f)
        assertFalse(h.state.glaring)
    }

    @Test
    fun `set tiers lands ready with configured tiers`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        assertEquals(ReadingcoenaculumStage.Ready, h.stage)
        assertEquals(3, h.state.spec.tiers)
    }

    @Test
    fun `set tiers and lamps computes comfort at midpoint`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(24))
        assertEquals(0.5f, h.state.comfort, 1e-6f)
    }

    @Test
    fun `tiers below one clamps to one and counts clamped`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(0))
        assertEquals(1, h.state.spec.tiers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcoenaculumStage.Degraded, h.stage)
        assertEquals(ReadingcoenaculumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tiers above six clamps to six`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(9))
        assertEquals(6, h.state.spec.tiers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lamps below one clamps one and above forty eight clamps forty eight`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(0))
        assertEquals(1, h.state.spec.lamps)
        h.dispatch(ReadingcoenaculumEvent.SetLamps(60))
        assertEquals(48, h.state.spec.lamps)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `dense lamps glare and counts glaring`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(37))
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
        assertEquals(ReadingcoenaculumStage.Degraded, h.stage)
        assertEquals(ReadingcoenaculumMark.GLARING, h.lastMark)
    }

    @Test
    fun `lamps at ceiling stay non glaring`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(36))
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    @Test
    fun `comfort spans low to full across range`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(1))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(1))
        assertEquals(0.0864583f, h.state.comfort, 1e-6f)
        h.dispatch(ReadingcoenaculumEvent.SetTiers(6))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(48))
        assertEquals(1f, h.state.comfort, 1e-6f)
    }

    @Test
    fun `lamps buffered before tiers still reports empty`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetLamps(24))
        assertEquals(ReadingcoenaculumStage.Empty, h.stage)
        assertEquals(24, h.state.spec.lamps)
    }

    @Test
    fun `repeating same tiers counts idempotent`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(0))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(37))
        h.dispatch(ReadingcoenaculumEvent.Reset)
        assertEquals(ReadingcoenaculumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.tiers)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcoenaculumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `boundary tiers and lamps are not clamped`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(1))
        h.dispatch(ReadingcoenaculumEvent.SetTiers(6))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(1))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(48))
        assertEquals(0, h.stats.clampedCount)
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(3))
        h.dispatch(ReadingcoenaculumEvent.SetLamps(24))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设层数、灯位未设取 0，舒适度 = 6/6×0.45 + 0 = 0.45，不眩目。
    @Test
    fun `tiers only blends zero lamp part`() {
        val h = ReadingcoenaculumHost()
        h.dispatch(ReadingcoenaculumEvent.SetTiers(6))
        assertEquals(0.45f, h.state.comfort, 1e-6f)
        assertFalse(h.state.glaring)
    }
}
