package io.legado.app.core.reading.state.menu

import io.legado.app.core.reading.state.machine.ReadPhase
import io.legado.app.core.reading.state.select.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MenuAnchor] / [MenuItems] / [MenuDismiss] / [StateSnapshot] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：锚点优先下方、越底翻转上方、上方放不下钳视口顶；
 * 可用项按态与选区给出且顺序固定；三来源统一收尾幂等；快照字段不可变可恢复。
 */
class MenuStateTest {

    private val rect = SelectRect(x = 100, y = 300, width = 200, height = 40)

    @Test
    fun `下方放得下走 BELOW 不翻转`() {
        val a = MenuAnchor.anchor(rect, 1000, 800, 160, 80)
        assertEquals(AnchorSide.BELOW, a.side)
        assertFalse(a.flipped)
        assertEquals(348, a.anchorY)
    }

    @Test
    fun `下方越界翻转 ABOVE`() {
        val low = SelectRect(x = 100, y = 700, width = 200, height = 40)
        val a = MenuAnchor.anchor(low, 1000, 800, 160, 80)
        assertEquals(AnchorSide.ABOVE, a.side)
        assertTrue(a.flipped)
        assertEquals(612, a.anchorY)
    }

    @Test
    fun `上方仍放不下钳到视口顶`() {
        val top = SelectRect(x = 100, y = 10, width = 200, height = 40)
        // 视口高 100：下方 50+80 已越底必翻转；上方 10-8-80 为负，钳到 0。
        val a = MenuAnchor.anchor(top, 1000, 100, 160, 80)
        assertEquals(AnchorSide.ABOVE, a.side)
        assertEquals(0, a.anchorY)
        assertTrue(a.flipped)
    }

    @Test
    fun `横向锚点取选区居中`() {
        val a = MenuAnchor.anchor(rect, 1000, 800, 160, 80)
        assertEquals(120, a.anchorX)
    }

    @Test
    fun `横向越右界钳回`() {
        val right = SelectRect(x = 900, y = 300, width = 80, height = 40)
        val a = MenuAnchor.anchor(right, 1000, 800, 160, 80)
        assertEquals(840, a.anchorX)
    }

    @Test
    fun `菜单宽超视口宽左对齐`() {
        val a = MenuAnchor.anchor(rect, 1000, 800, 1200, 80)
        assertEquals(0, a.anchorX)
    }

    @Test
    fun `Selection 非空选区给全量七项`() {
        val items = MenuItems.forPhase(ReadPhase.Selection, hasSelection = true, selectionEmpty = false)
        assertEquals(7, items.size)
        assertEquals(MenuItem.COPY, items.first())
        assertEquals(MenuItem.SPEAK, items.last())
    }

    @Test
    fun `菜单项顺序固定可复现`() {
        val first = MenuItems.forPhase(ReadPhase.Menu, true, false)
        val second = MenuItems.forPhase(ReadPhase.Menu, true, false)
        assertEquals(first, second)
        assertEquals(
            listOf(MenuItem.COPY, MenuItem.TRANSLATE, MenuItem.SHARE, MenuItem.BOOKMARK,
                MenuItem.NOTE, MenuItem.SEARCH, MenuItem.SPEAK),
            first,
        )
    }

    @Test
    fun `无选区返回空表`() {
        assertTrue(MenuItems.forPhase(ReadPhase.Selection, hasSelection = false, selectionEmpty = true).isEmpty())
    }

    @Test
    fun `空选区返回空表`() {
        assertTrue(MenuItems.forPhase(ReadPhase.Menu, hasSelection = true, selectionEmpty = true).isEmpty())
    }

    @Test
    fun `Translating 去掉翻译项留六项`() {
        val items = MenuItems.forPhase(ReadPhase.Translating, hasSelection = true, selectionEmpty = false)
        assertEquals(6, items.size)
        assertFalse(items.contains(MenuItem.TRANSLATE))
        assertTrue(items.contains(MenuItem.COPY))
    }

    @Test
    fun `Scrolling 态返回空表`() {
        assertTrue(MenuItems.forPhase(ReadPhase.Scrolling, true, false).isEmpty())
    }

    @Test
    fun `外部点击收尾记录来源时刻`() {
        val d = MenuDismiss()
        val r = d.dismiss(DismissSource.OUTSIDE_TAP, 100L)
        assertEquals(DismissSource.OUTSIDE_TAP, r.source)
        assertEquals(100L, r.nowMs)
        assertTrue(r.wasShowing)
        assertTrue(r.first)
        assertFalse(d.isShowing())
    }

    @Test
    fun `重复收尾幂等`() {
        val d = MenuDismiss()
        d.dismiss(DismissSource.BACK_KEY, 10L)
        val second = d.dismiss(DismissSource.ESC, 20L)
        assertFalse(second.wasShowing)
        assertFalse(second.first)
        assertEquals(DismissSource.ESC, second.source)
    }

    @Test
    fun `返回键与 Esc 均可收尾`() {
        val back = MenuDismiss().dismiss(DismissSource.BACK_KEY, 1L)
        val esc = MenuDismiss().dismiss(DismissSource.ESC, 2L)
        assertEquals(DismissSource.BACK_KEY, back.source)
        assertEquals(DismissSource.ESC, esc.source)
    }

    @Test
    fun `快照字段可原样恢复`() {
        val range = TextRange(0, 3, 9)
        val anchor = MenuAnchor.anchor(rect, 1000, 800, 160, 80)
        val snap = StateSnapshot(ReadPhase.Menu, range, anchor, 777L)
        assertEquals(ReadPhase.Menu, snap.phase)
        assertEquals(range, snap.selection)
        assertEquals(anchor, snap.anchor)
        assertEquals(777L, snap.capturedAtMs)
    }

    @Test
    fun `空快照兜底无选区无锚点`() {
        val snap = StateSnapshot.empty(0L)
        assertEquals(ReadPhase.Loading, snap.phase)
        assertNull(snap.selection)
        assertNull(snap.anchor)
    }
}
