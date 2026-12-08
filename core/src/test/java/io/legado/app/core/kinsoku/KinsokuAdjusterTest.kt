package io.legado.app.core.kinsoku

import io.legado.app.core.kinsoku.apply.BreakProbe
import io.legado.app.core.kinsoku.apply.BreakScanner
import io.legado.app.core.kinsoku.apply.HangingPunct
import io.legado.app.core.kinsoku.apply.KinsokuAdjuster
import io.legado.app.core.kinsoku.rule.RuleDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 断点调整层测试：探测判定、双向避让、悬挂计数、扫描端点排除。 */
class KinsokuAdjusterTest {

    private val rule = RuleDefaults.cjk()

    @Test
    fun `越界断点视为允许`() {
        val text = "中文测试"
        assertTrue(BreakProbe.isAllowed(rule, text, -1))
        assertTrue(BreakProbe.isAllowed(rule, text, text.length))
        assertTrue(BreakProbe.isAllowed(rule, text, text.length + 3))
    }

    @Test
    fun `行首禁则拒绝闭标点`() {
        // 断点 1 右侧为 」，属 noLineStart，断行不合法
        assertFalse(BreakProbe.isAllowed(rule, "你」好", 1))
    }

    @Test
    fun `行尾禁则拒绝开括号`() {
        // 断点 1 左侧为 （，属 noLineEnd，断行不合法
        assertFalse(BreakProbe.isAllowed(rule, "（你好", 1))
    }

    @Test
    fun `普通汉字断点允许`() {
        assertTrue(BreakProbe.isAllowed(rule, "你好世界", 2))
    }

    @Test
    fun `优先向后调整到合法断点`() {
        // 断点 1 右侧 」非法；位置 2 左侧 」不在 noLineEnd、右侧 好 合法
        assertEquals(2, KinsokuAdjuster.adjust(rule, "你」好吗", 1, 3))
    }

    @Test
    fun `向后超界再向前找`() {
        // 断点 3 左侧 （滞留行尾；向后已到文本末尾，向前位置 2 合法
        assertEquals(2, KinsokuAdjuster.adjust(rule, "一二（三", 3, 2))
    }

    @Test
    fun `超 maxShift 仍找不到则回原值`() {
        // 位置 2 右侧仍是 」非法，maxShift=1 双向都够不到合法断点，保留原 index
        assertEquals(1, KinsokuAdjuster.adjust(rule, "你」」好", 1, 1))
    }

    @Test
    fun `悬挂标点计数最多两个`() {
        assertEquals(2, HangingPunct.hanging(rule, "」」你", 0))
        assertEquals(1, HangingPunct.hanging(rule, "」你", 0))
        assertEquals(0, HangingPunct.hanging(rule, "你」", 1))
    }

    @Test
    fun `扫描结果不含端点且升序`() {
        val text = "一二三四五六七八"
        val breaks = BreakScanner.scan(rule, text, 3)
        assertTrue(breaks.contains(3))
        assertTrue(breaks.contains(6))
        assertFalse(breaks.contains(0))
        assertFalse(breaks.contains(text.length))
        assertEquals(listOf(3, 6), breaks)
    }
}
