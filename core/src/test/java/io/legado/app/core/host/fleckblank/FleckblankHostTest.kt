package io.legado.app.core.host.fleckblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态文案单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三类空态各配固定文案键与补救建议；连续空态达三次判 Degraded。
 */
class FleckblankHostTest {

    private fun host() = FleckblankHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals("", h.state.kind)
        assertEquals(0, h.state.sample)
        assertEquals("", h.state.copyKey)
        assertEquals(FleckblankStage.Empty, h.stage)
        assertEquals(FleckblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `total zero face carries kind key and suggestion`() {
        val h = host()
        h.totalZero(total = 0, nowMs = 0L)
        assertEquals("total_zero", h.state.kind)
        assertEquals("fleckblank.total_zero", h.state.copyKey)
        assertEquals("请先撒下第一片金屑", h.state.suggestion)
        assertEquals(0, h.state.sample)
    }

    @Test
    fun `area illegal face carries kind and key`() {
        val h = host()
        h.areaIllegal(area = -5, nowMs = 0L)
        assertEquals("area_illegal", h.state.kind)
        assertEquals("fleckblank.area_illegal", h.state.copyKey)
        assertEquals("请重新量取纸面面积", h.state.suggestion)
        assertEquals(-5, h.state.sample)
    }

    @Test
    fun `diameter zero face carries kind and key`() {
        val h = host()
        h.diameterZero(diameter = 0, nowMs = 0L)
        assertEquals("diameter_zero", h.state.kind)
        assertEquals("fleckblank.diameter_zero", h.state.copyKey)
        assertEquals("请设定金片直径", h.state.suggestion)
    }

    @Test
    fun `total negative fails invalid`() {
        val h = host()
        h.totalZero(total = -2, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FleckblankMark.INVALID, h.lastMark)
        assertEquals(FleckblankStage.Failed, h.stage)
    }

    @Test
    fun `area positive rejected fails invalid`() {
        val h = host()
        h.areaIllegal(area = 12, nowMs = 0L)
        assertEquals("area-not-illegal", h.lastHint)
        assertEquals(FleckblankMark.INVALID, h.lastMark)
        assertEquals(FleckblankStage.Failed, h.stage)
    }

    @Test
    fun `diameter positive rejected fails invalid`() {
        val h = host()
        h.diameterZero(diameter = 7, nowMs = 0L)
        assertEquals("diameter-not-zero", h.lastHint)
        assertEquals(FleckblankStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.totalZero(total = 0, nowMs = -1L)
        assertEquals("negative-time", h.lastHint)
        assertEquals(FleckblankMark.INVALID, h.lastMark)
        assertEquals(FleckblankStage.Failed, h.stage)
    }

    @Test
    fun `blank event lands empty stage`() {
        val h = host()
        h.dispatch(FleckblankEvent.AreaIllegal(area = 0, nowMs = 0L))
        assertEquals(FleckblankStage.Empty, h.stage)
        assertEquals(FleckblankMark.EMPTY, h.lastMark)
    }

    @Test
    fun `repeated blanks degrade at three`() {
        val h = host()
        h.totalZero(total = 0, nowMs = 0L)
        h.areaIllegal(area = -1, nowMs = 0L)
        h.diameterZero(diameter = 0, nowMs = 0L)
        assertEquals(FleckblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `copy key keeps fleckblank prefix`() {
        val h = host()
        h.totalZero(total = 0, nowMs = 0L)
        assertTrue(h.state.copyKey.startsWith("fleckblank."))
    }

    @Test
    fun `sample value carried through area illegal`() {
        val h = host()
        h.areaIllegal(area = -9, nowMs = 0L)
        assertEquals(-9, h.state.sample)
    }

    @Test
    fun `reset clears blank count`() {
        val h = host()
        h.totalZero(total = 0, nowMs = 0L)
        h.totalZero(total = 0, nowMs = 0L)
        h.dispatch(FleckblankEvent.Reset)
        h.totalZero(total = 0, nowMs = 0L)
        assertEquals(FleckblankStage.Empty, h.stage)
        assertEquals(1, h.stats.placeholderCount)
    }

    @Test
    fun `stats snapshot placeholder counts blanks`() {
        val h = host()
        h.totalZero(total = 0, nowMs = 0L)
        h.diameterZero(diameter = 0, nowMs = 0L)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["placeholderCount"])
        assertEquals(0, snap["finishedCount"])
    }

    @Test
    fun `area zero treated illegal`() {
        val h = host()
        h.areaIllegal(area = 0, nowMs = 0L)
        assertEquals("area_illegal", h.state.kind)
        assertEquals(FleckblankMark.EMPTY, h.lastMark)
    }

    @Test
    fun `diameter negative fails invalid`() {
        val h = host()
        h.diameterZero(diameter = -4, nowMs = 0L)
        assertEquals("diameter-negative", h.lastHint)
        assertEquals(FleckblankStage.Failed, h.stage)
    }
}
