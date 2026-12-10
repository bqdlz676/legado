package io.legado.app.core.render

import io.legado.app.core.render.DropCapPlanner.DropCapConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DropCapPlanner] 首字下沉与首行缩进规划单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：标准下沉、占行数 2 / 3、占行越界拒绝、引号回退、标点回退、段首空白跳过与跳过量、
 * 空段 / 纯空白拒绝、非段首纯缩进、缩进宽度非法拒绝、幂等、绕排缩进等宽首字、全 / 半角格宽、
 * 连续两段、回退 / 拒绝分支携带原因。单测只写不跑，留 B 段云端 CI 执行。
 */
class DropCapPlannerTest {

    /** 构造段首段输入；行高给 1.5 格样例值，本状态机不折算行高。 */
    private fun para(text: String, isStart: Boolean = true): DropCapParagraph =
        DropCapParagraph(text = text, isParagraphStart = isStart, lineHeightCells = 1.5f)

    /** 取下沉分支；类型不符时强转即失败，等价类型断言。 */
    private fun dropped(state: DropCapState): DropCapState.DroppedCap =
        state as DropCapState.DroppedCap

    /** 取回退缩进分支；类型不符即失败。 */
    private fun fallback(state: DropCapState): DropCapState.FallbackIndent =
        state as DropCapState.FallbackIndent

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: DropCapState): DropCapState.Rejected =
        state as DropCapState.Rejected

    @Test
    fun `标准段首汉字下沉成立首字与剩余文本对齐`() {
        // 红点：首字取错、剩余文本多吞 / 漏字，本断言红。
        val state = DropCapPlanner.plan(para("山河壮丽，气象万千"))
        val dropped = dropped(state)
        assertEquals('山', dropped.dropChar)
        assertEquals(2, dropped.dropLines)
        assertEquals("河壮丽，气象万千", dropped.remainderText)
        assertEquals(0, dropped.skippedWhitespace)
    }

    @Test
    fun `占行数2下沉成立`() {
        val state = DropCapPlanner.plan(
            para("春眠不觉晓"),
            DropCapConfig(dropCapLines = 2, firstLineIndentChars = 2),
        )
        assertEquals(2, dropped(state).dropLines)
    }

    @Test
    fun `占行数3下沉成立`() {
        val state = DropCapPlanner.plan(
            para("处处闻啼鸟"),
            DropCapConfig(dropCapLines = 3, firstLineIndentChars = 2),
        )
        assertEquals(3, dropped(state).dropLines)
    }

    @Test
    fun `占行数1越界拒绝`() {
        val state = DropCapPlanner.plan(
            para("夜来风雨声"),
            DropCapConfig(dropCapLines = 1, firstLineIndentChars = 2),
        )
        val rejected = rejected(state)
        assertEquals(DropCapRejectReason.LINES_INVALID, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `占行数4越界拒绝`() {
        val state = DropCapPlanner.plan(
            para("花落知多少"),
            DropCapConfig(dropCapLines = 4, firstLineIndentChars = 2),
        )
        assertEquals(DropCapRejectReason.LINES_INVALID, rejected(state).reasonCode)
    }

    @Test
    fun `占行数0越界拒绝`() {
        val state = DropCapPlanner.plan(
            para("床前明月光"),
            DropCapConfig(dropCapLines = 0, firstLineIndentChars = 2),
        )
        assertEquals(DropCapRejectReason.LINES_INVALID, rejected(state).reasonCode)
    }

    @Test
    fun `首字为开引号回退缩进并记原因`() {
        val state = DropCapPlanner.plan(para("「空山新雨后」天气晚来秋"))
        val fallback = fallback(state)
        assertEquals(FallbackReason.HEAD_IS_QUOTE, fallback.reasonCode)
        assertTrue(fallback.reason.contains("引号"))
        assertEquals(2, fallback.firstLineIndentCells)
    }

    @Test
    fun `首字为闭引号回退缩进`() {
        val state = DropCapPlanner.plan(para("”话说分久必合"))
        assertEquals(FallbackReason.HEAD_IS_QUOTE, fallback(state).reasonCode)
    }

    @Test
    fun `首字为标点回退缩进并记原因`() {
        val state = DropCapPlanner.plan(para("，山雨欲来风满楼"))
        val fallback = fallback(state)
        assertEquals(FallbackReason.HEAD_IS_PUNCTUATION, fallback.reasonCode)
        assertTrue(fallback.reason.contains("标点"))
    }

    @Test
    fun `段首空白跳过并记录跳过量`() {
        val state = DropCapPlanner.plan(para("  山水有清音"))
        val dropped = dropped(state)
        assertEquals(2, dropped.skippedWhitespace)
        assertEquals('山', dropped.dropChar)
        assertEquals("水有清音", dropped.remainderText)
    }

    @Test
    fun `空段拒绝`() {
        val state = DropCapPlanner.plan(para(""))
        val rejected = rejected(state)
        assertEquals(DropCapRejectReason.EMPTY_PARAGRAPH, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `纯空白段拒绝`() {
        val state = DropCapPlanner.plan(para("   \t "))
        assertEquals(DropCapRejectReason.EMPTY_PARAGRAPH, rejected(state).reasonCode)
    }

    @Test
    fun `非段首段落只做纯缩进不下沉`() {
        val state = DropCapPlanner.plan(para("续接段正文", isStart = false))
        val plain = state as DropCapState.PlainIndent
        assertEquals(2, plain.firstLineIndentCells)
        assertTrue(plain.note.isNotBlank())
        assertFalse(state is DropCapState.DroppedCap)
    }

    @Test
    fun `缩进宽度为负拒绝`() {
        val state = DropCapPlanner.plan(
            para("负宽缩进段"),
            DropCapConfig(dropCapLines = 2, firstLineIndentChars = -1),
        )
        val rejected = rejected(state)
        assertEquals(DropCapRejectReason.INDENT_WIDTH_INVALID, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `同输入重复规划结果幂等`() {
        val paragraph = para("明月松间照，清泉石上流")
        val first = DropCapPlanner.planWithEvents(paragraph)
        val second = DropCapPlanner.planWithEvents(paragraph)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
        assertEquals(first.state, DropCapPlanner.plan(paragraph))
    }

    @Test
    fun `全角首字绕排缩进整格`() {
        val state = DropCapPlanner.plan(para("漢字开篇"))
        val dropped = dropped(state)
        assertEquals('漢', dropped.dropChar)
        assertEquals(DropCapThresholds.FULL_WIDTH_CELLS, dropped.wrapIndentCells, 0f)
    }

    @Test
    fun `半角首字绕排缩进半格`() {
        val state = DropCapPlanner.plan(para("Apple 落霞"))
        val dropped = dropped(state)
        assertEquals('A', dropped.dropChar)
        assertEquals(DropCapThresholds.HALF_WIDTH_CELLS, dropped.wrapIndentCells, 0f)
    }

    @Test
    fun `连续两段独立规划互不串扰`() {
        val first = DropCapPlanner.plan(para("第一段落开篇"))
        val second = DropCapPlanner.plan(para("第二段落续接", isStart = false))
        assertTrue(first is DropCapState.DroppedCap)
        assertTrue(second is DropCapState.PlainIndent)
        assertEquals('第', dropped(first).dropChar)
    }

    @Test
    fun `回退分支携带跳过量与缩进宽`() {
        val state = DropCapPlanner.plan(para("  「引号领起"))
        val fallback = fallback(state)
        assertEquals(2, fallback.skippedWhitespace)
        assertEquals(2, fallback.firstLineIndentCells)
        assertEquals(FallbackReason.HEAD_IS_QUOTE, fallback.reasonCode)
    }

    @Test
    fun `跳空后无正文按空段拒绝并记跳过量`() {
        val state = DropCapPlanner.plan(para("   "))
        val rejected = rejected(state)
        assertEquals(DropCapRejectReason.EMPTY_PARAGRAPH, rejected.reasonCode)
        assertTrue(rejected.skippedWhitespace >= 0)
    }

    @Test
    fun `事件序列以落定事件收尾`() {
        val outcome = DropCapPlanner.planWithEvents(para("江畔何人初见月"))
        assertTrue(outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue(last is DropCapEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as DropCapEvent.DecisionRecorded).state)
    }

    @Test
    fun `占行数非法拒绝原因回源到实测取值`() {
        val state = DropCapPlanner.plan(
            para("越界占行段"),
            DropCapConfig(dropCapLines = 5, firstLineIndentChars = 2),
        )
        val rejected = rejected(state)
        assertEquals(DropCapRejectReason.LINES_INVALID, rejected.reasonCode)
        assertTrue(rejected.reason.contains("5"))
        assertTrue(rejected.reason.isNotBlank())
    }
}
