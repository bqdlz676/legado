package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.Fitted
import io.legado.app.core.quote.QuoteExcerptLineCut
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedCharCapNonPositive
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedEllipsisConflict
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedEmptyLines
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedLineCapOutOfRange
import io.legado.app.core.quote.QuoteExcerptLineState.QuoteExcerptLineOutcome.RejectedVisibleLinesNonPositive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteExcerptLineFitter] 摘录卡行数取舍单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：行序取前 N 行、省略整行数 = 总行数 − 保留行数、记号落末保留行、
 * 行内截断计数记末保留行、五类拒绝分支各自封闭、恰好占满判 exactFit、同输入幂等；每条用例
 * 标注「改坏哪条生产规则会让它红」。
 */
class QuoteExcerptLineFitterTest {

    /** 夹具快捷取舍；默认行宽额度 10 码元，记号沿用 [SHARE_ELLIPSIS]。 */
    private fun fit(
        lines: List<String>,
        visibleLineCap: Int = 3,
        maxCharsPerLine: Int? = 10,
        ellipsis: String = SHARE_ELLIPSIS,
    ): QuoteExcerptLineOutcome = QuoteExcerptLineFitter.fit(
        lines = lines,
        visibleLineCap = visibleLineCap,
        maxCharsPerLine = maxCharsPerLine,
        ellipsis = ellipsis,
    )

    /** 夹具：取落位快照；非 Fitted 态直接失败并带出拒绝原因。 */
    private fun fitted(outcome: QuoteExcerptLineOutcome): QuoteExcerptLineFit =
        (outcome as? Fitted)?.fit ?: error("期望 Fitted，实得 $outcome")

    @Test
    fun `全显无省略时记 exactFit 且记号截断均为 None`() {
        // 红点：可容纳行被误判省略，或全显态仍挂记号 / 截断计数。
        val fit = fitted(fit(lines = listOf("甲", "乙", "丙")))
        assertEquals(3, fit.totalLines)
        assertEquals(3, fit.keptCount)
        assertEquals(0, fit.omittedLineCount)
        assertTrue(fit.ellipsis is QuoteExcerptEllipsisPlacement.None)
        assertTrue(fit.lastLineCut is QuoteExcerptLineCut.None)
        assertTrue(fit.exactFit)
    }

    @Test
    fun `行数恰好等于可见上限仍判定全显`() {
        // 红点：边界相等被误判截行（≤ 上限即全显，含相等）。
        val fit = fitted(fit(lines = listOf("一", "二", "三"), visibleLineCap = 3))
        assertEquals(3, fit.keptCount)
        assertEquals(0, fit.omittedLineCount)
        assertTrue(fit.exactFit)
    }

    @Test
    fun `超出行数上限时保留前 N 行并在末行落省略记号`() {
        // 红点：保留行多于上限，或记号落错行 / 省略行数对账不平。
        val fit = fitted(fit(lines = listOf("一", "二", "三", "四", "五"), visibleLineCap = 3))
        assertEquals(5, fit.totalLines)
        assertEquals(3, fit.keptCount)
        assertEquals(2, fit.omittedLineCount)
        assertEquals(listOf("一", "二", "三…"), fit.keptLines)
        val placement = fit.ellipsis as QuoteExcerptEllipsisPlacement.AppendedToKeptLine
        assertEquals(2, placement.lineIndex)
        assertEquals(2, placement.omittedLinesAfter)
        assertFalse(fit.exactFit)
    }

    @Test
    fun `末行超字符上限时记保留码元数与挤掉码元数`() {
        // 红点：截断计数错位、切口超出额度，或挤掉码元数对账不平。
        val longLine = "一二三四五六七八九十十一"
        val fit = fitted(fit(lines = listOf(longLine), visibleLineCap = 1, maxCharsPerLine = 6))
        val cut = fit.lastLineCut as QuoteExcerptLineCut.Cut
        assertEquals(5, cut.retainedChars)
        assertEquals(7, cut.droppedChars)
        assertTrue(cut.ellipsisAppended)
        assertEquals("一二三四五…", fit.keptLines.single())
    }

    @Test
    fun `行数超预算且末行已带截断记号时记号不重复追加`() {
        // 红点：行内截断记号被行数预算二次追加，末行出现双省略号。
        val longLine = "一二三四五六七八九十十一"
        val fit = fitted(
            fit(
                lines = listOf("短甲", "短乙", longLine, "额外一行"),
                visibleLineCap = 3,
                maxCharsPerLine = 6,
            ),
        )
        assertEquals(1, fit.omittedLineCount)
        assertEquals("一二三四五…", fit.keptLines[2])
        assertFalse(fit.keptLines[2].endsWith("……"))
        val placement = fit.ellipsis as QuoteExcerptEllipsisPlacement.AppendedToKeptLine
        assertEquals(2, placement.lineIndex)
    }

    @Test
    fun `拒绝：逐行文本为空列表`() {
        // 红点：空列表走 Fitted 空快照，或抛异常代替封闭拒绝分支。
        val outcome = fit(lines = emptyList())
        assertTrue(outcome is RejectedEmptyLines)
    }

