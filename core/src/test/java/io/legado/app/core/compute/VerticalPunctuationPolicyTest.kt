package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VerticalPunctuationPolicy] 竖排标点压缩策略单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：句读悬挂记 0 格、括注半格压缩、连续标点第二个起合并、
 * 避头 / 避尾 / 非法行宽 / 超长串走 Rejected 且保留决策位；每条用例标注「改坏哪条规则会让它红」。
 */
class VerticalPunctuationPolicyTest {

    private fun reasonOf(decision: CharDecision): String = when (decision) {
        is CharDecision.Compressed -> decision.reason
        is CharDecision.Suspended -> decision.reason
        is CharDecision.Rejected -> decision.reason
        is CharDecision.Placed -> ""
    }

    private fun assertReasonNonBlank(decision: CharDecision) {
        // 红点：压缩 / 悬挂 / 拒绝分支把理由写成空串，本断言红；理由是上层回排与日志的唯一依据。
        assertTrue(reasonOf(decision).isNotBlank())
    }

    @Test
    fun `单句读在宽松行宽下落位占整格不压缩`() {
        // 红点：句读被默认压成半格 / 悬挂，或整格预算被改丢，断言会红。
        val plan = VerticalPunctuationPolicy.plan("山高月小。", lineCapacityCells = 10)
        val period = plan.decisions.last()
        assertTrue(period is CharDecision.Placed)
        assertEquals(VerticalPunctuationPolicy.NORMAL_GRID_CELLS, (period as CharDecision.Placed).gridCells, 0f)
    }

    @Test
    fun `行满后句读悬挂到行框外不占行内格`() {
        // 红点：句读被折到下行，或悬挂仍记整格把行宽撑折，断言会红。
        val plan = VerticalPunctuationPolicy.plan("甲乙丙。", lineCapacityCells = 3)
        val period = plan.decisions.last()
        assertTrue(period is CharDecision.Suspended)
        assertEquals(VerticalPunctuationPolicy.SUSPENDED_INLINE_CELLS, (period as CharDecision.Suspended).inlineCells, 0f)
        assertReasonNonBlank(period)
    }

    @Test
    fun `连续标点第二个起合并压缩半格并记录省下格数`() {
        // 红点：叠用标点各占整格，或合并阈值 / 半格预算被改丢，断言会红。
        val plan = VerticalPunctuationPolicy.plan("好极了！！！", lineCapacityCells = 10)
        val firstMark = plan.decisions[3]
        val secondMark = plan.decisions[4]
        val thirdMark = plan.decisions[5]
        assertTrue(firstMark is CharDecision.Placed)
        assertTrue(secondMark is CharDecision.Compressed)
        assertTrue(thirdMark is CharDecision.Compressed)
        assertEquals(VerticalPunctuationPolicy.MERGED_PUNCT_CELLS, (secondMark as CharDecision.Compressed).gridCells, 0f)
        assertEquals(VerticalPunctuationPolicy.NORMAL_GRID_CELLS - VerticalPunctuationPolicy.MERGED_PUNCT_CELLS, secondMark.savedCells, 0f)
        assertReasonNonBlank(secondMark)
    }

    @Test
    fun `括注开闭括号按半格压缩落位`() {
        // 红点：括号按整格排，或半格压缩预算被改丢，断言会红。
        val plan = VerticalPunctuationPolicy.plan("（子曰）", lineCapacityCells = 10)
        val openBracket = plan.decisions.first()
        val closeBracket = plan.decisions.last()
        assertTrue(openBracket is CharDecision.Compressed)
        assertTrue(closeBracket is CharDecision.Compressed)
        assertEquals(VerticalPunctuationPolicy.BRACKET_COMPRESSED_CELLS, (openBracket as CharDecision.Compressed).gridCells, 0f)
        assertEquals(VerticalPunctuationPolicy.BRACKET_COMPRESSED_CELLS, (closeBracket as CharDecision.Compressed).gridCells, 0f)
        assertReasonNonBlank(openBracket)
        assertReasonNonBlank(closeBracket)
    }

