package io.legado.app.core.readingdeepen

import io.legado.app.core.readingdeepen.wrap.BreakKind
import io.legado.app.core.readingdeepen.wrap.KinsokuSide
import io.legado.app.core.readingdeepen.wrap.WrapResolver
import io.legado.app.core.readingdeepen.wrap.WrapTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingdeepen/wrap 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空表基线、容量非法、CJK 裁行守恒、英文词不切、数字单位不切、避头尾拦截留痕、
 * 长词硬切兜底、空格词间断点、混合中英守恒、保护团登记条数、时间戳回传。
 */
class WrapTest {

    @Test
    fun `空文本返回空行表基线`() {
        val plan = WrapResolver.wrap("", capacity = 4, nowMs = 100)
        assertTrue(plan.lines.isEmpty())
        assertEquals(0, plan.totalChars)
        assertFalse(plan.invalid)
        assertEquals(100, plan.recordedAtMs)
    }

    @Test
    fun `容量非正判 invalid 不出行表`() {
        val plan = WrapResolver.wrap("春天", capacity = 0, nowMs = 200)
        assertTrue(plan.invalid)
        assertTrue(plan.lines.isEmpty())
        assertEquals(200, plan.recordedAtMs)
    }

    @Test
    fun `CJK 按格裁行且拼回守恒`() {
        val text = "春天来了花开"
        val plan = WrapResolver.wrap(text, capacity = 4, nowMs = 300)
        assertEquals(3, plan.lines.size)
        assertEquals("春天", plan.lines[0])
        assertTrue(plan.preservesText(text))
        assertEquals(6, plan.totalChars)
    }

    @Test
    fun `英文单词整团不切`() {
        val text = "hello world"
        val plan = WrapResolver.wrap(text, capacity = 6, nowMs = 400)
        assertEquals("hello ", plan.lines[0])
        assertEquals("world", plan.lines[1])
        assertTrue(plan.traces.any { it is WrapTrace.WordProtected && it.text == "hello" })
        assertTrue(plan.preservesText(text))
    }

    @Test
    fun `数字与单位整团不切`() {
        val text = "气温25度晴"
        val plan = WrapResolver.wrap(text, capacity = 4, nowMs = 500)
        val unit = plan.traces.filterIsInstance<WrapTrace.NumberUnitProtected>().firstOrNull()
        assertNotNull(unit)
        assertEquals("25度", unit!!.text)
        assertEquals(2, unit.start)
        assertEquals(4, unit.end)
        assertTrue(plan.preservesText(text))
    }

    @Test
    fun `行尾禁则拦截开括号并留痕`() {
        val text = "书「名」号"
        val plan = WrapResolver.wrap(text, capacity = 4, nowMs = 600)
        val skipped = plan.traces.filterIsInstance<WrapTrace.KinsokuSkipped>()
        assertTrue(skipped.any { it.side == KinsokuSide.END && it.ch == '「' })
        assertTrue(plan.preservesText(text))
    }

    @Test
    fun `长词超容量无合法断点硬切并留痕`() {
        val text = "abcdefgh"
        val plan = WrapResolver.wrap(text, capacity = 3, nowMs = 700)
        assertTrue(plan.hardCutCount >= 1)
        assertTrue(plan.traces.any { it is WrapTrace.HardCut })
        assertTrue(plan.cutKinds.any { it == BreakKind.HARD_CUT })
        assertTrue(plan.preservesText(text))
    }

    @Test
    fun `空格断点落在词间`() {
        val text = "aa bb"
        val plan = WrapResolver.wrap(text, capacity = 3, nowMs = 800)
        assertEquals("aa ", plan.lines[0])
        assertEquals("bb", plan.lines[1])
    }

    @Test
    fun `混合中英拼回守恒`() {
        val text = "读Book页"
        val plan = WrapResolver.wrap(text, capacity = 4, nowMs = 900)
        assertTrue(plan.preservesText(text))
        assertEquals(6, plan.totalChars)
    }

    @Test
    fun `保护团按词与数字单位分别登记`() {
        val plan = WrapResolver.wrap("hi 25岁", capacity = 4, nowMs = 1000)
        assertEquals(1, plan.traces.filterIsInstance<WrapTrace.WordProtected>().size)
        assertEquals(1, plan.traces.filterIsInstance<WrapTrace.NumberUnitProtected>().size)
    }
}
