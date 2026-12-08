package io.legado.app.core.host.readingcryptoporticus2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse

/**
 * 地下廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应。
 */
class Readingcryptoporticus2HostTest {

    private fun host(bayCount: Int = 4, lamp: Float = 0.5f): Readingcryptoporticus2Host =
        Readingcryptoporticus2Host(CryptoporticusSpec(bayCount = bayCount, lampLevel = lamp))

    @Test
    fun `judge6 fresh host starts dark with baseline spec`() {
        val h = host()
        assertEquals(CryptoporticusStage.Dark, h.stage)
        assertEquals(0, h.state.bays)
        assertEquals(0.45f, h.state.glow, 1e-6f)
        assertEquals(4, h.state.spec.bayCount)
    }

    @Test
    fun `judge1 bay count below two and above forty clamp at construction`() {
        val low = Readingcryptoporticus2Host(CryptoporticusSpec(bayCount = 1, lampLevel = 0.5f))
        assertEquals(2, low.state.spec.bayCount)
        val high = Readingcryptoporticus2Host(CryptoporticusSpec(bayCount = 60, lampLevel = 0.5f))
        assertEquals(40, high.state.spec.bayCount)
    }

    @Test
    fun `judge1 inclusive bounds two and forty are preserved`() {
        val lo = host(bayCount = 2)
        assertEquals(2, lo.state.spec.bayCount)
        val hi = host(bayCount = 40)
        assertEquals(40, hi.state.spec.bayCount)
    }

    @Test
    fun `judge2 lamp below zero and above one clamp`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(-0.2f))
        assertEquals(0f, h.state.spec.lampLevel, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(CryptoporticusEvent.Light(1.6f))
        assertEquals(1f, h.state.spec.lampLevel, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `judge2 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0f))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(CryptoporticusEvent.Light(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge3 glow follows lamp level times nine tenths`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.5f))
        assertEquals(0.45f, h.state.glow, 1e-6f)
    }

    @Test
    fun `judge3 step increments bays one per visit and caps at bay count`() {
        val h = host(bayCount = 3)
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Step)
        assertEquals(3, h.state.bays)
        h.dispatch(CryptoporticusEvent.Step)
        assertEquals(3, h.state.bays)
    }

    @Test
    fun `judge4 bays reaching bay count lands walked`() {
        val h = host(bayCount = 3)
        repeat(3) { h.dispatch(CryptoporticusEvent.Step) }
        assertEquals(CryptoporticusStage.Walked, h.stage)
        assertEquals(CryptoporticusMark.WALKED, h.lastMark)
        assertEquals(1, h.stats.walkedCount)
    }

    @Test
    fun `judge4 equality boundary reaching exactly full counts walked`() {
        val h = host(bayCount = 2)
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Step)
        assertEquals(2, h.state.bays)
        assertTrue(h.state.bays >= h.state.spec.bayCount)
        assertEquals(CryptoporticusStage.Walked, h.stage)
    }

    @Test
    fun `judge5 same lamp repeated leaves glow unchanged and marks idempotent`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.5f))
        val glowAfterFirst = h.state.glow
        h.dispatch(CryptoporticusEvent.Light(0.5f))
        assertEquals(glowAfterFirst, h.state.glow, 1e-6f)
        assertEquals(CryptoporticusMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `judge5 step at full stays unchanged and marks idempotent`() {
        val h = host(bayCount = 2)
        repeat(2) { h.dispatch(CryptoporticusEvent.Step) }
        val baysBefore = h.state.bays
        h.dispatch(CryptoporticusEvent.Step)
        assertEquals(baysBefore, h.state.bays)
        assertEquals(CryptoporticusMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `judge6 reset clears bays and lands sealed`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Reset)
        assertEquals(CryptoporticusStage.Sealed, h.stage)
        assertEquals(0, h.state.bays)
        assertEquals(0.45f, h.state.glow, 1e-6f)
    }

    @Test
    fun `boundary non finite lamp is rejected and state untouched`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(Float.NaN))
        assertEquals(CryptoporticusMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CryptoporticusStage.Dark, h.stage)
        h.dispatch(CryptoporticusEvent.Light(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `darken clears glow and returns to dark`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.8f))
        h.dispatch(CryptoporticusEvent.Darken)
        assertEquals(CryptoporticusStage.Dark, h.stage)
        assertEquals(0f, h.state.glow, 1e-6f)
    }

    @Test
    fun `light at zero keeps dark`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0f))
        assertEquals(CryptoporticusStage.Dark, h.stage)
        assertEquals(0f, h.state.glow, 1e-6f)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.8f))
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Reset)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.8f))
        h.dispatch(CryptoporticusEvent.Step)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = Readingcryptoporticus2Stats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(Readingcryptoporticus2Stats.Empty.snapshot().values.all { it == 0 })
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.5f))
        h.dispatch(CryptoporticusEvent.Step)
        h.dispatch(CryptoporticusEvent.Darken)
        assertEquals(3, h.stats.eventTotal)
    }

    // 主路径：点灯 + 巡进各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(CryptoporticusEvent.Light(0.8f))
        h.dispatch(CryptoporticusEvent.Step)
        assertEquals(2, h.stats.successCount)
    }
}