    @Test
    fun `闭括号折到行首触发避头拒绝并保留决策位`() {
        // 红点：闭括号被兜底放到行首，或拒绝分支丢字符（决策位缺失），断言会红。
        // 口径拍板：行宽 1 格使前三字各占一行，闭括号放不下当前行即折下行首，触发避头拒绝；
        // 决策序列与原文逐字对齐，长度 = 原文 5 字（原断言 6 为逐字对齐笔误）。
        val plan = VerticalPunctuationPolicy.plan("甲乙丙」丁", lineCapacityCells = 1)
        val closeBracket = plan.decisions[3]
        assertTrue(closeBracket is CharDecision.Rejected)
        assertTrue((closeBracket as CharDecision.Rejected).reason.contains("行首避头"))
        assertEquals(5, plan.decisions.size)
    }

    @Test
    fun `开括号占满行尾触发避尾拒绝并保留决策位`() {
        // 红点：开括号被兜底留在行尾，或避尾禁则分支缺失，断言会红。
        val plan = VerticalPunctuationPolicy.plan("甲乙（丁", lineCapacityCells = 2)
        val openBracket = plan.decisions[2]
        assertTrue(openBracket is CharDecision.Rejected)
        assertTrue((openBracket as CharDecision.Rejected).reason.contains("行尾避尾"))
        assertEquals(4, plan.decisions.size)
    }

    @Test
    fun `无标点文本全部普通落位不压缩不悬挂不拒绝`() {
        // 红点：普通字符被误判标点进入压缩 / 悬挂分支，断言会红。
        val plan = VerticalPunctuationPolicy.plan("天地玄黄", lineCapacityCells = 4)
        assertEquals(4, plan.decisions.size)
        plan.decisions.forEach { decision ->
            assertTrue(decision is CharDecision.Placed)
            assertEquals(VerticalPunctuationPolicy.NORMAL_GRID_CELLS, (decision as CharDecision.Placed).gridCells, 0f)
        }
    }

    @Test
    fun `空文本出空决策序列不抛异常不兜底`() {
        // 红点：空串被兜底成占位决策或抛异常，断言会红。
        val plan = VerticalPunctuationPolicy.plan("", lineCapacityCells = 10)
        assertTrue(plan.decisions.isEmpty())
        assertTrue(plan.lineBreakIndices.isEmpty())
    }

    @Test
    fun `超长标点串超出上限收拒绝不静默裁尾`() {
        // 红点：多出的标点被静默丢弃 / 截断，或上限常量未参与判定，断言会红。
        val plan = VerticalPunctuationPolicy.plan("！！！！！", lineCapacityCells = 10)
        assertEquals(5, plan.decisions.size)
        val overflow = plan.decisions.last()
        assertTrue(overflow is CharDecision.Rejected)
        assertTrue((overflow as CharDecision.Rejected).reason.contains("超长标点串"))
    }

    @Test
    fun `非法行宽非正数全部拒绝并给原因`() {
        // 红点：非法行宽被 clamp 成 0 宽后排版，或返回 null / 空序列吞掉字符，断言会红。
        val zeroWidth = VerticalPunctuationPolicy.plan("甲乙", lineCapacityCells = 0)
        val negativeWidth = VerticalPunctuationPolicy.plan("甲乙", lineCapacityCells = -1)
        listOf(zeroWidth, negativeWidth).forEach { plan ->
            assertEquals(2, plan.decisions.size)
            plan.decisions.forEach { decision ->
                assertTrue(decision is CharDecision.Rejected)
                assertTrue((decision as CharDecision.Rejected).reason.contains("非法行宽"))
            }
        }
    }

    @Test
    fun `决策序列下标与原文逐字对齐不跳号不丢字符`() {
        // 红点：Rejected / 压缩分支改写或跳过原文下标，上层按决策位回源时错位，断言会红。
        val text = "（诗）云：「山高！」"
        val plan = VerticalPunctuationPolicy.plan(text, lineCapacityCells = 6)
        assertEquals(text.length, plan.decisions.size)
        plan.decisions.forEachIndexed { expectedIndex, decision ->
            assertEquals(expectedIndex, decision.index)
            assertEquals(text[expectedIndex], decision.char)
        }
        assertFalse(plan.decisions.any { it is CharDecision.Rejected && it.reason.isBlank() })
    }
}
