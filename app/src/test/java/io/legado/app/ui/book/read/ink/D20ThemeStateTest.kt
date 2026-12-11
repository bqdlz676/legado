package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 阅读主题状态纯逻辑单测（交付 2）。
 */
class D20ThemeStateTest {

    @Test
    fun `选档更新当前主题并回调持久化档位名`() {
        val persisted = mutableListOf<String>()
        val state = D20ThemeState(initial = ReaderTheme.DEFAULT) { persisted.add(it.label) }

        state.select(ReaderTheme.EYE_CARE)
        assertEquals(ReaderTheme.EYE_CARE, state.kind)
        assertEquals(listOf("护眼"), persisted)
    }

    @Test
    fun `偏好裸串合法档位回选非法或空串回落纸白`() {
        val state = D20ThemeState(initial = ReaderTheme.DEFAULT) {}

        state.selectName("暗色")
        assertEquals(ReaderTheme.DARK, state.kind)

        state.selectName("不存在档位")
        assertEquals(ReaderTheme.DEFAULT, state.kind)

        state.selectName(null)
        assertEquals(ReaderTheme.DEFAULT, state.kind)
    }

    @Test
    fun `主题自带烛光暗角开关口径不被状态层改写`() {
        val paper = D20ThemeState(ReaderTheme.PAPER_WHITE).theme
        val black = D20ThemeState(ReaderTheme.PURE_BLACK).theme
        assertEquals(true, paper.showCandlelight)
        assertEquals(false, black.showCandlelight)
        assertEquals(false, black.showVignette)
    }
}
