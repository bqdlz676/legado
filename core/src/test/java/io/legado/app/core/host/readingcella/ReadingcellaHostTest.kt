package io.legado.app.core.host.readingcella

import io.legado.app.core.host.readingcella.ReadingcellaEvent
import io.legado.app.core.host.readingcella.ReadingcellaHost
import io.legado.app.core.host.readingcella.ReadingcellaMark
import io.legado.app.core.host.readingcella.ReadingcellaStage
import io.legado.app.core.host.readingcella.ReadingcellaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读内室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcellaHostTest {

    @Test
    fun `fresh host starts empty with zero seclusion and no echo`() {
        val h = ReadingcellaHost()
        assertEquals(ReadingcellaStage.Empty, h.stage)
        assertEquals(0f, h.state.seclusion, 1e-4f)
        assertFalse(h.state.echoing)
    }

    @Test
    fun `set wall seeds condition and leaves host non empty`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        assertTrue(h.stage != ReadingcellaStage.Empty)
        assertEquals(1000, h.state.spec.wallThicknessMm)
    }

    @Test
    fun `high wall and four niches land ready without echo`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(2000))
        h.dispatch(ReadingcellaEvent.SetNiches(4))
        // 2000/2000×0.6 + 4/6×0.4 = 0.6 + 0.2667 = 0.8667；神龛 4 不大于 4，不回音。
        assertEquals(0.8667f, h.state.seclusion, 1e-4f)
        assertFalse(h.state.echoing)
        assertEquals(ReadingcellaStage.Ready, h.stage)
    }

    @Test
    fun `seclusion blends wall and niche parts`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        // 1000/2000×0.6 + 3/6×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.seclusion, 1e-4f)
    }

    @Test
    fun `wall below two hundred clamps to two hundred and counts clamped`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(100))
        assertEquals(200, h.state.spec.wallThicknessMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcellaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcellaStage.Degraded, h.stage)
    }

    @Test
    fun `wall above two thousand clamps to two thousand`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(3000))
        assertEquals(2000, h.state.spec.wallThicknessMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `niches below zero clamps to zero`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(-1))
        assertEquals(0, h.state.spec.nicheCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcellaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `niches above six clamps to six`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(9))
        assertEquals(6, h.state.spec.nicheCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `five niches are flagged echoing`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(5))
        // 神龛 5 > 4，判回音。
        assertTrue(h.state.echoing)
        assertEquals(1, h.stats.echoingCount)
        assertEquals(ReadingcellaMark.ECHOING, h.lastMark)
        assertEquals(ReadingcellaStage.Degraded, h.stage)
    }

    @Test
    fun `four niches do not echo`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(4))
        // 神龛 4 不满足严格大于 4，不判回音。
        assertFalse(h.state.echoing)
        assertEquals(0, h.stats.echoingCount)
    }

    @Test
    fun `six niches still echo`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(6))
        assertTrue(h.state.echoing)
        assertEquals(1, h.stats.echoingCount)
    }

    @Test
    fun `zero niches do not echo`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(0))
        assertFalse(h.state.echoing)
        assertEquals(0, h.stats.echoingCount)
    }

    @Test
    fun `repeating same wall and niches is idempotent`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcellaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.seclusion, 1e-4f)
    }

    @Test
    fun `niches before wall is rejected and stays empty`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        assertEquals(ReadingcellaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcellaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        h.dispatch(ReadingcellaEvent.Reset)
        assertEquals(ReadingcellaStage.Empty, h.stage)
        assertEquals(0f, h.state.seclusion, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(3000))
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        assertEquals(ReadingcellaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(3000))
        h.dispatch(ReadingcellaEvent.SetNiches(5))
        h.dispatch(ReadingcellaEvent.SetNiches(5))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["echoingCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcellaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        h.dispatch(ReadingcellaEvent.SetNiches(3))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `echoing clears when niches drop`() {
        val h = ReadingcellaHost()
        h.dispatch(ReadingcellaEvent.SetWall(1000))
        h.dispatch(ReadingcellaEvent.SetNiches(5))
        assertTrue(h.state.echoing)
        h.dispatch(ReadingcellaEvent.SetNiches(4))
        assertFalse(h.state.echoing)
        assertEquals(1, h.stats.echoingCount)
        assertEquals(ReadingcellaStage.Degraded, h.stage)
    }
}
