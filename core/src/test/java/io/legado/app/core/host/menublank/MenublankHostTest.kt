package io.legado.app.core.host.menublank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单空态单测：三类空态 / 优先级 / 文案键逐条对照判据，断言均为具体值。
 */
class MenublankHostTest {

    private fun host() = MenublankHost()

    private fun assess(
        actionable: Boolean = true,
        valid: Boolean = true,
        w: Int = 1000,
        h: Int = 800,
        mw: Int = 240,
        mh: Int = 120,
    ) = BlankAssessment(actionable, valid, w, h, mw, mh)

    @Test
    fun `all good settles ready non blank`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess()))
        assertEquals(BlankStage.Ready, h.stage)
        assertFalse(h.state.blank)
        assertNull(h.state.kind)
        assertEquals("", h.state.titleKey)
    }

    @Test
    fun `no actionable settles no actionable blank`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(actionable = false)))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NoActionable, h.state.kind)
        assertEquals("menu.blank.no_actionable.title", h.state.titleKey)
        assertEquals("长按文本以唤起菜单", h.state.suggestion)
    }

    @Test
    fun `invalid selection settles selection invalid blank`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(valid = false)))
        assertEquals(BlankKind.SelectionInvalid, h.state.kind)
        assertEquals("menu.blank.selection_invalid.title", h.state.titleKey)
        assertEquals("重新划选文字", h.state.suggestion)
    }

    @Test
    fun `narrow screen settles screen too small blank`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(w = 180)))
        assertEquals(BlankKind.ScreenTooSmall, h.state.kind)
        assertEquals("menu.blank.screen_too_small.title", h.state.titleKey)
    }

    @Test
    fun `short screen settles screen too small blank`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(h = 90)))
        assertEquals(BlankKind.ScreenTooSmall, h.state.kind)
        assertEquals("放大字体或切换横屏", h.state.suggestion)
    }

    @Test
    fun `small screen outranks invalid selection`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(valid = false, w = 180)))
        assertEquals(BlankKind.ScreenTooSmall, h.state.kind)
    }

    @Test
    fun `invalid selection outranks no actionable`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(actionable = false, valid = false)))
        assertEquals(BlankKind.SelectionInvalid, h.state.kind)
    }

    @Test
    fun `context missing settles failed with reason`() {
        val h = host()
        h.dispatch(BlankEvent.ContextMissing("blank context offline"))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("blank context offline", h.reason)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears blank back to empty`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(actionable = false)))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertFalse(h.state.blank)
    }

    @Test
    fun `reset while empty counts rejected`() {
        val h = host()
        h.dispatch(BlankEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative screen width settles failed`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(w = -1)))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `screen exactly at minimum is not too small`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(w = 240, h = 120)))
        assertEquals(BlankStage.Ready, h.stage)
        assertNull(h.state.kind)
    }

    @Test
    fun `unmeasured zero dimensions degrades`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(w = 0, h = 0)))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess()))
        val snap = MenublankStats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("invalidCount"))
        assertTrue(snap.containsKey("degradedCount"))
        assertTrue(snap.containsKey("cycleCount"))
    }

    @Test
    fun `negative min width settles failed`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess(mw = -1)))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        h.dispatch(BlankEvent.AssessReady(assess()))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable six keys`() {
        val snap = host().stats.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("rejectedCount"))
        assertTrue(snap.containsKey("clampedCount"))
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = MenublankStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
    }

    @Test
    fun `context missing keeps blank flag false`() {
        val h = host()
        h.dispatch(BlankEvent.ContextMissing("offline"))
        assertFalse(h.state.blank)
        assertNull(h.state.kind)
    }
}
