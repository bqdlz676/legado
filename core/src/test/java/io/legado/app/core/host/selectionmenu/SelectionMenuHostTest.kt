package io.legado.app.core.host.selectionmenu

import io.legado.app.core.host.selectionmenu.MenuAction
import io.legado.app.core.host.selectionmenu.Mark
import io.legado.app.core.host.selectionmenu.Selection
import io.legado.app.core.host.selectionmenu.SelectionEvent
import io.legado.app.core.host.selectionmenu.SelectionMenuHost
import io.legado.app.core.host.selectionmenu.SelectionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选词菜单状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SelectionMenuHostTest {

    private fun host() = SelectionMenuHost()

    private fun sel(text: String, start: Int = 0, end: Int = 4, bottom: Int = 200) =
        Selection(text = text, start = start, end = end, rectBottomPx = bottom)

    @Test
    fun `plain select shows menu with all actions and ready`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("春风又绿")))
        assertTrue(h.state.visible)
        assertEquals(MenuAction.values().toList(), h.state.actions)
        assertEquals(SelectionStage.Ready, h.stage)
        assertEquals(Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `blank text rejected and menu hidden`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("")))
        assertFalse(h.state.visible)
        assertNull(h.state.selection)
        assertEquals(Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `whitespace only text rejected`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("   \t  ")))
        assertFalse(h.state.visible)
        assertEquals(Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reversed endpoints are swapped and degraded`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("江山", start = 9, end = 3)))
        val s = h.state.selection
        requireNotNull(s)
        assertEquals(3, s.start)
        assertEquals(9, s.end)
        assertTrue(h.swapped)
        assertEquals(Mark.SWAPPED, h.lastMark)
        assertEquals(SelectionStage.Degraded, h.stage)
        assertEquals(1, h.stats.swappedCount)
    }

    @Test
    fun `low rect bottom flips menu downward`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("明月", bottom = 80)))
        assertTrue(h.flipped)
        assertEquals(Mark.FLIPPED, h.lastMark)
        assertEquals(SelectionStage.Degraded, h.stage)
        assertEquals(1, h.stats.flippedCount)
    }

    @Test
    fun `repeated identical select is dedup without rebuild`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("长河", start = 2, end = 6)))
        val before = h.state
        h.dispatch(SelectionEvent.Select(sel("长河", start = 2, end = 6)))
        assertEquals(Mark.DEDUP, h.lastMark)
        assertEquals(1, h.stats.dedupCount)
        assertSameState(before, h.state)
    }

    @Test
    fun `dedup fingerprint ignores surrounding whitespace`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("  归舟  ", start = 1, end = 5)))
        h.dispatch(SelectionEvent.Select(sel("归舟", start = 1, end = 5)))
        assertEquals(Mark.DEDUP, h.lastMark)
        assertEquals(1, h.stats.dedupCount)
    }

    @Test
    fun `tap available action accepted`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("霜叶")))
        h.dispatch(SelectionEvent.TapAction(MenuAction.COPY))
        assertEquals(Mark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `tap unavailable action rejected`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("寒山")))
        h.dispatch(SelectionEvent.SetAvailable(listOf(MenuAction.NOTE)))
        h.dispatch(SelectionEvent.TapAction(MenuAction.SHARE))
        assertEquals(Mark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `set available narrows and cannot reexpand`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("远上")))
        h.dispatch(SelectionEvent.SetAvailable(listOf(MenuAction.COPY, MenuAction.SEARCH)))
        assertEquals(setOf(MenuAction.COPY, MenuAction.SEARCH), h.available)
        // 已被移除的 HIGHLIGHT 不能靠再次 SetAvailable 扩回来。
        h.dispatch(SelectionEvent.SetAvailable(MenuAction.values().toList()))
        assertFalse(h.available.contains(MenuAction.HIGHLIGHT))
        assertFalse(h.available.contains(MenuAction.NOTE))
        assertFalse(h.available.contains(MenuAction.SHARE))
    }

    @Test
    fun `clear emits empty stage`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("石径")))
        h.dispatch(SelectionEvent.Clear)
        assertNull(h.state.selection)
        assertFalse(h.state.visible)
        assertTrue(h.state.actions.isEmpty())
        assertEquals(SelectionStage.Empty, h.stage)
    }

    @Test
    fun `reset restores full action set`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("白云")))
        h.dispatch(SelectionEvent.SetAvailable(listOf(MenuAction.NOTE)))
        h.dispatch(SelectionEvent.Reset)
        assertEquals(SelectionMenuHost.ALL_ACTIONS, h.available)
        assertEquals(SelectionStage.Empty, h.stage)
    }

    @Test
    fun `rejected empty select keeps previous selection`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("深处")))
        h.dispatch(SelectionEvent.Select(sel("")))
        assertEquals("深处", h.state.selection?.text)
        assertFalse(h.state.visible)
    }

    @Test
    fun `different range rebuilds menu instead of dedup`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("烟花", start = 0, end = 2)))
        h.dispatch(SelectionEvent.Select(sel("烟花", start = 5, end = 9)))
        assertEquals(Mark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.dedupCount)
        assertEquals(5, h.state.selection?.start)
        assertEquals(9, h.state.selection?.end)
    }

    @Test
    fun `clean reselect after degraded returns ready`() {
        val h = host()
        h.dispatch(SelectionEvent.Select(sel("江流", bottom = 30)))
        assertEquals(SelectionStage.Degraded, h.stage)
        h.dispatch(SelectionEvent.Select(sel("石上", bottom = 200)))
        assertFalse(h.flipped)
        assertFalse(h.swapped)
        assertEquals(SelectionStage.Ready, h.stage)
    }

    private fun assertSameState(a: io.legado.app.core.host.selectionmenu.MenuState,
                                b: io.legado.app.core.host.selectionmenu.MenuState) {
        assertEquals(a.selection?.text, b.selection?.text)
        assertEquals(a.selection?.start, b.selection?.start)
        assertEquals(a.selection?.end, b.selection?.end)
        assertEquals(a.visible, b.visible)
        assertEquals(a.actions, b.actions)
    }

    // 主路径：初始可用动作全集为五个菜单项。
    @Test
    fun `all actions set holds five entries`() {
        assertEquals(5, SelectionMenuHost.ALL_ACTIONS.size)
    }

    // 边界：底边距等于阈值 120 不翻转，119 小于阈值才朝下弹出。
    @Test
    fun `flip threshold is strict below`() {
        val at = host()
        at.dispatch(SelectionEvent.Select(sel("边界", bottom = 120)))
        assertFalse(at.flipped)
        val below = host()
        below.dispatch(SelectionEvent.Select(sel("边界", bottom = 119)))
        assertTrue(below.flipped)
    }
}
