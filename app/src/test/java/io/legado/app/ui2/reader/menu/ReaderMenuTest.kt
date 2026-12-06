package io.legado.app.ui2.reader.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读菜单单测：页签切换、条目数量非空、亮度夹取与增量、动效常量。
 */
class ReaderMenuTest {

    // —— 菜单状态 ——

    @Test
    fun `toggle opens closed menu`() {
        val state = ReaderMenuState.Closed.toggle()
        assertTrue(state.visible)
        assertEquals(MenuTab.Theme, state.tab)
    }

    @Test
    fun `toggle hides open menu`() {
        val state = ReaderMenuState(visible = true, tab = MenuTab.Font).toggle()
        assertFalse(state.visible)
        assertEquals(MenuTab.Font, state.tab)
    }

    @Test
    fun `show opens menu and switches tab`() {
        val state = ReaderMenuState.Closed.show(MenuTab.Chapter)
        assertTrue(state.visible)
        assertEquals(MenuTab.Chapter, state.tab)
    }

    @Test
    fun `hide closes menu keeping tab`() {
        val state = ReaderMenuState(visible = true, tab = MenuTab.Settings).hide()
        assertFalse(state.visible)
        assertEquals(MenuTab.Settings, state.tab)
    }

    @Test
    fun `initial closed state starts at theme tab`() {
        assertFalse(ReaderMenuState.Closed.visible)
        assertEquals(MenuTab.Theme, ReaderMenuState.Closed.tab)
    }

    // —— 条目表 ——

    @Test
    fun `theme items are nonempty within four to six`() {
        val items = MenuActions.itemsFor(MenuTab.Theme)
        assertTrue(items.size in 4..6)
        assertTrue(items.all { it.isNotEmpty() })
    }

    @Test
    fun `font items are nonempty within four to six`() {
        val items = MenuActions.itemsFor(MenuTab.Font)
        assertTrue(items.size in 4..6)
        assertTrue(items.all { it.isNotEmpty() })
    }

    @Test
    fun `chapter items are nonempty within four to six`() {
        val items = MenuActions.itemsFor(MenuTab.Chapter)
        assertTrue(items.size in 4..6)
        assertTrue(items.all { it.isNotEmpty() })
    }

    @Test
    fun `settings items are nonempty within four to six`() {
        val items = MenuActions.itemsFor(MenuTab.Settings)
        assertTrue(items.size in 4..6)
        assertTrue(items.all { it.isNotEmpty() })
    }

    // —— 亮度模型 ——

    @Test
    fun `clamp below minimum returns minimum`() {
        assertEquals(BrightnessModel.MIN, BrightnessModel.clamp(0.02f), 0f)
    }

    @Test
    fun `clamp above maximum returns maximum`() {
        assertEquals(BrightnessModel.MAX, BrightnessModel.clamp(1.7f), 0f)
    }

    @Test
    fun `apply delta stays in range`() {
        assertEquals(0.65f, BrightnessModel.apply(0.15f, 0.50f), 0f)
    }

    @Test
    fun `apply overshoot is clamped`() {
        assertEquals(BrightnessModel.MAX, BrightnessModel.apply(0.9f, 0.5f), 0f)
        assertEquals(BrightnessModel.MIN, BrightnessModel.apply(-0.9f, 0.5f), 0f)
    }

    // —— 动效档 ——

    @Test
    fun `menu slide duration is fixed 240 ms`() {
        assertEquals(240, ReaderMotion.MENU_SLIDE_MS)
    }

    @Test
    fun `page enter transition builds`() {
        assertNotNull(ReaderMotion.pageEnter())
        assertNotNull(ReaderMotion.menuEnter())
    }
}
