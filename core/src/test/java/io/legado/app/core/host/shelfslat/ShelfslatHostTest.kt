package io.legado.app.core.host.shelfslat

import io.legado.app.core.host.shelfslat.ShelfslatEvent
import io.legado.app.core.host.shelfslat.ShelfslatMark
import io.legado.app.core.host.shelfslat.ShelfslatStage
import io.legado.app.core.host.shelfslat.ShelfslatHost
import io.legado.app.core.host.shelfslat.ShelfslatStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架条栅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfslatHostTest {

    @Test
    fun `fresh host starts empty with zero dim and no specs`() {
        val h = ShelfslatHost()
        assertEquals(ShelfslatStage.Empty, h.stage)
        assertEquals(0f, h.state.dim, 1e-4f)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `positive count lands ready with one spec per book`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(5))
        assertEquals(ShelfslatStage.Ready, h.stage)
        assertEquals(5, h.state.specs.size)
        assertEquals(0, h.state.specs[0].index)
        assertEquals(4, h.state.specs[4].index)
    }

    @Test
    fun `zero or negative count is rejected and stays empty`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(0))
        assertEquals(ShelfslatStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfslatMark.REJECTED, h.lastMark)
        h.dispatch(ShelfslatEvent.DataReady(-3))
        assertEquals(2, h.stats.rejectedCount)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `spacing below eight clamps to eight and counts clamped`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(5))
        h.dispatch(ShelfslatEvent.SetSpacing(2f))
        // clamp 到下限 8 后再乘密度因子 (1-5/60)=55/60：8×55/60≈7.3333。
        assertEquals(8f * (55f / 60f), h.state.specs[0].spacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfslatStage.Degraded, h.stage)
    }

    @Test
    fun `spacing above forty eight clamps to forty eight`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(5))
        h.dispatch(ShelfslatEvent.SetSpacing(90f))
        // clamp 到上限 48 后再乘密度因子 55/60：48×55/60=44。
        assertEquals(48f * (55f / 60f), h.state.specs[0].spacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `denser shelf yields tighter spacing per criterion three`() {
        val sparse = ShelfslatHost()
        sparse.dispatch(ShelfslatEvent.DataReady(1))
        val dense = ShelfslatHost()
        dense.dispatch(ShelfslatEvent.DataReady(60))
        assertTrue(dense.state.specs[0].spacingDp < sparse.state.specs[0].spacingDp)
        assertEquals(12f, dense.state.specs[0].spacingDp, 1e-4f)
    }

    @Test
    fun `dim above zero point four clamps and counts clamped`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(50))
        assertEquals(0.4f, h.state.dim, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dim at forty books stays exactly upper bound without clamp`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(40))
        assertEquals(0.4f, h.state.dim, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
        // 40 条 > 上限 32，trimmed 置 degraded latch（dim 未越界）。
        assertEquals(ShelfslatStage.Degraded, h.stage)
    }

    @Test
    fun `more than thirty two slats keeps first thirty two and counts trimmed`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(40))
        assertEquals(32, h.state.specs.size)
        assertEquals(0, h.state.specs.first().index)
        assertEquals(31, h.state.specs.last().index)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(ShelfslatStage.Degraded, h.stage)
    }

    @Test
    fun `set spacing recomputes spacing on existing specs`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(5))
        val before = h.state.specs[0].spacingDp
        h.dispatch(ShelfslatEvent.SetSpacing(40f))
        assertTrue(h.state.specs[0].spacingDp > before)
        // 未越界，基础条距 40 乘密度因子 (1-5/60)=55/60：40×55/60≈36.6667。
        assertEquals(40f * (55f / 60f), h.state.specs[0].spacingDp, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(5))
        h.dispatch(ShelfslatEvent.Reset)
        assertEquals(ShelfslatStage.Empty, h.stage)
        assertTrue(h.state.specs.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite spacing enters failed and later events are rejected`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.SetSpacing(Float.NaN))
        assertEquals(ShelfslatStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfslatEvent.DataReady(5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfslatMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfslatHost()
        h.dispatch(ShelfslatEvent.DataReady(40))
        h.dispatch(ShelfslatEvent.SetSpacing(2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfslatStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
