package io.legado.app.core.host.timeread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 单章阅读时长估算纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class TimereadHostTest {

    private fun estimate(rules: List<ReadRule>, speed: Int = 120): TimereadHost {
        val h = TimereadHost()
        h.dispatch(ReadEvent.Estimate(rules, speed, 1000L))
        return h
    }

    @Test
    fun `plain chapter minutes divide to seconds`() {
        val h = estimate(listOf(ReadRule(0, 300)))
        val entry = h.state.entries.first()
        // 300 字 / 120 字每分：2 分钟余 60 字 → 2×60 + 60×60/120 = 150 秒。
        assertEquals(150, entry.seconds)
        assertEquals(120, entry.speedWordsPerMin)
        assertEquals(ReadStage.Ready, h.stage)
        assertEquals(150, h.state.totalSeconds)
    }

    @Test
    fun `remainder words round into leftover seconds`() {
        val h = estimate(listOf(ReadRule(0, 301)), speed = 60)
        val entry = h.state.entries.first()
        assertEquals(301, entry.seconds)
    }

    @Test
    fun `zero word chapter reads zero seconds`() {
        val h = estimate(listOf(ReadRule(0, 0)))
        val entry = h.state.entries.first()
        assertEquals(0, entry.seconds)
        assertEquals(ReadStage.Ready, h.stage)
    }

    @Test
    fun `empty rule list lands empty`() {
        val h = estimate(emptyList())
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalSeconds)
    }

    @Test
    fun `negative word count enters failed`() {
        val h = estimate(listOf(ReadRule(0, -10)))
        assertEquals(ReadStage.Failed, h.stage)
        assertEquals(ReadMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero speed enters failed`() {
        val h = estimate(listOf(ReadRule(0, 300)), speed = 0)
        assertEquals(ReadStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `very low speed degrades with coarse estimate`() {
        val h = estimate(listOf(ReadRule(0, 90)), speed = 29)
        assertEquals(ReadStage.Degraded, h.stage)
        assertEquals(ReadMark.COARSE, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `band slow under slow band max`() {
        val h = estimate(listOf(ReadRule(0, 90)), speed = 50)
        assertEquals(SpeedBand.SLOW, h.state.entries.first().band)
    }

    @Test
    fun `band steady between thresholds`() {
        val h = estimate(listOf(ReadRule(0, 90)), speed = 150)
        assertEquals(SpeedBand.STEADY, h.state.entries.first().band)
    }

    @Test
    fun `band swift above steady band max`() {
        val h = estimate(listOf(ReadRule(0, 90)), speed = 300)
        assertEquals(SpeedBand.SWIFT, h.state.entries.first().band)
    }

    @Test
    fun `total seconds sums every entry`() {
        val h = estimate(listOf(ReadRule(0, 300), ReadRule(1, 300)))
        // 两章各 150 秒，合计 300。
        assertEquals(300, h.state.totalSeconds)
        assertEquals(2, h.state.entries.size)
    }

    @Test
    fun `coarse count accumulates chapter size`() {
        val h = estimate(listOf(ReadRule(0, 90), ReadRule(1, 90)), speed = 20)
        assertEquals(2, h.stats.coarseCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = estimate(listOf(ReadRule(0, 300)))
        h.dispatch(ReadEvent.Reset)
        assertEquals(ReadStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.totalSeconds)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = TimereadHost()
        assertEquals(ReadStage.Empty, h.stage)
        assertEquals(0, h.state.speedWordsPerMin)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = estimate(listOf(ReadRule(0, 300)))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["estimatedCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    // 主路径：速度恰为下限 1 等号，合法不判失败，产出章节结论。
    @Test
    fun `speed equal min accepted lower bound`() {
        val h = estimate(listOf(ReadRule(0, 60)), speed = MIN_SPEED)
        assertTrue(h.stage != ReadStage.Failed)
        assertEquals(1, h.state.entries.size)
    }

    // 边界：速度恰在稳读上界 249 等号，归稳读档，不归快读。
    @Test
    fun `band steady at steady band max equal`() {
        val h = estimate(listOf(ReadRule(0, 90)), speed = STEADY_BAND_MAX)
        assertEquals(SpeedBand.STEADY, h.state.entries.first().band)
    }
}
