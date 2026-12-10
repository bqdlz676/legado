package io.legado.app.core.host.readingchapel

import io.legado.app.core.host.readingchapel.ReadingchapelEvent
import io.legado.app.core.host.readingchapel.ReadingchapelHost
import io.legado.app.core.host.readingchapel.ReadingchapelMark
import io.legado.app.core.host.readingchapel.ReadingchapelStage
import io.legado.app.core.host.readingchapel.ReadingchapelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读小堂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingchapelHostTest {

    @Test
    fun `fresh host starts empty with zero solemnity and not dazzled`() {
        val h = ReadingchapelHost()
        assertEquals(ReadingchapelStage.Empty, h.stage)
        assertEquals(0f, h.state.solemnity, 1e-4f)
        assertFalse(h.state.dazzled)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        assertTrue(h.stage != ReadingchapelStage.Empty)
        assertEquals(2400f, h.state.spec.naveHeightDp, 1e-4f)
    }

    @Test
    fun `tall hall with plain glass computes full solemnity without dazzle`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        // 1×0.7 + 1×0.3 = 1.0，不判炫光。
        assertEquals(1f, h.state.solemnity, 1e-4f)
        assertFalse(h.state.dazzled)
        assertEquals(ReadingchapelStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `low hall flooded with glass dazzles and degrades`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(600f))
        h.dispatch(ReadingchapelEvent.SetGlass(1f))
        // 0.25×0.7 + 0 = 0.175；窗比 1 > 0.85，判炫光。
        assertTrue(h.state.dazzled)
        assertEquals(1, h.stats.dazzledCount)
        assertEquals(ReadingchapelMark.DAZZLED, h.lastMark)
        assertEquals(ReadingchapelStage.Degraded, h.stage)
        assertEquals(0.175f, h.state.solemnity, 1e-3f)
    }

    @Test
    fun `glass ratio eighty five does not dazzle`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0.85f))
        // 严格大于才炫光，闸门等号不成立。
        assertFalse(h.state.dazzled)
        assertEquals(ReadingchapelStage.Ready, h.stage)
    }

    @Test
    fun `glass ratio eighty six dazzles`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0.86f))
        assertTrue(h.state.dazzled)
        assertEquals(1, h.stats.dazzledCount)
    }

    @Test
    fun `height below six hundred clamps to six hundred`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(0f))
        assertEquals(600f, h.state.spec.naveHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingchapelMark.CLAMPED, h.lastMark)
        assertEquals(ReadingchapelStage.Degraded, h.stage)
    }

    @Test
    fun `height above twenty four hundred clamps to twenty four hundred`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(3000f))
        assertEquals(2400f, h.state.spec.naveHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glass below zero clamps to zero`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(-0.2f))
        assertEquals(0f, h.state.spec.glassRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `glass above one clamps to one`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(1.3f))
        assertEquals(1f, h.state.spec.glassRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and glass is idempotent`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingchapelMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.solemnity, 1e-4f)
    }

    @Test
    fun `glass before height is rejected and stays empty`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetGlass(0.5f))
        assertEquals(ReadingchapelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchapelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(Float.NaN))
        assertEquals(ReadingchapelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingchapelEvent.SetGlass(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchapelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite glass enters failed`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(Float.POSITIVE_INFINITY))
        assertEquals(ReadingchapelStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        h.dispatch(ReadingchapelEvent.Reset)
        assertEquals(ReadingchapelStage.Empty, h.stage)
        assertEquals(0f, h.state.solemnity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(0f))
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        assertEquals(ReadingchapelStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(3000f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingchapelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(2400f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `dazzled clears when glass drops`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(600f))
        h.dispatch(ReadingchapelEvent.SetGlass(1f))
        assertTrue(h.state.dazzled)
        h.dispatch(ReadingchapelEvent.SetGlass(0f))
        assertFalse(h.state.dazzled)
        assertEquals(1, h.stats.dazzledCount)
        // 依生产件 KDoc ③：glass 回落到 0 后，solemnity = 600/2400×0.7 + (1−0)×0.3 = 0.475。
        assertEquals(0.475f, h.state.solemnity, 1e-3f)
        assertEquals(ReadingchapelStage.Degraded, h.stage)
    }

    @Test
    fun `later height event keeps dazzled count without double count`() {
        val h = ReadingchapelHost()
        h.dispatch(ReadingchapelEvent.SetHeight(600f))
        h.dispatch(ReadingchapelEvent.SetGlass(1f))
        h.dispatch(ReadingchapelEvent.SetHeight(700f))
        assertTrue(h.state.dazzled)
        assertEquals(1, h.stats.dazzledCount)
    }
}
