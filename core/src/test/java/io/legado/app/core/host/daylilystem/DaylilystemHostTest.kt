package io.legado.app.core.host.daylilystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 萱草纹茎段转折纯 JVM 单测：正例（弯度合度）/ 边界（弯量恰为上限、偏移恰为上限、单段零弯）/
 * 非法（段数为负、段长为负、弯度为负、段数为零）三类齐，断言均为具体值。
 */
class DaylilystemHostTest {

    private fun host() = DaylilystemHost()

    private fun inspect(h: DaylilystemHost, segments: Int, length: Int, bends: List<Int>, nowMs: Long = 0L) {
        h.dispatch(StemEvent.Inspect(segmentCount = segments, segmentLength = length, bends = bends, nowMs = nowMs))
    }

    @Test
    fun `ready four segments light bends`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3, 3, 3))
        assertEquals(12L, h.state.totalBend)
        assertEquals(3, h.state.perSegmentOffset)
        assertEquals(12, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
        assertEquals(StemMark.READY, h.lastMark)
    }

    @Test
    fun `bend at upper bound stays ready`() {
        val h = host()
        inspect(h, 4, 30, listOf(6, 6, 6, 6))
        assertEquals(24L, h.state.totalBend)
        assertEquals(6, h.state.perSegmentOffset)
        assertEquals(24, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `out of frame by total bend`() {
        val h = host()
        inspect(h, 4, 30, listOf(7, 6, 6, 6))
        assertEquals(25L, h.state.totalBend)
        assertEquals(7, h.state.perSegmentOffset)
        assertEquals(25, h.state.maxOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StemStage.Degraded, h.stage)
        assertEquals(StemMark.OUT_OF_FRAME, h.lastMark)
        assertEquals("daylilystem-out-of-frame", h.lastHint)
        assertEquals(1, h.stats.outFrameCount)
    }

    @Test
    fun `out of frame by lateral offset`() {
        val h = host()
        inspect(h, 2, 180, listOf(12, 12))
        assertEquals(24L, h.state.totalBend)
        assertEquals(72, h.state.perSegmentOffset)
        assertEquals(144, h.state.maxOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StemStage.Degraded, h.stage)
    }

    @Test
    fun `offset at upper bound stays ready`() {
        val h = host()
        inspect(h, 2, 150, listOf(12, 12))
        assertEquals(24L, h.state.totalBend)
        assertEquals(60, h.state.perSegmentOffset)
        assertEquals(120, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `single segment zero bend ready`() {
        val h = host()
        inspect(h, 1, 30, listOf(0))
        assertEquals(0L, h.state.totalBend)
        assertEquals(0, h.state.perSegmentOffset)
        assertEquals(0, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `empty when segment count zero`() {
        val h = host()
        inspect(h, 0, 30, emptyList())
        assertEquals(StemMark.NO_SEGMENT, h.lastMark)
        assertEquals("daylilystem-no-segment", h.lastHint)
        assertEquals(StemStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `failed when segment count negative`() {
        val h = host()
        inspect(h, -1, 30, emptyList())
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals("daylilystem-invalid-input", h.lastHint)
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when segment length negative`() {
        val h = host()
        inspect(h, 2, -5, listOf(1, 1))
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when any bend negative`() {
        val h = host()
        inspect(h, 2, 30, listOf(-1, 2))
        assertEquals(StemMark.INVALID, h.lastMark)
        assertEquals(StemStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `three segments heavy bends out`() {
        val h = host()
        inspect(h, 3, 60, listOf(10, 10, 10))
        assertEquals(30L, h.state.totalBend)
        assertEquals(20, h.state.perSegmentOffset)
        assertEquals(60, h.state.maxOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StemStage.Degraded, h.stage)
    }

    @Test
    fun `bends shorter than segments ready`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3))
        assertEquals(6L, h.state.totalBend)
        assertEquals(3, h.state.perSegmentOffset)
        assertEquals(6, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `cumulative offsets per segment`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3, 3, 3))
        // 每段偏移 = 段长×弯度/30 = 30×3/30=3，累计轨迹 0,3,6,9,12（DaylilystemHost:99-105）
        assertEquals(0, h.offsetAt(0))
        assertEquals(3, h.offsetAt(1))
        assertEquals(6, h.offsetAt(2))
        assertEquals(9, h.offsetAt(3))
    }

    @Test
    fun `three segments gentle bends ready`() {
        val h = host()
        inspect(h, 3, 30, listOf(2, 2, 2))
        assertEquals(6L, h.state.totalBend)
        assertEquals(2, h.state.perSegmentOffset)
        assertEquals(6, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Ready, h.stage)
    }

    @Test
    fun `five segments over bend cap out`() {
        val h = host()
        inspect(h, 5, 30, listOf(5, 5, 5, 5, 5))
        assertEquals(25L, h.state.totalBend)
        assertEquals(5, h.state.perSegmentOffset)
        assertEquals(25, h.state.maxOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StemStage.Degraded, h.stage)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3, 3, 3))
        h.dispatch(StemEvent.Reset)
        assertEquals(0L, h.state.totalBend)
        assertEquals(0, h.state.maxOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StemStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3, 3, 3))
        h.dispatch(StemEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(StemMark.READY, h.lastMark)
    }

    // 对账 · 负下标取起点、越界取末段；就绪计数进快照键。
    @Test
    fun `offset clamps negative and beyond end`() {
        val h = host()
        inspect(h, 4, 30, listOf(3, 3, 3, 3))
        assertEquals(0, h.offsetAt(-1))
        assertEquals(12, h.offsetAt(99))
        assertEquals(1, h.stats.snapshot()["readyCount"])
        assertEquals(1, h.stats.snapshot()["eventTotal"])
    }
}
