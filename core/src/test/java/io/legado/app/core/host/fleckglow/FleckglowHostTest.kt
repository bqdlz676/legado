package io.legado.app.core.host.fleckglow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 金片反光单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 对齐度 = 1000 − |角度−90|×10 钳制 0..1000；反光 = 光照 × 对齐度 / 1000；闪白 = 反光 > 900。
 */
class FleckglowHostTest {

    private fun host() = FleckglowHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.angle)
        assertEquals(0, h.state.light)
        assertEquals(0, h.state.reflect)
        assertEquals(false, h.state.flashWhite)
        assertEquals(FleckglowStage.Empty, h.stage)
        assertEquals(FleckglowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `perpendicular full light reflects full`() {
        val h = host()
        h.glow(angle = 90, light = 1000, nowMs = 0L)
        assertEquals(1000, h.state.reflect)
        assertTrue(h.state.flashWhite)
    }

    @Test
    fun `edge angle alignment is reduced`() {
        val h = host()
        assertEquals(100, h.alignmentOf(0))
        assertEquals(100, h.alignmentOf(180))
        assertEquals(0, h.alignmentOf(270))
    }

    @Test
    fun `reflect matches integer projection`() {
        val h = host()
        h.glow(angle = 0, light = 1000, nowMs = 0L)
        val expected = 1000L * h.alignmentOf(0) / 1000L
        assertEquals(expected.toInt(), h.state.reflect)
        assertEquals(100, h.state.reflect)
    }

    @Test
    fun `flash white when reflect above nine hundred`() {
        val h = host()
        h.glow(angle = 90, light = 1000, nowMs = 0L)
        assertTrue(h.state.reflect > 900)
        assertTrue(h.state.flashWhite)
        assertEquals("fleckglow.flash", h.state.copyKey)
    }

    @Test
    fun `suggested angle forty five when flashing`() {
        val h = host()
        h.glow(angle = 90, light = 1000, nowMs = 0L)
        assertEquals(45, h.state.suggestedAngle)
        assertEquals(FleckglowMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `suggested angle ninety when dim`() {
        val h = host()
        h.glow(angle = 270, light = 500, nowMs = 0L)
        assertEquals(0, h.state.reflect)
        assertEquals(90, h.state.suggestedAngle)
    }

    @Test
    fun `suggested angle keeps current otherwise`() {
        val h = host()
        h.glow(angle = 90, light = 500, nowMs = 0L)
        assertEquals(500, h.state.reflect)
        assertEquals(90, h.state.suggestedAngle)
    }

    @Test
    fun `negative angle fails invalid`() {
        val h = host()
        h.glow(angle = -1, light = 500, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FleckglowMark.INVALID, h.lastMark)
        assertEquals(FleckglowStage.Failed, h.stage)
    }

    @Test
    fun `angle three sixty fails invalid`() {
        val h = host()
        h.glow(angle = 360, light = 500, nowMs = 0L)
        assertEquals("angle-out-of-range", h.lastHint)
        assertEquals(FleckglowStage.Failed, h.stage)
    }

    @Test
    fun `light negative fails invalid`() {
        val h = host()
        h.glow(angle = 90, light = -1, nowMs = 0L)
        assertEquals("light-out-of-range", h.lastHint)
        assertEquals(FleckglowMark.INVALID, h.lastMark)
        assertEquals(FleckglowStage.Failed, h.stage)
    }

    @Test
    fun `light one thousand one fails invalid`() {
        val h = host()
        h.glow(angle = 90, light = 1001, nowMs = 0L)
        assertEquals(FleckglowMark.INVALID, h.lastMark)
        assertEquals(FleckglowStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.glow(angle = 90, light = 500, nowMs = -1L)
        assertEquals("negative-time", h.lastHint)
        assertEquals(FleckglowStage.Failed, h.stage)
    }

    @Test
    fun `reflect stays in zero to thousand`() {
        val h = host()
        val angles = listOf(0, 45, 90, 135, 180, 225, 270, 315)
        for (a in angles) {
            h.glow(angle = a, light = 1000, nowMs = 0L)
            assertTrue(h.state.reflect in 0..1000)
        }
    }

    @Test
    fun `broad angle alignment clamps at zero`() {
        val h = host()
        h.glow(angle = 270, light = 1000, nowMs = 0L)
        assertEquals(0, h.alignmentOf(270))
        assertFalse(h.state.flashWhite)
    }

    @Test
    fun `reset clears observation`() {
        val h = host()
        h.glow(angle = 90, light = 500, nowMs = 0L)
        h.dispatch(FleckglowEvent.Reset)
        assertEquals(0, h.state.reflect)
        assertEquals(FleckglowStage.Empty, h.stage)
        assertEquals(FleckglowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.glow(angle = 90, light = 1000, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；直接调 glow 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["rejectedCount"])
    }

    @Test
    fun `综合批次分项计数快照键与提示带取值`() {
        val h = host()
        h.glow(angle = 90, light = 1000, nowMs = 0L)
        h.glow(angle = 90, light = 500, nowMs = 0L)
        h.glow(angle = -1, light = 500, nowMs = 0L)
        val s = h.stats
        // 直接调 glow 未走 dispatch，eventTotal=0
        assertEquals(0, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("finishedCount"))
        val warm = host().glow(angle = 90, light = 500, nowMs = 0L)
        assertTrue(warm.prompt.contains("500"))
    }

    @Test
    fun `反光恰九百不闪白复位不清零失败后面孔保留前态`() {
        val edge = host().glow(angle = 90, light = 900, nowMs = 0L)
        assertEquals(900, edge.reflect)
        assertFalse(edge.flashWhite)
        assertEquals("fleckglow.warm", edge.copyKey)
        assertEquals(90, edge.suggestedAngle)

        val h = host()
        h.glow(angle = 90, light = 500, nowMs = 0L)
        h.dispatch(FleckglowEvent.Reset)
        h.glow(angle = 90, light = 500, nowMs = 0L)
        assertEquals(2, h.stats.finishedCount)

        val h2 = host()
        h2.glow(angle = 90, light = 500, nowMs = 0L)
        h2.glow(angle = -1, light = 500, nowMs = 0L)
        assertEquals("fleckglow.warm", h2.state.copyKey)
        assertEquals(1, h2.stats.invalidCount)
    }
}
