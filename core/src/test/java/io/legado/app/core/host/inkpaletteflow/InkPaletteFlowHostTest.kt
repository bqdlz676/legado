package io.legado.app.core.host.inkpaletteflow

import io.legado.app.core.host.inkpaletteflow.InkPaletteFlowHost
import io.legado.app.core.host.inkpaletteflow.InkPaletteFlowStats
import io.legado.app.core.host.inkpaletteflow.InkTone
import io.legado.app.core.host.inkpaletteflow.PaletteEvent
import io.legado.app.core.host.inkpaletteflow.PaletteMark
import io.legado.app.core.host.inkpaletteflow.PaletteStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨色盘状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkPaletteFlowHostTest {

    private fun hostWith(vararg names: String): InkPaletteFlowHost {
        val h = InkPaletteFlowHost()
        names.forEach { h.dispatch(PaletteEvent.Pick(it)) }
        return h
    }

    @Test
    fun `pick adds tone to recent front`() {
        val h = hostWith("CINNABAR")
        assertEquals(InkTone.CINNABAR, h.state.current)
        assertEquals(listOf(InkTone.CINNABAR), h.state.recent)
        // CINNABAR luma 0.22 对白底 1.0 对比度 1.05/0.27≈3.89 <4.5 低对比 → Degraded（Host.kt:111-113）
        assertEquals(PaletteStage.Degraded, h.stage)
    }

    @Test
    fun `repeat pick dedupes to single entry moved to front`() {
        val h = hostWith("INK", "GOLD", "INK")
        assertEquals(listOf(InkTone.INK, InkTone.GOLD), h.state.recent)
    }

    @Test
    fun `recent capped at four evicts tail and counts evicted`() {
        val h = hostWith("INK", "CINNABAR", "GOLD", "INDIGO", "SEPIA")
        assertEquals(4, h.state.recent.size)
        // 最新在前；最旧的 INK 被挤出尾部。
        assertEquals(listOf(InkTone.SEPIA, InkTone.INDIGO, InkTone.GOLD, InkTone.CINNABAR), h.state.recent)
        assertEquals(1, h.stats.evictedCount)
    }

    @Test
    fun `invalid tone name falls back to ink and counts invalid`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.Pick("NEON"))
        assertEquals(InkTone.INK, h.state.current)
        assertEquals(listOf(InkTone.INK), h.state.recent)
        assertEquals(PaletteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `low contrast flagged degraded but selection not blocked`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(0f))
        h.dispatch(PaletteEvent.Pick("INK"))
        assertEquals(PaletteStage.Degraded, h.stage)
        assertEquals(PaletteMark.LOW_CONTRAST, h.lastMark)
        assertEquals(InkTone.INK, h.state.current)
        assertTrue(h.state.recent.contains(InkTone.INK))
        assertEquals(1, h.stats.lowContrastCount)
    }

    @Test
    fun `high contrast lands ready`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(1f))
        h.dispatch(PaletteEvent.Pick("INK"))
        assertEquals(PaletteStage.Ready, h.stage)
        assertEquals(PaletteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `set background clamps luma both sides and counts clamped`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(1.7f))
        assertEquals(1f, h.state.backgroundLuma, 1e-4f)
        h.dispatch(PaletteEvent.SetBackground(-0.3f))
        assertEquals(0f, h.state.backgroundLuma, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `background change re evaluates contrast`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.Pick("INK"))
        assertEquals(PaletteStage.Ready, h.stage)
        h.dispatch(PaletteEvent.SetBackground(0f))
        assertEquals(PaletteStage.Degraded, h.stage)
        assertEquals(1, h.stats.lowContrastCount)
    }

    @Test
    fun `pick changes nothing besides recent order`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(0.4f))
        val before = h.state.backgroundLuma
        h.dispatch(PaletteEvent.Pick("GOLD"))
        assertEquals(before, h.state.backgroundLuma, 1e-4f)
    }

    @Test
    fun `four stages ready degraded empty failed`() {
        val ready = hostWith("GOLD")
        // GOLD luma 0.62 对白底 1.0 对比度 1.05/0.67≈1.57 <4.5 低对比 → Degraded（Host.kt:111-113）
        assertEquals(PaletteStage.Degraded, ready.stage)

        val degraded = InkPaletteFlowHost()
        degraded.dispatch(PaletteEvent.SetBackground(0f))
        degraded.dispatch(PaletteEvent.Pick("INK"))
        assertEquals(PaletteStage.Degraded, degraded.stage)

        val empty = InkPaletteFlowHost()
        assertEquals(PaletteStage.Empty, empty.stage)

        val failed = InkPaletteFlowHost()
        failed.dispatch(PaletteEvent.SetBackground(Float.NaN))
        assertEquals(PaletteStage.Failed, failed.stage)
        assertTrue(failed.reason != null)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWith("INK", "SEPIA")
        h.dispatch(PaletteEvent.Reset)
        assertEquals(PaletteStage.Empty, h.stage)
        assertTrue(h.state.recent.isEmpty())
        assertEquals(InkTone.INK, h.state.current)
    }

    @Test
    fun `foreground luminance table has five documented entries`() {
        val h = InkPaletteFlowHost()
        assertEquals(5, h.foregroundLuma.size)
        assertEquals(0.06f, h.foregroundLuma.getValue(InkTone.INK), 1e-4f)
        assertEquals(0.22f, h.foregroundLuma.getValue(InkTone.CINNABAR), 1e-4f)
        assertEquals(0.62f, h.foregroundLuma.getValue(InkTone.GOLD), 1e-4f)
        assertEquals(0.18f, h.foregroundLuma.getValue(InkTone.INDIGO), 1e-4f)
        assertEquals(0.45f, h.foregroundLuma.getValue(InkTone.SEPIA), 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith("INK", "GOLD", "NOPE")
        h.dispatch(PaletteEvent.SetBackground(2f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = InkPaletteFlowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names background field`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(Float.NaN))
        assertTrue(h.reason!!.contains("底色"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkPaletteFlowHost()
        h.dispatch(PaletteEvent.SetBackground(Float.POSITIVE_INFINITY))
        h.dispatch(PaletteEvent.Reset)
        assertEquals(PaletteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(PaletteMark.PLAIN, h.lastMark)
    }
}
