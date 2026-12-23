package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 高亮类型菜单状态纯逻辑单测（交付 5）。
 */
class D20HighlightMenuStateTest {

    @Test
    fun `选档更新当前类型样式取该档默认样式`() {
        val state = D20HighlightMenuState()
        state.select(HighlightKind.MARKER)
        assertEquals(HighlightKind.MARKER, state.kind)
        assertEquals(state.kind.defaultStyle(0), state.style)
    }

    @Test
    fun `档位名非法或空回落常规高亮`() {
        val state = D20HighlightMenuState()
        state.select(HighlightKind.WAVY_LINE)
        state.selectName("不存在类型")
        assertEquals(HighlightKind.PLAIN_FILL, state.kind)
        state.selectName(null)
        assertEquals(HighlightKind.PLAIN_FILL, state.kind)
        state.selectName("SOLID_UNDERLINE")
        assertEquals(HighlightKind.SOLID_UNDERLINE, state.kind)
    }

    @Test
    fun `取消选择回到缺省常规高亮档`() {
        val state = D20HighlightMenuState()
        state.select(HighlightKind.NOTE_BUBBLE)
        state.reset()
        assertEquals(HighlightKind.PLAIN_FILL, state.kind)
    }
}