    @Test
    fun `拒绝：可见行数上限为零`() {
        // 红点：零上限被当作全显或兜底成默认行数。
        val outcome = fit(lines = listOf("甲"), visibleLineCap = 0)
        val rejected = outcome as RejectedVisibleLinesNonPositive
        assertEquals(0, rejected.visibleLineCap)
    }

    @Test
    fun `拒绝：可见行数上限为负`() {
        // 红点：负上限被静默钳到默认值，未走封闭拒绝态。
        val outcome = fit(lines = listOf("甲"), visibleLineCap = -2)
        val rejected = outcome as RejectedVisibleLinesNonPositive
        assertEquals(-2, rejected.visibleLineCap)
    }

    @Test
    fun `拒绝：可见行数上限超硬守卫`() {
        // 红点：超硬守卫仍在窗内静默截行，未整单拒绝。
        val outcome = fit(lines = listOf("甲"), visibleLineCap = QuoteExcerptLineState.MAX_VISIBLE_LINES + 1)
        val rejected = outcome as RejectedLineCapOutOfRange
        assertEquals(QuoteExcerptLineState.MAX_VISIBLE_LINES + 1, rejected.requested)
        assertEquals(QuoteExcerptLineState.MAX_VISIBLE_LINES, rejected.limit)
    }

    @Test
    fun `拒绝：单行字符上限为零`() {
        // 红点：零行宽额度被兜底成默认额度，未走封闭拒绝态。
        val outcome = fit(lines = listOf("甲"), maxCharsPerLine = 0)
        val rejected = outcome as RejectedCharCapNonPositive
        assertEquals(0, rejected.charCap)
    }

    @Test
    fun `拒绝：单行字符上限为负`() {
        // 红点：负行宽额度被静默钳位，未走封闭拒绝态。
        val outcome = fit(lines = listOf("甲"), maxCharsPerLine = -3)
        val rejected = outcome as RejectedCharCapNonPositive
        assertEquals(-3, rejected.charCap)
    }

    @Test
    fun `拒绝：省略记号为空串`() {
        // 红点：空记号被静默当无记号处理，未走冲突拒绝态。
        val outcome = fit(lines = listOf("甲", "乙"), ellipsis = "")
        assertTrue(outcome is RejectedEllipsisConflict)
    }

    @Test
    fun `冲突：末行占满行宽且有超出行时记号无处落位`() {
        // 红点：末行已满额仍强塞记号导致超行宽，或静默丢掉省略提示。
        val outcome = fit(lines = listOf("123456", "乙"), visibleLineCap = 1, maxCharsPerLine = 6)
        assertTrue(outcome is RejectedEllipsisConflict)
    }

    @Test
    fun `冲突：行宽额度放不下省略记号`() {
        // 红点：额度小于记号长度时强切出空保留串，或静默省略记号。
        val outcome = fit(lines = listOf("甲乙"), visibleLineCap = 1, maxCharsPerLine = 1)
        assertTrue(outcome is RejectedEllipsisConflict)
    }

    @Test
    fun `未给行宽额度时长行不截断原样保留`() {
        // 红点：传 null 行宽额度仍按默认值截行，截断口径被偷偷启用。
        val longLine = "一二三四五六七八九十十一"
        val fit = fitted(fit(lines = listOf(longLine), visibleLineCap = 1, maxCharsPerLine = null))
        assertEquals(longLine, fit.keptLines.single())
        assertTrue(fit.lastLineCut is QuoteExcerptLineCut.None)
        assertTrue(fit.exactFit)
    }

    @Test
    fun `同输入两次取舍逐项一致（幂等）`() {
        // 红点：结果依赖遍历序或外部状态，两次调用保留行 / 省略计数不一致。
        val lines = listOf("一", "二", "三", "四", "五")
        val first = fitted(fit(lines = lines, visibleLineCap = 3))
        val second = fitted(fit(lines = lines, visibleLineCap = 3))
        assertEquals(first.keptLines, second.keptLines)
        assertEquals(first.omittedLineCount, second.omittedLineCount)
        assertEquals(first.lastLineCut, second.lastLineCut)
    }

    @Test
    fun `空行参与行数计数并按原序保留`() {
        // 红点：空行被过滤不计入行预算，导致可见行数多算一行。
        val fit = fitted(fit(lines = listOf("甲", "", "丙", "丁"), visibleLineCap = 3))
        assertEquals(listOf("甲", "", "丙…"), fit.keptLines)
        assertEquals(1, fit.omittedLineCount)
    }

    @Test
    fun `单行不超字符上限时截断计数为 None`() {
        // 红点：未超长行被误判截断，或 Cut 计数挂到未超长行上。
        val fit = fitted(fit(lines = listOf("甲乙"), visibleLineCap = 2, maxCharsPerLine = 10))
        assertTrue(fit.lastLineCut is QuoteExcerptLineCut.None)
        assertTrue(fit.exactFit)
    }

    @Test
    fun `省略整行数等于总行数减保留行数`() {
        // 红点：省略行数与保留行数对账不平，或被省略行混入保留序列。
        val fit = fitted(fit(lines = listOf("一", "二", "三", "四", "五", "六"), visibleLineCap = 2))
        assertEquals(6, fit.totalLines)
        assertEquals(2, fit.keptCount)
        assertEquals(4, fit.omittedLineCount)
        assertEquals(fit.totalLines - fit.keptCount, fit.omittedLineCount)
    }
}
