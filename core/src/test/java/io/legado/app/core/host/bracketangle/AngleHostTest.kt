package io.legado.app.core.host.bracketangle

import io.legado.app.core.host.bracketangle.AngleEvent
import io.legado.app.core.host.bracketangle.AngleHost
import io.legado.app.core.host.bracketangle.AngleIssue
import io.legado.app.core.host.bracketangle.AngleStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 倾角单测：正例（平稳/倾倒折角与前挡判断）/ 边界（15 度阈值、比值分档）/
 * 非法（进深非法、书高为零、未识别分类）三类齐，断言均为具体值。
 */
class AngleHostTest {

    private fun host() = AngleHost()

    @Test
    fun `shallow height yields stable small angle`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 10, 1000L))
        assertEquals(10, h.state.angleDegrees)
        assertFalse(h.state.tipping)
        assertFalse(h.state.needFrontStop)
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals("bracket.angle.ok_stable", h.state.textKey)
    }

    @Test
    fun `tall book over threshold tips and needs front stop`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 50, 1000L))
        assertEquals(30, h.state.angleDegrees)
        assertTrue(h.state.tipping)
        assertTrue(h.state.needFrontStop)
        assertEquals("bracket.angle.ok_tipping", h.state.textKey)
    }

    @Test
    fun `ratio at ten degree bucket stays stable`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 17, 1000L))
        assertEquals(10, h.state.angleDegrees)
        assertFalse(h.state.tipping)
    }

    @Test
    fun `ratio above fifteen degree bucket tips`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 36, 1000L))
        assertEquals(20, h.state.angleDegrees)
        assertTrue(h.state.tipping)
    }

    @Test
    fun `steep near vertical keeps tipping flag`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 500, 1000L))
        assertEquals(80, h.state.angleDegrees)
        assertTrue(h.state.needFrontStop)
    }

    @Test
    fun `extreme ratio maps to eighty nine degrees`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 900, 1000L))
        assertEquals(89, h.state.angleDegrees)
        assertTrue(h.state.tipping)
    }

    @Test
    fun `zero depth enters illegal state`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(0, 30, 1000L))
        assertEquals(AngleStage.Empty, h.stage)
        assertEquals("bracket.angle.depth_illegal", h.state.textKey)
        assertEquals("0", h.state.detail)
    }

    @Test
    fun `negative depth carries raw value in detail`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(-4, 30, 1000L))
        assertEquals("bracket.angle.depth_illegal", h.state.textKey)
        assertEquals("-4", h.state.detail)
        assertEquals(1, h.stats.issueCount)
    }

    @Test
    fun `zero height enters empty state`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 0, 1000L))
        assertEquals(AngleStage.Empty, h.stage)
        assertEquals("bracket.angle.height_zero", h.state.textKey)
        assertEquals("0", h.state.detail)
    }

    @Test
    fun `negative height carries raw value in detail`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, -2, 1000L))
        assertEquals("bracket.angle.height_zero", h.state.textKey)
        assertEquals("-2", h.state.detail)
    }

    @Test
    fun `unknown resolve enters failed state`() {
        val h = host()
        h.dispatch(AngleEvent.Resolve(AngleIssue.UNKNOWN, "unrecognized", 1000L))
        assertEquals(AngleStage.Failed, h.stage)
        assertEquals("bracket.angle.unknown", h.state.textKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `known issue with detail degrades stage`() {
        val h = host()
        h.dispatch(AngleEvent.Resolve(AngleIssue.DEPTH_ILLEGAL, "extra context", 1000L))
        assertEquals(AngleStage.Degraded, h.stage)
        assertEquals("bracket.angle.depth_illegal", h.state.textKey)
    }

    @Test
    fun `known issue with blank detail stays empty`() {
        val h = host()
        h.dispatch(AngleEvent.Resolve(AngleIssue.HEIGHT_ZERO, "", 1000L))
        assertEquals(AngleStage.Empty, h.stage)
        assertEquals("bracket.angle.height_zero", h.state.textKey)
    }

    @Test
    fun `stats count stable and tipping measurements`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 10, 1000L))
        h.dispatch(AngleEvent.Measure(100, 50, 1000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.stableCount)
        assertEquals(1, h.stats.tippingCount)
    }

    @Test
    fun `last angle matches latest measurement`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 10, 1000L))
        h.dispatch(AngleEvent.Measure(100, 50, 2000L))
        assertEquals(30, h.stats.lastAngle)
        assertEquals("bracket.angle.ok_tipping", h.stats.lastTextKey)
    }

    @Test
    fun `snapshot map carries accumulated counters`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 10, 1000L))
        h.dispatch(AngleEvent.Measure(100, 50, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["stableCount"])
        assertEquals(1, snap["tippingCount"])
        assertEquals(30, snap["lastAngle"])
    }

    @Test
    fun `stable suggestion mentions no front stop`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 10, 1000L))
        assertTrue(h.state.suggestion.isNotEmpty())
        assertFalse(h.state.suggestion.contains("前挡"))
    }

    @Test
    fun `reset returns ready sentinel with empty key`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 50, 1000L))
        h.dispatch(AngleEvent.Reset)
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals(0, h.state.angleDegrees)
    }
}
