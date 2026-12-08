package io.legado.app.core.host.sealink

import io.legado.app.core.host.sealink.InkEvent
import io.legado.app.core.host.sealink.InkMark
import io.legado.app.core.host.sealink.InkStage
import io.legado.app.core.host.sealink.SealInkHost
import io.legado.app.core.host.sealink.SealInkStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸色朱色叠加纯 JVM 单测：ARGB 通道与亮度差断言均为具体值——改坏行为即变红。
 */
class SealInkHostTest {

    private val paper = 0xFFFFFFFF.toInt()
    private val seal = 0xFFC03028.toInt()
    private val darkGray = 0xFF5F5F5F.toInt()
    private val edgeGray = 0xFF606060.toInt()

    private fun host() = SealInkHost()

    private fun mix(h: SealInkHost, paper: Int, seal: Int, cover: Int, nowMs: Long = 1700000000000L) {
        h.dispatch(InkEvent.Mix(paper = paper, seal = seal, cover = cover, nowMs = nowMs))
    }

    @Test
    fun `fresh host starts empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.blended)
        assertEquals(0, h.state.paperLuma)
        assertEquals(0, h.state.sealLuma)
        assertEquals(0, h.state.contrast)
        assertFalse(h.state.dark)
        assertFalse(h.state.brightenNeeded)
        assertEquals(InkStage.Empty, h.stage)
    }

    @Test
    fun `zero cover keeps paper color`() {
        val h = host()
        mix(h, paper, seal, 0)
        assertEquals(paper, h.state.blended)
        assertEquals(255, h.state.paperLuma)
        assertEquals(90, h.state.sealLuma)
        assertEquals(165, h.state.contrast)
        assertFalse(h.state.dark)
        assertFalse(h.state.brightenNeeded)
    }

    @Test
    fun `full cover takes seal color`() {
        val h = host()
        mix(h, paper, seal, 1000)
        assertEquals(seal, h.state.blended)
        assertTrue(h.state.dark)
        assertTrue(h.state.brightenNeeded)
        assertEquals(InkMark.BRIGHTEN, h.lastMark)
    }

    @Test
    fun `half cover blends channels to expected value`() {
        val h = host()
        mix(h, paper, seal, 500)
        val expected = (255 shl 24) or (223 shl 16) or (151 shl 8) or 147
        assertEquals(expected, h.state.blended)
        assertEquals(165, h.state.contrast)
        assertFalse(h.state.dark)
        assertFalse(h.state.brightenNeeded)
    }

    @Test
    fun `contrast stays symmetric after swapping colors`() {
        val h = host()
        mix(h, seal, paper, 500)
        assertEquals(165, h.state.contrast)
        assertEquals(90, h.state.paperLuma)
        assertEquals(255, h.state.sealLuma)
    }

    @Test
    fun `dark gray below threshold flagged dark and brighten`() {
        val h = host()
        mix(h, paper, darkGray, 1000)
        assertTrue(h.state.dark)
        assertTrue(h.state.brightenNeeded)
        assertEquals(1, h.stats.darkCount)
        assertEquals(1, h.stats.brightenCount)
    }

    @Test
    fun `edge gray at threshold stays not dark`() {
        val h = host()
        mix(h, paper, edgeGray, 1000)
        assertFalse(h.state.dark)
        assertFalse(h.state.brightenNeeded)
    }

    @Test
    fun `transparent paper fails and counts invalid`() {
        val h = host()
        mix(h, 0x00FFFFFF, seal, 500)
        assertEquals(InkStage.Failed, h.stage)
        assertEquals(InkMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `transparent seal fails`() {
        val h = host()
        mix(h, paper, 0x00FFFFFF, 500)
        assertEquals(InkStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `cover above thousand clamps and degrades`() {
        val h = host()
        mix(h, paper, seal, 1200)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkMark.CLAMPED, h.lastMark)
        assertEquals(InkStage.Degraded, h.stage)
    }

    @Test
    fun `negative cover clamps to zero`() {
        val h = host()
        mix(h, paper, seal, -1)
        assertEquals(paper, h.state.blended)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `reset restores empty result`() {
        val h = host()
        mix(h, paper, seal, 800)
        h.dispatch(InkEvent.Reset)
        assertEquals(0, h.state.blended)
        assertEquals(0, h.state.contrast)
        assertFalse(h.state.dark)
        assertEquals(InkStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        mix(h, paper, seal, 1000)
        mix(h, paper, seal, 1000)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["brightenCount"])
        val emptySnap = SealInkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event timestamp anchor is carried without system clock`() {
        val h = host()
        mix(h, paper, seal, 300, nowMs = 1700111222333L)
        assertEquals(1700111222333L, h.lastEventMs)
    }

    @Test
    fun `events after failed are rejected and counted`() {
        val h = host()
        mix(h, 0x00FFFFFF, seal, 100)
        mix(h, paper, seal, 100)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `luma and contrast stay inside byte bounds`() {
        val h = host()
        mix(h, paper, seal, 500)
        assertTrue(h.state.paperLuma in 0..255)
        assertTrue(h.state.sealLuma in 0..255)
        assertTrue(h.state.contrast >= 0)
    }
}
