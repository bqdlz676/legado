package io.legado.app.help.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 小组件空数据兜底映射纯函数测试。
 * 不依赖任何 Android 类，可在纯 JVM 环境直接运行；断言的是 Models 层的视图态裁决口径。
 */
class WidgetPlaceholderTest {

    @Test
    fun poemNullGoesPlaceholder() {
        val state = widgetPoemLines(null)
        assertTrue(state.showPlaceholder)
        assertTrue(state.lines.isEmpty())
    }

    @Test
    fun poemBlankGoesPlaceholder() {
        val state = widgetPoemLines(WidgetPoem("   ", "诗经"))
        assertTrue(state.showPlaceholder)
        assertTrue(state.lines.isEmpty())
    }

    @Test
    fun progressNullBookGoesBookPlaceholder() {
        val state = widgetProgressLines(null, "第一章", 0.5f, emptyList())
        assertTrue(state.showBookPlaceholder)
        assertTrue(state.showCharPlaceholder)
        assertTrue(state.recentChars.isEmpty())
        assertEquals(null, state.progressFraction)
    }

    @Test
    fun recentCharsTrimBlankAndCapFive() {
        val raw = listOf("之", "  ", "乎", "者", "也", "矣", "焉", "哉")
        val state = widgetProgressLines("左传", "隐公元年", 1.7f, raw)
        assertFalse(state.showBookPlaceholder)
        assertFalse(state.showCharPlaceholder)
        assertEquals(5, state.recentChars.size)
        assertEquals("之", state.recentChars.first())
        assertEquals(1f, state.progressFraction)
    }
}
