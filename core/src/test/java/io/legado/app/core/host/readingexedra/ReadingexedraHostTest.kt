package io.legado.app.core.host.readingexedra

import io.legado.app.core.host.readingexedra.ReadingexedraEvent
import io.legado.app.core.host.readingexedra.ReadingexedraHost
import io.legado.app.core.host.readingexedra.ReadingexedraMark
import io.legado.app.core.host.readingexedra.ReadingexedraStage
import io.legado.app.core.host.readingexedra.ReadingexedraStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读半圆座谈室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingexedraHostTest {

    @Test
    fun `fresh host starts empty with zero privacy and no crosstalk`() {
        val h = ReadingexedraHost()
        assertEquals(ReadingexedraStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertFalse(h.state.crosstalk)
    }

    @Test
    fun `set seats seeds condition and leaves host non empty`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        assertTrue(h.stage != ReadingexedraStage.Empty)
        assertEquals(12, h.state.spec.seatCount)
    }

    @Test
    fun `full seats and full depth reach full privacy without crosstalk`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(24))
        h.dispatch(ReadingexedraEvent.SetDepth(3000))
        // 24/24×0.4 + 3000/3000×0.6 = 0.4 + 0.6 = 1.0，进深 3000 不串音。
        assertEquals(1f, h.state.privacy, 1e-4f)
        assertFalse(h.state.crosstalk)
        assertEquals(ReadingexedraStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `minimum seats and minimum depth yield low privacy and crosstalk`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(2))
        h.dispatch(ReadingexedraEvent.SetDepth(300))
        // 2/24×0.4 + 300/3000×0.6 ≈ 0.0333 + 0.06 = 0.0933，进深 300 < 500 判串音。
        assertEquals(0.0933f, h.state.privacy, 1e-3f)
        assertTrue(h.state.crosstalk)
        assertEquals(1, h.stats.crosstalkCount)
        assertEquals(ReadingexedraStage.Degraded, h.stage)
    }

    @Test
    fun `privacy blends seat and depth parts`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        // 12/24×0.4 + 1500/3000×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.privacy, 1e-4f)
        assertFalse(h.state.crosstalk)
    }

    @Test
    fun `depth exactly five hundred does not crosstalk`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(500))
        // 严格小于 500 才串音：500 < 500 不成立。
        assertFalse(h.state.crosstalk)
        assertEquals(0, h.stats.crosstalkCount)
    }

    @Test
    fun `depth below five hundred is flagged crosstalk`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(499))
        assertTrue(h.state.crosstalk)
        assertEquals(1, h.stats.crosstalkCount)
        assertEquals(ReadingexedraMark.CROSSTALK, h.lastMark)
        assertEquals(ReadingexedraStage.Degraded, h.stage)
    }

    @Test
    fun `seats below two clamps to two and counts clamped`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(0))
        assertEquals(2, h.state.spec.seatCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingexedraMark.CLAMPED, h.lastMark)
        assertEquals(ReadingexedraStage.Degraded, h.stage)
    }

    @Test
    fun `seats above twenty-four clamp to twenty-four`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(30))
        assertEquals(24, h.state.spec.seatCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below three hundred clamps to three hundred`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(100))
        assertEquals(300, h.state.spec.alcoveDepthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above three thousand clamps to three thousand`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(5000))
        assertEquals(3000, h.state.spec.alcoveDepthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same seats and depth is idempotent`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingexedraMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.privacy, 1e-4f)
    }

    @Test
    fun `depth before seats is rejected and stays empty`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        assertEquals(ReadingexedraStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingexedraMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(24))
        h.dispatch(ReadingexedraEvent.SetDepth(3000))
        h.dispatch(ReadingexedraEvent.Reset)
        assertEquals(ReadingexedraStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(30))
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        assertEquals(ReadingexedraStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(30))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingexedraStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设座位 + 设进深两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(12))
        h.dispatch(ReadingexedraEvent.SetDepth(1500))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设座位 24、进深未设取下限 300，私密度 = 24/24×0.4 + 300/3000×0.6 = 0.46。
    @Test
    fun `seats only blends minimum depth part`() {
        val h = ReadingexedraHost()
        h.dispatch(ReadingexedraEvent.SetSeats(24))
        assertEquals(0.46f, h.state.privacy, 1e-4f)
    }
}
