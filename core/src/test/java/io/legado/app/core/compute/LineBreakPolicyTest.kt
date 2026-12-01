package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LineBreakPolicy] 横排断行禁则与避头尾单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：避头点不拉下行行首、避尾点不留上行行尾、拉丁词与数字串
 * 词内不断、空白折叠、挤压 / 微缩 / 不可断 / 数据不足四态显式分支；每条用例标注
 * 「改坏哪条规则会让它红」。
 */
class LineBreakPolicyTest {

    private fun headForbidden(ch: Char): Boolean = ch in setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '》', '」', '』', '】', '〉', '”', '’', '）', '…', '—', '%',
    )

    private fun tailForbidden(ch: Char): Boolean = ch in setOf(
        '（', '《', '「', '『', '【', '〈', '“', '‘',
    )

    @Test
    fun `纯中文按行宽逐字折行断点落在字间`() {
        // 红点：CJK 字间不可断、或行宽累积口径被改丢，切片下标 / 断点会红。
        val decision = LineBreakPolicy.plan("甲乙丙丁戊己", lineBudgetCells = 3f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(2, broken.lines.size)
        assertEquals(LineSlice(0, 3, 3f), broken.lines[0])
        assertEquals(LineSlice(3, 6, 3f), broken.lines[1])
        assertEquals(listOf(3), broken.breaks)
    }

    @Test
    fun `纯英文按词折行词内不断开`() {
        // 红点：单词被从字母中间折断，breaks 出现词内下标，本断言红。
        val decision = LineBreakPolicy.plan("Hello World", lineBudgetCells = 6f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(listOf(6), broken.breaks)
        // Hello 区间 [0,5) 内不得有断点。
        assertFalse(broken.breaks.any { it in 1..4 })
    }

    @Test
    fun `中西文混排在汉字与词边界断点词内保持完整`() {
        // 红点：拉丁词 abc 被拆到两行，或汉字与词边界选取错位，本断言红。
        val decision = LineBreakPolicy.plan("甲abc乙", lineBudgetCells = 3f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertFalse(broken.breaks.any { it in 2..3 })
        assertEquals(listOf(1, 4), broken.breaks)
    }

    @Test
    fun `避头标点不拉到下行行首`() {
        // 红点：。折到下行行首违反避头禁则，下行首字符断言会红。
        val decision = LineBreakPolicy.plan("甲乙丙。丁戊", lineBudgetCells = 3.5f)
        assertTrue(decision is LineBreakDecision.Squeezed)
        val squeezed = decision as LineBreakDecision.Squeezed
        assertEquals(2, squeezed.lines.size)
        val secondHead = "甲乙丙。丁戊"[squeezed.lines[1].startIndex]
        assertFalse(headForbidden(secondHead))
        assertEquals('丁', secondHead)
    }

    @Test
    fun `避尾标点不留在上行行尾`() {
        // 红点：开括号（留在上行行尾违反避尾禁则，上行末字符断言会红。
        val decision = LineBreakPolicy.plan("甲乙（丙", lineBudgetCells = 3f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(2, broken.lines.size)
        val firstTail = "甲乙（丙"[broken.lines[0].endIndex - 1]
        assertFalse(tailForbidden(firstTail))
        assertEquals('乙', firstTail)
    }

    @Test
    fun `标点挤压生效并记录半格挤压记录`() {
        // 红点：标点未压半格、挤压记录类型 / 省下格数被改丢，本断言红。
        val decision = LineBreakPolicy.plan("！", lineBudgetCells = 0.6f)
        assertTrue(decision is LineBreakDecision.Squeezed)
        val squeezed = decision as LineBreakDecision.Squeezed
        assertEquals(1, squeezed.squeezedAt.size)
        assertEquals(SqueezeKind.PunctuationCompression, squeezed.squeezedAt[0].kind)
        assertEquals(LineBreakPolicy.PUNCT_NORMAL_CELLS - LineBreakPolicy.PUNCT_SQUEEZED_CELLS,
            squeezed.squeezedAt[0].savedCells, 0f)
    }

    @Test
    fun `字号微缩生效并记录微缩记录`() {
        // 红点：整行未走微缩档、或微缩比例跌破可读下限仍判可容，本断言红。
        val decision = LineBreakPolicy.plan("ABCDE", lineBudgetCells = 4.5f)
        assertTrue(decision is LineBreakDecision.Squeezed)
        val squeezed = decision as LineBreakDecision.Squeezed
        assertEquals(SqueezeKind.FontMicroShrink, squeezed.squeezedAt[0].kind)
        assertTrue(squeezed.squeezedAt[0].savedCells > 0f)
    }

    @Test
    fun `超长不可断拉丁词判 Unbreakable 并带原因`() {
        // 红点：超长词被硬折 / 静默塞进行宽，或原因写成空串，本断言红。
        val decision = LineBreakPolicy.plan("Supercalifragilistic", lineBudgetCells = 5f)
        assertTrue(decision is LineBreakDecision.Unbreakable)
        val unbreakable = decision as LineBreakDecision.Unbreakable
        assertEquals(0, unbreakable.offset)
        assertTrue(unbreakable.reason.isNotBlank())
    }

    @Test
    fun `空文本返回 InsufficientData`() {
        // 红点：空串被兜底成空行 / Broken，本断言红。
        val decision = LineBreakPolicy.plan("", lineBudgetCells = 1f)
        assertTrue(decision is LineBreakDecision.InsufficientData)
        assertTrue((decision as LineBreakDecision.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `行宽为 0 返回 InsufficientData`() {
        // 红点：0 宽被静默按可排处理，本断言红。
        val decision = LineBreakPolicy.plan("甲", lineBudgetCells = 0f)
        assertTrue(decision is LineBreakDecision.InsufficientData)
        assertTrue((decision as LineBreakDecision.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `负行宽预算返回 InsufficientData`() {
        // 红点：负预算被当 0 宽兜底，本断言红。
        val decision = LineBreakPolicy.plan("甲", lineBudgetCells = -1f)
        assertTrue(decision is LineBreakDecision.InsufficientData)
        assertTrue((decision as LineBreakDecision.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `行宽恰好等于首字时首字独占一行`() {
        // 红点：首字与次字被挤进同一行、或独占行占格口径错位，本断言红。
        val decision = LineBreakPolicy.plan("甲乙", lineBudgetCells = 1f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(2, broken.lines.size)
        assertEquals(LineBreakPolicy.CJK_CHAR_CELLS, broken.lines[0].usedCells, 0f)
        assertEquals(LineBreakPolicy.CJK_CHAR_CELLS, broken.lines[1].usedCells, 0f)
    }

    @Test
    fun `同输入重复调用结果确定一致`() {
        // 红点：决策依赖隐式状态 / 迭代序不稳，两次结果不等，本断言红。
        val first = LineBreakPolicy.plan("甲乙丙丁。戊己", lineBudgetCells = 3f)
        val second = LineBreakPolicy.plan("甲乙丙丁。戊己", lineBudgetCells = 3f)
        assertEquals(first, second)
    }

    @Test
    fun `连续空白折叠首尾空白不进切片`() {
        // 红点：首尾空白被保留进切片、或内部多空格未折叠，本断言红。
        val raw = "  甲 乙 "
        val decision = LineBreakPolicy.plan(raw, lineBudgetCells = 3f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(1, broken.lines.size)
        assertEquals(2, broken.lines[0].startIndex)
        assertEquals(5, broken.lines[0].endIndex)
        val joined = broken.lines.joinToString("") { raw.substring(it.startIndex, it.endIndex) }
        assertEquals("甲 乙", joined)
        assertEquals("甲乙", joined.replace(Regex("\\s+"), ""))
    }

    @Test
    fun `数字串作为原子单元词内不断开`() {
        // 红点：数字串被从中间折断，breaks 出现数字串内下标，本断言红。
        val decision = LineBreakPolicy.plan("123 4567", lineBudgetCells = 4f)
        assertTrue(decision is LineBreakDecision.Broken)
        val broken = decision as LineBreakDecision.Broken
        assertEquals(listOf(4), broken.breaks)
        assertFalse(broken.breaks.any { it in 1..2 })
        assertFalse(broken.breaks.any { it in 5..7 })
    }
}
