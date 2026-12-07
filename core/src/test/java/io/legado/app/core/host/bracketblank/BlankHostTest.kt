package io.legado.app.core.host.bracketblank

import io.legado.app.core.host.bracketblank.BlankEvent
import io.legado.app.core.host.bracketblank.BlankHost
import io.legado.app.core.host.bracketblank.BlankKind
import io.legado.app.core.host.bracketblank.BlankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态分流单测：正例（三种已知空态出文案键与建议）/ 边界（空明细、附明细降级、复位）/
 * 非法（未识别分类落 Failed）三类齐，断言均为具体值。
 */
class BlankHostTest {

    private fun host() = BlankHost()

    @Test
    fun `zero thickness yields dedicated text key and empty stage`() {
        val h = host()
        h.dispatch(BlankEvent.ThicknessZero(1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("bracket.blank.thickness_zero", h.state.textKey)
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `illegal negative gap yields dedicated text key`() {
        val h = host()
        h.dispatch(BlankEvent.GapIllegal(-5, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("bracket.blank.gap_illegal", h.state.textKey)
        assertEquals("-5", h.state.detail)
    }

    @Test
    fun `zero gap yields illegal key carrying zero detail`() {
        val h = host()
        h.dispatch(BlankEvent.GapIllegal(0, 1000L))
        assertEquals("bracket.blank.gap_illegal", h.state.textKey)
        assertEquals("0", h.state.detail)
    }

    @Test
    fun `zero height yields dedicated text key and empty stage`() {
        val h = host()
        h.dispatch(BlankEvent.HeightZero(1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("bracket.blank.height_zero", h.state.textKey)
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `unknown kind resolve enters failed state`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.UNKNOWN, "unrecognized", 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("bracket.blank.unknown", h.state.textKey)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `known kind with blank detail stays empty`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.THICKNESS_ZERO, "", 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("bracket.blank.thickness_zero", h.state.textKey)
    }

    @Test
    fun `known kind with detail degrades stage`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.GAP_ILLEGAL, "extra context", 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals("bracket.blank.gap_illegal", h.state.textKey)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `thickness zero suggestion describes recovery action`() {
        val h = host()
        h.dispatch(BlankEvent.ThicknessZero(1000L))
        assertTrue(h.state.suggestion.contains("厚度"))
    }

    @Test
    fun `stats count thickness zero event`() {
        val h = host()
        h.dispatch(BlankEvent.ThicknessZero(1000L))
        assertEquals(1, h.stats.thicknessZeroCount)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `stats count gap illegal event`() {
        val h = host()
        h.dispatch(BlankEvent.GapIllegal(-1, 1000L))
        assertEquals(1, h.stats.gapIllegalCount)
    }

    @Test
    fun `stats count height zero event`() {
        val h = host()
        h.dispatch(BlankEvent.HeightZero(1000L))
        assertEquals(1, h.stats.heightZeroCount)
    }

    @Test
    fun `text key stable across repeated thickness zero events`() {
        val h = host()
        h.dispatch(BlankEvent.ThicknessZero(1000L))
        val first = h.state.textKey
        h.dispatch(BlankEvent.ThicknessZero(2000L))
        assertEquals(first, h.state.textKey)
        assertEquals(2, h.stats.thicknessZeroCount)
    }

    @Test
    fun `snapshot map carries accumulated counters`() {
        val h = host()
        h.dispatch(BlankEvent.ThicknessZero(1000L))
        h.dispatch(BlankEvent.GapIllegal(0, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["thicknessZeroCount"])
        assertEquals(1, snap["gapIllegalCount"])
    }

    @Test
    fun `last text key matches latest blank event`() {
        val h = host()
        h.dispatch(BlankEvent.GapIllegal(0, 1000L))
        h.dispatch(BlankEvent.HeightZero(2000L))
        assertEquals("bracket.blank.height_zero", h.stats.lastTextKey)
    }

    @Test
    fun `reset returns ready sentinel with empty key`() {
        val h = host()
        h.dispatch(BlankEvent.GapIllegal(0, 1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals("", h.state.detail)
    }

    @Test
    fun `generic resolve of gap illegal keeps illegal key`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.GAP_ILLEGAL, "999", 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals("bracket.blank.gap_illegal", h.state.textKey)
        assertEquals("999", h.state.detail)
    }
}
