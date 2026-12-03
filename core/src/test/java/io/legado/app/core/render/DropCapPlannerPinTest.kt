package io.legado.app.core.render

import io.legado.app.core.render.DropCapPlanner.DropCapConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DropCapPlanner] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [DropCapPlannerTest] 已覆盖下沉成立、引号 / 标点回退、占行越界与空段拒绝；
 * 本件只对既有测试未显式钉住的零缩进边界、数字首字分类、半角标点、跳空事件与自定义缩进
 * 口径补回归钉住。沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。
 * 每条断言注释回源到被 pin 的源码行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/DropCapPlanner.kt
 *  - core/src/main/java/io/legado/app/core/render/DropCapState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPinDropCapPlannerTest {

    /** 构造段首段输入；行高给 1.5 格样例值，本状态机不折算行高。 */
    private fun para(text: String, isStart: Boolean = true): DropCapParagraph =
        DropCapParagraph(text = text, isParagraphStart = isStart, lineHeightCells = 1.5f)

    /** 取下沉分支；类型不符即失败，等价类型断言。 */
    private fun dropped(state: DropCapState): DropCapState.DroppedCap =
        state as DropCapState.DroppedCap

    /** 取回退缩进分支；类型不符即失败。 */
    private fun fallback(state: DropCapState): DropCapState.FallbackIndent =
        state as DropCapState.FallbackIndent

    @Test
    fun `缩进字数为零规格合法不拒绝`() {
        // 被 pin：缩进宽度闸 DropCapPlanner.kt:97-105（仅负值拒绝，零宽放行由上层另行裁决）。
        val state = DropCapPlanner.plan(
            para("山河壮丽"),
            DropCapConfig(dropCapLines = 2, firstLineIndentChars = 0),
        )
        val dropped = dropped(state)
        assertEquals('山', dropped.dropChar)
        assertEquals(2, dropped.dropLines)
    }

    @Test
    fun `数字首字归实义字符下沉并按半格缩进`() {
        // 被 pin：首字分类兜底 LETTER DropCapPlanner.kt:209；首字格宽 DropCapPlanner.kt:213-215；
        // 半角常量 DropCapState.kt:34 HALF_WIDTH_CELLS = 0.5。
        val state = DropCapPlanner.plan(para("300 勇士"))
        val dropped = dropped(state)
        assertEquals('3', dropped.dropChar)
        assertEquals(DropCapThresholds.HALF_WIDTH_CELLS, dropped.wrapIndentCells, 1e-6f)
        assertEquals("00 勇士", dropped.remainderText)
    }

    @Test
    fun `半角标点首字回退缩进`() {
        // 被 pin：半角 ASCII 标点集 DropCapPlanner.kt:54-58；标点回退分支 DropCapPlanner.kt:167-176。
        val state = DropCapPlanner.plan(para("-山雨欲来风满楼"))
        val fallback = fallback(state)
        assertEquals(FallbackReason.HEAD_IS_PUNCTUATION, fallback.reasonCode)
        assertTrue(fallback.reason.isNotBlank())
    }

    @Test
    fun `段首跳空白事件如实记录跳过量`() {
        // 被 pin：段首跳空白循环 DropCapPlanner.kt:133-137；跳空事件 DropCapPlanner.kt:138-140。
        val outcome = DropCapPlanner.planWithEvents(para("  山水有清音"))
        val skipped = outcome.events.filterIsInstance<DropCapEvent.WhitespaceSkipped>()
        assertEquals(1, skipped.size)
        assertEquals(2, skipped.first().count)
        val dropped = dropped(outcome.state)
        assertEquals('山', dropped.dropChar)
        assertEquals(2, dropped.skippedWhitespace)
    }

    @Test
    fun `回退缩进格宽跟随注入的缩进规格`() {
        // 被 pin：回退分支回带缩进宽 DropCapPlanner.kt:162；规格注入 DropCapPlanner.kt:20-23。
        val state = DropCapPlanner.plan(
            para("「引号领起的句子」"),
            DropCapConfig(dropCapLines = 2, firstLineIndentChars = 3),
        )
        val fallback = fallback(state)
        assertEquals(FallbackReason.HEAD_IS_QUOTE, fallback.reasonCode)
        assertEquals(3, fallback.firstLineIndentCells)
    }

    @Test
    fun `闭引号首字按引号族回退缩进`() {
        // 被 pin：闭引号集 DropCapPlanner.kt:45；引号回退分支 DropCapPlanner.kt:157。
        val state = DropCapPlanner.plan(para("》话说分久必合"))
        val fallback = fallback(state)
        assertEquals(FallbackReason.HEAD_IS_QUOTE, fallback.reasonCode)
        assertTrue(fallback.reason.contains("引号"))
    }

    @Test
    fun `跳空后首字与剩余文本逐字对齐`() {
        // 被 pin：下沉成立输出 DropCapPlanner.kt:191-199；剩余文本截取 DropCapPlanner.kt:192。
        val state = DropCapPlanner.plan(para("  Apple 落霞"))
        val dropped = dropped(state)
        assertEquals(2, dropped.skippedWhitespace)
        assertEquals('A', dropped.dropChar)
        assertEquals("pple 落霞", dropped.remainderText)
        assertEquals(DropCapThresholds.HALF_WIDTH_CELLS, dropped.wrapIndentCells, 1e-6f)
    }
}
