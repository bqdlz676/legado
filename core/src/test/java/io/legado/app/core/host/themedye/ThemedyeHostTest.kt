package io.legado.app.core.host.themedye

import io.legado.app.core.host.themedye.DyeEvent
import io.legado.app.core.host.themedye.DyeMark
import io.legado.app.core.host.themedye.DyeStage
import io.legado.app.core.host.themedye.ThemedyeHost
import io.legado.app.core.host.themedye.ThemedyeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 基色派生单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ThemedyeHostTest {

    private fun red(p: Int): Int = (p ushr 16) and 0xFF

    private fun green(p: Int): Int = (p ushr 8) and 0xFF

    private fun blue(p: Int): Int = p and 0xFF

    private fun dye(base: Int, step: Int = 500, warm: Int = 0, nowMs: Long = 1000L): ThemedyeHost {
        val h = ThemedyeHost()
        h.dispatch(DyeEvent.Dye(base = base, lightStep = step, warmShift = warm, nowMs = nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no derived entries`() {
        val h = ThemedyeHost()
        assertEquals(DyeStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.derived)
    }

    @Test
    fun `white base stays white across all levels`() {
        val h = dye(base = 0xFFFFFF)
        val e = h.state.entries[0]
        assertEquals(0xFFFFFF, e.lightOne)
        assertEquals(0xFFFFFF, e.lightTwo)
        // 加深阶向黑混合：白通道 blendBlack(255,500)=127=0x7F7F7F；二级步长翻倍封顶 1000 → blendBlack(255,1000)=0。
        assertEquals(0x7F7F7F, e.deepOne)
        assertEquals(0x000000, e.deepTwo)
    }

    @Test
    fun `black base deepens to black but lightens by half then full`() {
        val h = dye(base = 0x000000, step = 500)
        val e = h.state.entries[0]
        assertEquals(0, red(e.deepOne))
        assertEquals(0, red(e.deepTwo))
        assertEquals(127, red(e.lightOne))
        assertEquals(255, red(e.lightTwo))
    }

    @Test
    fun `white base deepens by half then to black`() {
        val h = dye(base = 0xFFFFFF, step = 500)
        val e = h.state.entries[0]
        assertEquals(127, red(e.deepOne))
        assertEquals(0, red(e.deepTwo))
        assertEquals(255, red(e.lightOne))
        assertEquals(255, red(e.lightTwo))
    }

    @Test
    fun `positive warmth adds red and subtracts blue`() {
        val h = dye(base = 0x808080, warm = 32)
        val e = h.state.entries[0]
        assertEquals(160, red(e.warmed))
        assertEquals(128, green(e.warmed))
        assertEquals(96, blue(e.warmed))
    }

    @Test
    fun `negative warmth cools by subtracting red and adding blue`() {
        val h = dye(base = 0x808080, warm = -32)
        val e = h.state.entries[0]
        assertEquals(96, red(e.warmed))
        assertEquals(128, green(e.warmed))
        assertEquals(160, blue(e.warmed))
    }

    @Test
    fun `negative light step clamps to zero and degrades`() {
        val h = dye(base = 0x804020, step = -1)
        assertEquals(DyeMark.OFFSET_CLAMPED, h.lastMark)
        assertEquals(DyeStage.Degraded, h.stage)
        assertEquals(0, h.state.entries[0].stepUsed)
        assertEquals(0x804020, h.state.entries[0].lightOne)
    }

    @Test
    fun `light step above one thousand clamps to one thousand`() {
        val h = dye(base = 0x804020, step = 1500)
        assertEquals(DyeMark.OFFSET_CLAMPED, h.lastMark)
        assertEquals(1000, h.state.entries[0].stepUsed)
        assertEquals(1, h.stats.offsetClampedCount)
    }

    @Test
    fun `warm shift above sixty four clamps to sixty four`() {
        val h = dye(base = 0x808080, warm = 100)
        assertEquals(DyeMark.OFFSET_CLAMPED, h.lastMark)
        assertEquals(64, h.state.entries[0].warmUsed)
    }

    @Test
    fun `negative base color is rejected`() {
        val h = ThemedyeHost()
        h.dispatch(DyeEvent.Dye(base = -5, lightStep = 500, warmShift = 0, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DyeMark.REJECTED, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `base color above white is rejected`() {
        val h = ThemedyeHost()
        h.dispatch(DyeEvent.Dye(base = 0x1000000, lightStep = 500, warmShift = 0, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DyeStage.Empty, h.stage)
    }

    @Test
    fun `negative now ms moves host to failed stage`() {
        val h = ThemedyeHost()
        h.dispatch(DyeEvent.Dye(base = 0x808080, lightStep = 500, warmShift = 0, nowMs = -1L))
        assertEquals(DyeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `two derivations accumulate entries and success count`() {
        val h = ThemedyeHost()
        h.dispatch(DyeEvent.Dye(base = 0x808080, lightStep = 300, warmShift = 0, nowMs = 1L))
        h.dispatch(DyeEvent.Dye(base = 0x404040, lightStep = 300, warmShift = 0, nowMs = 2L))
        assertEquals(2, h.state.derived)
        assertEquals(2, h.stats.successCount)
        assertEquals(DyeStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = dye(base = 0x808080)
        h.dispatch(DyeEvent.Reset)
        assertEquals(DyeStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = dye(base = 0x808080)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["derivedCount"])
        val emptySnap = ThemedyeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
