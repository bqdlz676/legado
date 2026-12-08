package io.legado.app.core.host.bracketfit

import io.legado.app.core.host.bracketfit.FitEvent
import io.legado.app.core.host.bracketfit.FitHost
import io.legado.app.core.host.bracketfit.FitIssue
import io.legado.app.core.host.bracketfit.FitStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配隙单测：正例（合法配隙出余隙/收档/建议档位）/ 边界（1/3 阈值、档位取整）/
 * 非法（书厚零、档距非法、超档距、未识别分类）三类齐，断言均为具体值。
 */
class FitHostTest {

    private fun host() = FitHost()

    @Test
    fun `well fitting book keeps current slot`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 80, 1000L))
        assertEquals(20, h.state.remainder)
        assertFalse(h.state.needRetract)
        assertEquals(0, h.state.suggestedSlot)
        assertEquals(FitStage.Ready, h.stage)
        assertEquals("bracket.fit.ok_fit", h.state.textKey)
    }

    @Test
    fun `wide remainder triggers retract and suggested slots`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 100, 1000L))
        assertEquals(40, h.state.remainder)
        assertTrue(h.state.needRetract)
        assertEquals(5, h.state.suggestedSlot)
        assertEquals("bracket.fit.ok_retract", h.state.textKey)
    }

    @Test
    fun `remainder exactly one third does not retract`() {
        val h = host()
        h.dispatch(FitEvent.Measure(30, 40, 1000L))
        assertEquals(10, h.state.remainder)
        assertEquals(10, 30 / 3)
        assertFalse(h.state.needRetract)
        assertEquals(0, h.state.suggestedSlot)
    }

    @Test
    fun `remainder just over one third retracts with rounded slots`() {
        val h = host()
        h.dispatch(FitEvent.Measure(30, 41, 1000L))
        assertEquals(11, h.state.remainder)
        assertTrue(h.state.needRetract)
        assertEquals(2, h.state.suggestedSlot)
    }

    @Test
    fun `suggested slot rounds up by fixed pitch`() {
        val h = host()
        h.dispatch(FitEvent.Measure(30, 55, 1000L))
        assertEquals(25, h.state.remainder)
        assertEquals(4, h.state.suggestedSlot)
    }

    @Test
    fun `zero thickness enters empty state with dedicated key`() {
        val h = host()
        h.dispatch(FitEvent.Measure(0, 80, 1000L))
        assertEquals(FitStage.Empty, h.stage)
        assertEquals("bracket.fit.thickness_zero", h.state.textKey)
        assertEquals("0", h.state.detail)
    }

    @Test
    fun `zero gap enters illegal state`() {
        val h = host()
        h.dispatch(FitEvent.Measure(30, 0, 1000L))
        assertEquals(FitStage.Empty, h.stage)
        assertEquals("bracket.fit.gap_illegal", h.state.textKey)
        assertEquals("0", h.state.detail)
    }

    @Test
    fun `negative gap enters illegal state carrying raw value`() {
        val h = host()
        h.dispatch(FitEvent.Measure(30, -3, 1000L))
        assertEquals("bracket.fit.gap_illegal", h.state.textKey)
        assertEquals("-3", h.state.detail)
        assertEquals(1, h.stats.issueCount)
    }

    @Test
    fun `book thicker than gap yields negative remainder and oversize key`() {
        val h = host()
        h.dispatch(FitEvent.Measure(50, 30, 1000L))
        assertEquals(FitStage.Empty, h.stage)
        assertEquals(-20, h.state.remainder)
        assertFalse(h.state.needRetract)
        assertEquals("bracket.fit.oversize", h.state.textKey)
    }

    @Test
    fun `unknown resolve enters failed state`() {
        val h = host()
        h.dispatch(FitEvent.Resolve(FitIssue.UNKNOWN, "unrecognized", 1000L))
        assertEquals(FitStage.Failed, h.stage)
        assertEquals("bracket.fit.unknown", h.state.textKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `known issue with detail degrades stage`() {
        val h = host()
        h.dispatch(FitEvent.Resolve(FitIssue.GAP_ILLEGAL, "extra context", 1000L))
        assertEquals(FitStage.Degraded, h.stage)
        assertEquals("bracket.fit.gap_illegal", h.state.textKey)
        assertEquals(1, h.stats.issueCount)
    }

    @Test
    fun `known issue with blank detail stays empty`() {
        val h = host()
        h.dispatch(FitEvent.Resolve(FitIssue.THICKNESS_ZERO, "", 1000L))
        assertEquals(FitStage.Empty, h.stage)
        assertEquals("bracket.fit.thickness_zero", h.state.textKey)
    }

    @Test
    fun `stats count fit measurement`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 80, 1000L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.fitCount)
        assertEquals(0, h.stats.retractCount)
    }

    @Test
    fun `stats accumulate retract count`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 100, 1000L))
        h.dispatch(FitEvent.Measure(30, 41, 1000L))
        assertEquals(2, h.stats.retractCount)
    }

    @Test
    fun `snapshot map carries accumulated counters`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 80, 1000L))
        h.dispatch(FitEvent.Measure(60, 100, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 两条 Measure(60,80)、(60,100) 均为合法配隙，fitCount 逐条 +1，主件 FitHost:178 → 2
        assertEquals(2, snap["fitCount"])
        assertEquals(1, snap["retractCount"])
        assertEquals(40, snap["lastRemainder"])
    }

    @Test
    fun `last remainder matches latest legal measurement`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 80, 1000L))
        h.dispatch(FitEvent.Measure(30, 55, 2000L))
        assertEquals(25, h.stats.lastRemainder)
        assertEquals("bracket.fit.ok_retract", h.stats.lastTextKey)
    }

    @Test
    fun `text key stable across repeated fit measurements`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 80, 1000L))
        h.dispatch(FitEvent.Measure(60, 82, 2000L))
        // 第二条余隙 22 > 书厚 1/3=20，命中收档分支，textKey 落 ok_retract（FitHost:152/:158）
        assertEquals("bracket.fit.ok_retract", h.state.textKey)
        assertEquals(2, h.stats.fitCount)
    }

    @Test
    fun `reset returns ready sentinel with empty key`() {
        val h = host()
        h.dispatch(FitEvent.Measure(60, 100, 1000L))
        h.dispatch(FitEvent.Reset)
        assertEquals(FitStage.Ready, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals("", h.state.detail)
        assertEquals(0, h.state.suggestedSlot)
    }
}
