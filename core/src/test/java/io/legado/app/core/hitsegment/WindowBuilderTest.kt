// 窗口验收：切片夹紧、负半径归零、标记渲染、省略号首尾不加；仅用 JUnit
package io.legado.app.core.hitsegment

import io.legado.app.core.hitsegment.context.WindowBuilder
import io.legado.app.core.hitsegment.context.WindowGuard
import io.legado.app.core.hitsegment.context.WindowText
import io.legado.app.core.hitsegment.find.HitRange
import org.junit.Assert.assertEquals
import org.junit.Test

class WindowBuilderTest {

    private fun win() = WindowBuilder.build("abcdefgh", HitRange(3, 5), 2)

    @Test fun `前后各取 radius 字符`() {
        val w = win()
        assertEquals("ab", w.prefix)
        assertEquals("cd", w.suffix)
        assertEquals("ef", w.hit)
    }

    @Test fun `首部边界夹紧`() {
        val w = WindowBuilder.build("abc", HitRange(0, 1), 5)
        assertEquals("", w.prefix)
        assertEquals("bc", w.suffix)
    }

    @Test fun `尾部边界夹紧`() {
        val w = WindowBuilder.build("abc", HitRange(2, 3), 5)
        assertEquals("ab", w.prefix)
        assertEquals("", w.suffix)
    }

    @Test fun `radius 负值归零`() {
        val w = WindowBuilder.build("abcdef", HitRange(2, 3), -3)
        assertEquals("", w.prefix)
        assertEquals("", w.suffix)
    }

    @Test fun `radius 大于可用字符不越界`() {
        val w = WindowBuilder.build("ab", HitRange(0, 1), 100)
        assertEquals("", w.prefix)
        assertEquals("b", w.suffix)
    }

    @Test fun `命中段原样截取`() {
        assertEquals("ef", win().hit)
    }

    @Test fun `默认标记渲染命中`() {
        assertEquals("ab«ef»cd", WindowText.render(win()))
    }

    @Test fun `自定义标记渲染`() {
        assertEquals("ab[ef]cd", WindowText.render(win(), "[", "]"))
    }

    @Test fun `中部命中前后加省略号`() {
        val g = WindowGuard.ellipsis(win(), 8)
        assertEquals("…ab", g.prefix)
        assertEquals("cd…", g.suffix)
    }

    @Test fun `首部命中不加前省略号`() {
        val w = WindowBuilder.build("abcdef", HitRange(0, 2), 1)
        val g = WindowGuard.ellipsis(w, 6)
        assertEquals("", g.prefix)
    }

    @Test fun `尾部命中不加后省略号`() {
        val w = WindowBuilder.build("abcdef", HitRange(4, 6), 1)
        val g = WindowGuard.ellipsis(w, 6)
        assertEquals("", g.suffix)
    }

    @Test fun `整段命中两侧均无省略号`() {
        val w = WindowBuilder.build("abc", HitRange(0, 3), 2)
        val g = WindowGuard.ellipsis(w, 3)
        assertEquals("", g.prefix)
        assertEquals("", g.suffix)
    }
}
