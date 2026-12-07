package io.legado.app.core.host.ringlabel

import io.legado.app.core.host.ringlabel.LabelTier
import io.legado.app.core.host.ringlabel.RinglabelEvent
import io.legado.app.core.host.ringlabel.RinglabelMark
import io.legado.app.core.host.ringlabel.RinglabelStage
import io.legado.app.core.host.ringlabel.RinglabelStats
import io.legado.app.core.host.ringlabel.RinglabelHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环内标签单测：百分比文案、剩余时长档位、字号档与隐藏支路全部断言具体值。
 */
class RinglabelHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    private fun hostWith(
        percentMilli: Int,
        ringWidthPx: Int = 60,
        remainMs: Long = 120_000L,
    ): RinglabelHost {
        val h = RinglabelHost()
        h.dispatch(RinglabelEvent.Evaluate(percentMilli, nowMs + remainMs, ringWidthPx, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with blank label`() {
        val h = RinglabelHost()
        assertEquals(RinglabelStage.Empty, h.stage)
        assertEquals("", h.state.percentText)
        assertFalse(h.state.remainVisible)
    }

    @Test
    fun `wide ring shows percent and minute remain text`() {
        val h = hostWith(500, 60, 120_000L)
        assertEquals("50%", h.state.percentText)
        assertEquals("剩 2 分", h.state.remainText)
        assertEquals(LabelTier.Spacious, h.state.tier)
        assertTrue(h.state.remainVisible)
    }

    @Test
    fun `narrow ring hides remain text and uses compact tier`() {
        val h = hostWith(500, 20, 120_000L)
        assertEquals(LabelTier.Compact, h.state.tier)
        assertFalse(h.state.remainVisible)
        assertEquals("", h.state.remainText)
        assertEquals(RinglabelMark.HIDDEN_REMAIN, h.lastMark)
        assertEquals(1, h.stats.hiddenRemainCount)
    }

    @Test
    fun `full percent renders one hundred percent`() {
        val h = hostWith(1000)
        assertEquals("100%", h.state.percentText)
    }

    @Test
    fun `zero percent renders zero percent`() {
        val h = hostWith(0)
        assertEquals("0%", h.state.percentText)
    }

    @Test
    fun `percent above full clamps and degrades`() {
        val h = hostWith(1500)
        assertEquals("100%", h.state.percentText)
        assertEquals(RinglabelMark.CLAMPED, h.lastMark)
        assertEquals(RinglabelStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `percent below minus one counts invalid and clamps to zero`() {
        val h = hostWith(-9)
        assertEquals("0%", h.state.percentText)
        assertEquals(RinglabelMark.INVALID, h.lastMark)
        assertEquals(RinglabelStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `remain text buckets seconds`() {
        val h = hostWith(300, 60, 30_000L)
        assertEquals("剩 30 秒", h.state.remainText)
    }

    @Test
    fun `remain text buckets minutes`() {
        val h = hostWith(300, 60, 300_000L)
        assertEquals("剩 5 分", h.state.remainText)
    }

    @Test
    fun `remain text buckets hours`() {
        val h = hostWith(300, 60, 7_200_000L)
        assertEquals("剩 2 时", h.state.remainText)
    }

    @Test
    fun `past deadline clamps remain to zero seconds`() {
        val h = RinglabelHost()
        h.dispatch(RinglabelEvent.Evaluate(300, nowMs - 5_000L, 60, nowMs))
        assertEquals("剩 0 秒", h.state.remainText)
    }

    @Test
    fun `tier boundary twenty seven compact twenty eight regular forty eight spacious`() {
        val narrow = hostWith(300, 27)
        assertEquals(LabelTier.Compact, narrow.state.tier)
        val middle = hostWith(300, 28)
        assertEquals(LabelTier.Regular, middle.state.tier)
        val wide = hostWith(300, 48)
        assertEquals(LabelTier.Spacious, wide.state.tier)
    }

    @Test
    fun `not loaded percent milli lands empty with blank label`() {
        val h = RinglabelHost()
        h.dispatch(RinglabelEvent.Evaluate(-1, nowMs, 60, nowMs))
        assertEquals(RinglabelStage.Empty, h.stage)
        assertEquals("", h.state.percentText)
        assertFalse(h.state.remainVisible)
    }

    @Test
    fun `percent milli rounds to integer percent`() {
        val h = hostWith(505)
        assertEquals("51%", h.state.percentText)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(500)
        h.dispatch(RinglabelEvent.DataMissing("标签源断了"))
        assertEquals(RinglabelStage.Failed, h.stage)
        assertEquals("标签源断了", h.reason)
    }

    @Test
    fun `reset restores empty state`() {
        val h = hostWith(500)
        h.dispatch(RinglabelEvent.Reset)
        assertEquals(RinglabelStage.Empty, h.stage)
        assertEquals("", h.state.percentText)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = hostWith(500)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val empty = RinglabelStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
