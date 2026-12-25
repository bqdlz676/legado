package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古今排版模式状态纯逻辑单测（交付 1）。
 */
class D20ModeStateTest {

    @Test
    fun `显式关闭横排开关时为古籍竖排 切换后落横排并回调持久化`() {
        val persisted = mutableListOf<Boolean>()
        val state = D20ReaderModeState(initialEnabled = false) { persisted.add(it) }

        assertFalse(state.isHorizontal)
        assertEquals(ReaderScript.ClassicalVertical, state.preset.script)

        val preset = state.toggle()
        assertTrue(state.isHorizontal)
        assertEquals(ReaderScript.ModernHorizontal, preset.script)
        assertEquals(listOf(true), persisted)
    }

    @Test
    fun `再次翻转回竖排持久化布尔回落`() {
        val state = D20ReaderModeState(initialEnabled = true) {}
        state.toggle()
        assertFalse(state.isHorizontal)
    }

    @Test
    fun `切排前后阅读位置快照原样保留不清空`() {
        val state = D20ReaderModeState(initialEnabled = false) {}
        assertNull(state.position)

        state.updatePosition(chapterIndex = 3, chapterPos = 120, pageIndex = 2)
        state.toggle()

        val pos = state.position
        assertEquals(3, pos?.chapterIndex)
        assertEquals(120, pos?.chapterPos)
        assertEquals(2, pos?.pageIndex)
    }

    @Test
    fun `进程重建恢复位置快照空值清空不抛异常`() {
        val state = D20ReaderModeState(initialEnabled = false) {}
        state.updatePosition(1, 10, 0)
        state.restorePosition(null)
        assertNull(state.position)
    }
}
