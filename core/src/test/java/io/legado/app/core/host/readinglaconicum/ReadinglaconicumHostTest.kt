package io.legado.app.core.host.readinglaconicum

import io.legado.app.core.host.readinglaconicum.ReadinglaconicumEvent
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumHost
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumMark
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumStage
import io.legado.app.core.host.readinglaconicum.ReadinglaconicumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读干蒸室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglaconicumHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadinglaconicumHost()
        assertEquals(ReadinglaconicumStage.Empty, h.stage)
        assertEquals(0f, h.state.dryness, 1e-4f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `normal pair sixty degrees three sources keeps ready`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        assertEquals(ReadinglaconicumStage.Ready, h.stage)
        assertEquals(0.54f, h.state.dryness, 1e-4f)
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `temp below minimum clamps to twenty`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(10))
        assertEquals(20, h.state.spec.chamberTempC)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinglaconicumMark.CLAMPED, h.lastMark)
        assertEquals(ReadinglaconicumStage.Degraded, h.stage)
    }

    @Test
    fun `temp above maximum clamps to one twenty`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(150))
        assertEquals(120, h.state.spec.chamberTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sources below minimum clamps to zero`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(-3))
        assertEquals(0, h.state.spec.heatSourceCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sources above maximum clamps to six`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(9))
        assertEquals(6, h.state.spec.heatSourceCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oven above eighty five triggers brittle and degrades`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(100))
        h.dispatch(ReadinglaconicumEvent.SetSources(2))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
        assertEquals(ReadinglaconicumMark.BRITTLE, h.lastMark)
        assertEquals(ReadinglaconicumStage.Degraded, h.stage)
    }

    @Test
    fun `oven within range keeps brittle false`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(70))
        h.dispatch(ReadinglaconicumEvent.SetSources(2))
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `repeated identical temp is idempotent`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglaconicumMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical sources is idempotent`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglaconicumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting sources before temp stays empty and rejected`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        assertEquals(ReadinglaconicumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglaconicumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        h.dispatch(ReadinglaconicumEvent.Reset)
        assertEquals(ReadinglaconicumStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `dryness saturates at one for coolest chamber and full sources`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(20))
        h.dispatch(ReadinglaconicumEvent.SetSources(6))
        assertEquals(1f, h.state.dryness, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(150))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadinglaconicumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设室温 + 设热源两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(60))
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设室温 20、热源未设取 0，干燥度 = (120−20)/100×0.4 + 0/6×0.6 = 0.4，不焦脆。
    @Test
    fun `temp only blends zero source part`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(20))
        assertEquals(0.4f, h.state.dryness, 1e-4f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `later sources event keeps brittle count without double count`() {
        val h = ReadinglaconicumHost()
        h.dispatch(ReadinglaconicumEvent.SetTemp(90))
        h.dispatch(ReadinglaconicumEvent.SetSources(2))
        assertTrue(h.state.brittle)
        h.dispatch(ReadinglaconicumEvent.SetSources(3))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
    }
}
