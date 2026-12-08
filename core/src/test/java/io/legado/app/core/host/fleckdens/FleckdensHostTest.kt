package io.legado.app.core.host.fleckdens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 金屑密度单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 每平方厘片数 = 10000 / 直径平方；总片数 = 每厘片数 × 面积；过密 = 总片数 > 面积 / 直径 / 4。
 */
class FleckdensHostTest {

    private fun host() = FleckdensHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.area)
        assertEquals(0, h.state.diameter)
        assertEquals(0, h.state.flakesPerSqCm)
        assertEquals(0, h.state.totalFlakes)
        assertEquals(FleckdensStage.Empty, h.stage)
        assertEquals(FleckdensMark.PLAIN, h.lastMark)
    }

    @Test
    fun `per sq cm matches footprint division`() {
        val h = host()
        h.density(area = 50, diameter = 10, nowMs = 0L)
        assertEquals(100, h.state.flakesPerSqCm)
    }

    @Test
    fun `total flakes equals per sq cm times area`() {
        val h = host()
        h.density(area = 50, diameter = 10, nowMs = 0L)
        assertEquals(100 * 50, h.state.totalFlakes)
    }

    @Test
    fun `over dense flag follows threshold rule`() {
        val h = host()
        h.density(area = 100, diameter = 1, nowMs = 0L)
        val threshold = (100 / 1) / 4
        assertTrue(h.state.totalFlakes > threshold)
        assertTrue(h.state.overDense)
    }

    @Test
    fun `area zero lands empty stage`() {
        val h = host()
        h.density(area = 0, diameter = 10, nowMs = 0L)
        assertEquals(0, h.state.totalFlakes)
        assertEquals(FleckdensStage.Empty, h.stage)
        assertEquals("area-zero", h.lastHint)
        assertEquals(1, h.stats.placeholderCount)
    }

    @Test
    fun `diameter zero lands empty stage`() {
        val h = host()
        h.density(area = 50, diameter = 0, nowMs = 0L)
        assertEquals(0, h.state.flakesPerSqCm)
        assertEquals(FleckdensStage.Empty, h.stage)
        assertEquals("diameter-zero", h.lastHint)
    }

    @Test
    fun `area negative fails invalid`() {
        val h = host()
        h.density(area = -3, diameter = 10, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FleckdensMark.INVALID, h.lastMark)
        assertEquals(FleckdensStage.Failed, h.stage)
    }

    @Test
    fun `diameter negative fails invalid`() {
        val h = host()
        h.density(area = 50, diameter = -2, nowMs = 0L)
        assertEquals("diameter-negative", h.lastHint)
        assertEquals(FleckdensStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.density(area = 50, diameter = 10, nowMs = -1L)
        assertEquals("negative-time", h.lastHint)
        assertEquals(FleckdensMark.INVALID, h.lastMark)
        assertEquals(FleckdensStage.Failed, h.stage)
    }

    @Test
    fun `threshold equals area divided by diameter divided by four`() {
        val h = host()
        assertEquals(2, h.densityThreshold(area = 40, diameter = 5))
        assertEquals(0, h.densityThreshold(area = 3, diameter = 5))
    }

    @Test
    fun `over dense face carries dense copy key`() {
        val h = host()
        h.density(area = 100, diameter = 1, nowMs = 0L)
        assertEquals("fleckdens.overdense", h.state.copyKey)
        assertEquals(FleckdensMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `large area multiplication stays within int`() {
        val h = host()
        h.density(area = 100000, diameter = 10, nowMs = 0L)
        assertEquals(100, h.state.flakesPerSqCm)
        assertEquals(10_000_000, h.state.totalFlakes)
        assertTrue(h.state.totalFlakes in 0..Int.MAX_VALUE)
    }

    @Test
    fun `diameter one edge density`() {
        val h = host()
        h.density(area = 4, diameter = 1, nowMs = 0L)
        assertEquals(10000, h.state.flakesPerSqCm)
        assertEquals(40000, h.state.totalFlakes)
        assertTrue(h.state.overDense)
    }

    @Test
    fun `reset clears measurement`() {
        val h = host()
        h.density(area = 50, diameter = 10, nowMs = 0L)
        h.dispatch(FleckdensEvent.Reset)
        assertEquals(0, h.state.totalFlakes)
        assertEquals(FleckdensStage.Empty, h.stage)
        assertEquals(FleckdensMark.PLAIN, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.density(area = 100, diameter = 1, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；本用例直接调 density 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["rejectedCount"])
    }

    @Test
    fun `sparse giant diameter yields zero flakes`() {
        val h = host()
        h.density(area = 10, diameter = 100000, nowMs = 0L)
        assertEquals(0, h.state.totalFlakes)
        assertFalse(h.state.overDense)
        assertEquals("fleckdens.sparse", h.state.copyKey)
    }

    @Test
    fun `综合批次分项计数快照键与提示带取值`() {
        val h = host()
        h.density(area = 100, diameter = 1, nowMs = 0L)
        h.density(area = 10, diameter = 100000, nowMs = 0L)
        h.density(area = 0, diameter = 10, nowMs = 0L)
        h.density(area = -3, diameter = 10, nowMs = 0L)
        val s = h.stats
        // 直接调 density 未走 dispatch，eventTotal=0；其余分桶计数在量取方法内累计
        assertEquals(0, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.placeholderCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("finishedCount"))
        assertTrue(snap.containsKey("placeholderCount"))
        val sparse = host().density(area = 10, diameter = 100000, nowMs = 0L)
        assertTrue(sparse.prompt.contains("10"))
    }

    @Test
    fun `复位不清零累计统计失败后面孔保留前态`() {
        val h = host()
        h.density(area = 10, diameter = 100000, nowMs = 0L)
        h.dispatch(FleckdensEvent.Reset)
        h.density(area = 10, diameter = 100000, nowMs = 0L)
        assertEquals(2, h.stats.finishedCount)

        val h2 = host()
        h2.density(area = 10, diameter = 100000, nowMs = 0L)
        h2.density(area = -3, diameter = 10, nowMs = 0L)
        assertEquals("fleckdens.sparse", h2.state.copyKey)
        assertEquals(1, h2.stats.invalidCount)
    }
}
