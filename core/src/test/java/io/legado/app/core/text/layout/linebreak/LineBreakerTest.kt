package io.legado.app.core.text.layout.linebreak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LineBreaker] 断行与禁则单测：等宽断行、行首 / 行尾禁则、强制换行、紧急硬切、
 * 三档悬挂口径、西文词与数字串不拆、统计一致、空输入兜底。
 *
 * 用例名即行为口径；每条注释标注改坏哪条生产规则会让它红。
 */
class LineBreakerTest {

    /** 等宽汉字：每行按版心宽凑满三字，超宽回退到最近合法断点。 */
    @Test
    fun `equal width chars wrap by budget`() {
        val result = LineBreaker.breakLines("甲乙丙丁戊己", maxWidth = 3.0)
        assertEquals(listOf("甲乙丙", "丁戊己"), result.lines.map { it.text })
    }

    /** 行首禁则：任何一行不得以闭标点 / 后引号 / 省略号 / 破折号起首（默认挤压口径）。 */
    @Test
    fun `punctuation does not start a line`() {
        val result = LineBreaker.breakLines("春天来了，桃花开了，燕子回来了", maxWidth = 2.0)
        val starts = result.lines.map { it.text.first() }
        assertTrue(starts.none { BreakRules.isLineStartForbidden(it) })
    }

    /** 行尾禁则：任何一行不得以开标点 / 前引号收尾。 */
    @Test
    fun `open bracket does not end a line`() {
        val result = LineBreaker.breakLines("「论语」云：学而时习之", maxWidth = 2.0)
        val ends = result.lines.map { it.text.last() }
        assertTrue(ends.none { BreakRules.isLineEndForbidden(it) })
    }

    /** 显式换行优先：即便版心宽足够，`\n` 处仍强制折行，断点类型为 Forced。 */
    @Test
    fun `explicit newline breaks before width`() {
        val result = LineBreaker.breakLines("甲乙\n丙丁", maxWidth = 5.0)
        assertEquals(listOf("甲乙", "丙丁"), result.lines.map { it.text })
        assertTrue(result.lines[0].kind is BreakCandidate.Forced)
        assertFalse(result.lines[1].kind is BreakCandidate.Forced)
    }

    /** 超长不可拆单元：版心内无合法断点时走 Emergency 硬切并打标，数字不丢。 */
    @Test
    fun `overlong non breakable unit goes emergency`() {
        val digits = "12345678901234567890"
        val result = LineBreaker.breakLines(digits, maxWidth = 1.0)
        assertTrue(result.stats.emergencyCount >= 1)
        assertTrue(result.lines.all { it.kind is BreakCandidate.Emergency || it.text.isNotEmpty() })
        assertEquals(digits.length, result.lines.sumOf { it.text.length })
        assertTrue(result.lines.all { it.width <= 1.0 + 1e-9 })
    }

    /** 三档 HangPolicy 差异：HANG 悬挂打标且次行违禁起首；SQUEEZE 不悬挂、挤窄留版心；
     *  PUSH 不悬挂、上行保原形全宽，故上行宽于挤压口径。 */
    @Test
    fun `three hang policies differ`() {
        val text = "甲，乙丙丁"
        val hang = LineBreaker.breakLines(text, maxWidth = 1.5, policy = HangPolicy.HANG)
        val squeeze = LineBreaker.breakLines(text, maxWidth = 1.5, policy = HangPolicy.SQUEEZE)
        val push = LineBreaker.breakLines(text, maxWidth = 1.5, policy = HangPolicy.PUSH)

        assertTrue(hang.lines.any { it.hung })
        assertTrue(hang.lines[1].text.startsWith("，"))

        assertTrue(squeeze.lines.none { it.hung })
        assertFalse(squeeze.lines.any { it.text.startsWith("，") })

        assertTrue(push.lines.none { it.hung })
        assertTrue(push.lines.first().width > squeeze.lines.first().width)
    }

    /** ASCII 单词在容得下的版心内整体成行，不在词内软切，也不产生硬切。 */
    @Test
    fun `ascii word is not split`() {
        val result = LineBreaker.breakLines("hello world", maxWidth = 3.0)
        assertEquals(listOf("hello", "world"), result.lines.map { it.text })
        assertEquals(0, result.stats.emergencyCount)
    }

    /** 数字串在容得下的版心内整体成行，不按位切断。 */
    @Test
    fun `digit string is not split`() {
        val result = LineBreaker.breakLines("123456", maxWidth = 3.0)
        assertEquals(listOf("123456"), result.lines.map { it.text })
        assertEquals(0, result.stats.emergencyCount)
    }

    /** 统计与行序列一致：行数、Emergency 次数、悬挂次数、平均行长逐项对账。 */
    @Test
    fun `stats are consistent with lines`() {
        val result = LineBreaker.breakLines("甲乙丙丁戊", maxWidth = 2.0)
        assertEquals(3, result.stats.lineCount)
        assertEquals(result.lines.size, result.stats.lineCount)
        assertEquals(result.lines.count { it.kind is BreakCandidate.Emergency }, result.stats.emergencyCount)
        assertEquals(result.lines.count { it.hung }, result.stats.hangCount)
        val expectedAvg = result.lines.map { it.text.length }.average()
        assertEquals(expectedAvg, result.stats.averageLineLength, 1e-9)
    }

    /** 空串不抛异常：空行序列 + 零统计；纯空白输入同样兜底不炸。 */
    @Test
    fun `empty text does not throw`() {
        val empty = LineBreaker.breakLines("", maxWidth = 1.0)
        assertTrue(empty.lines.isEmpty())
        assertTrue(empty.stats.isEmpty)
        assertEquals(0, empty.stats.emergencyCount)
        assertEquals(0, empty.stats.hangCount)
        assertEquals(0.0, empty.stats.averageLineLength, 1e-9)

        val blank = LineBreaker.breakLines("   \t ", maxWidth = 1.0)
        assertTrue(blank.lines.isEmpty())
    }

    /** 纯函数确定性：同一输入连排两次，行序列与统计逐项一致，入参不被改写。 */
    @Test
    fun `breaker is deterministic and does not mutate input`() {
        val text = "关关雎鸠，在河之洲。窈窕淑女，君子好逑。"
        val first = LineBreaker.breakLines(text, maxWidth = 3.0)
        val second = LineBreaker.breakLines(text, maxWidth = 3.0)
        assertEquals(first.lines.map { it.text }, second.lines.map { it.text })
        assertEquals(first.stats, second.stats)
    }

    /** 单字即超宽：至少落一字成 Emergency 行，不死循环、不出空行。 */
    @Test
    fun `single oversized char cuts emergency without empty line`() {
        val result = LineBreaker.breakLines("甲", maxWidth = 0.1)
        assertEquals(1, result.lines.size)
        assertEquals("甲", result.lines.first().text)
        assertTrue(result.lines.first().kind is BreakCandidate.Emergency)
    }

    /** 字宽注入生效：覆写表把指定字符加宽，断行点随之改变。 */
    @Test
    fun `injected glyph widths are honored`() {
        val narrow = 1.0
        val widened = 2.0
        val metrics = GlyphMetrics(
            fullWidth = narrow,
            halfWidth = narrow,
            compressWidth = narrow,
            overrides = mapOf('X' to widened),
        )
        val result = LineBreaker.breakLines("XX", maxWidth = 2.5, metrics = metrics)
        assertEquals(2, result.lines.size)
    }
}
