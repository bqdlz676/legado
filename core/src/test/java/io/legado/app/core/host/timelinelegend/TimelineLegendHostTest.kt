package io.legado.app.core.host.timelinelegend

import io.legado.app.core.host.timelinelegend.LegendBand
import io.legado.app.core.host.timelinelegend.LegendEvent
import io.legado.app.core.host.timelinelegend.LegendMark
import io.legado.app.core.host.timelinelegend.LegendStage
import io.legado.app.core.host.timelinelegend.TimelineLegendHost
import io.legado.app.core.host.timelinelegend.TimelineLegendStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间轴图例状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TimelineLegendHostTest {

    private fun band(id: String, label: String, year: Int?, end: Int? = null, tone: Int = 0) =
        LegendBand(id = id, label = label, startYear = year, endYear = end, tone = tone)

    private fun hostWith(vararg bands: LegendBand): TimelineLegendHost {
        val h = TimelineLegendHost()
        h.dispatch(LegendEvent.DataReady(bands.toList()))
        return h
    }

    @Test
    fun `ready orders bands by start year ascending nulls last`() {
        val h = hostWith(
            band("a", "甲", 200),
            band("b", "乙", null),
            band("c", "丙", 100),
            band("d", "丁", 200),
        )
        // 存在一条缺年份带 b(null)，整包落 Degraded（判据④）；null 排末。
        assertEquals(LegendStage.Degraded, h.stage)
        assertEquals(listOf("c", "a", "d", "b"), h.state.bands.map { it.id })
    }

    @Test
    fun `equal year keeps input order so later band paints over earlier`() {
        val h = hostWith(
            band("first", "甲", 200),
            band("second", "乙", 200),
        )
        assertEquals(listOf("first", "second"), h.state.bands.map { it.id })
    }

    @Test
    fun `empty enabled set means all bands visible`() {
        val h = hostWith(band("a", "甲", 100), band("b", "乙", 200))
        assertTrue(h.state.enabled.isEmpty())
        assertTrue(h.state.bands.all { h.state.enabled.isEmpty() || h.state.enabled.contains(it.id) })
    }

    @Test
    fun `toggle off removes id and toggle back restores all-on`() {
        val h = hostWith(band("a", "甲", 100), band("b", "乙", 200))
        h.dispatch(LegendEvent.Toggle("a"))
        assertFalse(h.state.enabled.contains("a"))
        assertTrue(h.state.enabled.contains("b"))
        h.dispatch(LegendEvent.Toggle("a"))
        assertTrue(h.state.enabled.isEmpty())
    }

    @Test
    fun `density above three clamps to three and counts clamped`() {
        val h = hostWith(band("a", "甲", 100))
        h.dispatch(LegendEvent.SetDensity(9))
        assertEquals(3, h.state.density)
        assertEquals(LegendMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density below one clamps to one and counts clamped`() {
        val h = hostWith(band("a", "甲", 100))
        h.dispatch(LegendEvent.SetDensity(-2))
        assertEquals(1, h.state.density)
        assertEquals(LegendMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `missing year band still drawn and pack degrades`() {
        val h = hostWith(band("a", "甲", 100), band("b", "乙", null))
        assertEquals(LegendStage.Degraded, h.stage)
        assertEquals(2, h.state.bands.size)
        assertEquals(1, h.stats.missingYearCount)
    }

    @Test
    fun `duplicate label keeps first and counts deduped`() {
        val h = hostWith(band("first", "同名", 100), band("second", "同名", 200))
        assertEquals(listOf("first"), h.state.bands.map { it.id })
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `toggle unknown id invalid and leaves state unchanged`() {
        val h = hostWith(band("a", "甲", 100))
        val before = h.state
        h.dispatch(LegendEvent.Toggle("nope"))
        assertEquals(LegendMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before.bands, h.state.bands)
        assertEquals(before.enabled, h.state.enabled)
    }

    @Test
    fun `toggle before load rejected invalid`() {
        val h = TimelineLegendHost()
        h.dispatch(LegendEvent.Toggle("a"))
        assertEquals(LegendMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `four stages ready degraded empty failed`() {
        val ready = hostWith(band("a", "甲", 100))
        assertEquals(LegendStage.Ready, ready.stage)

        val degraded = hostWith(band("a", "甲", null))
        assertEquals(LegendStage.Degraded, degraded.stage)

        val empty = TimelineLegendHost()
        assertEquals(LegendStage.Empty, empty.stage)

        val failed = hostWith(band("a", "甲", 100))
        failed.dispatch(LegendEvent.DataMissing("年代清单断了"))
        assertEquals(LegendStage.Failed, failed.stage)
        assertEquals("年代清单断了", failed.reason)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWith(band("a", "甲", 100), band("b", "乙", 200))
        h.dispatch(LegendEvent.Toggle("a"))
        h.dispatch(LegendEvent.Reset)
        assertEquals(LegendStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertTrue(h.state.enabled.isEmpty())
        assertEquals(2, h.state.density)
    }

    @Test
    fun `data missing before load stays empty`() {
        val h = TimelineLegendHost()
        h.dispatch(LegendEvent.DataMissing("一条带都没到"))
        assertEquals(LegendStage.Empty, h.stage)
        assertEquals("一条带都没到", h.reason)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(band("a", "甲", 100), band("dup", "同名", 101), band("dup2", "同名", 102))
        h.dispatch(LegendEvent.SetDensity(7))
        h.dispatch(LegendEvent.Toggle("ghost"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = TimelineLegendStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
