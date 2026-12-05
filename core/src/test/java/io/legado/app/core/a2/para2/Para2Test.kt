package io.legado.app.core.a2.para2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * para2 三件（ParagraphKernel2 / Model / ParaStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：多空行合并、首行 / 悬挂 / 混合缩进判定、段间空行规范、
 * 软换行判定；空白入参 INVALID；超限 CLAMPED。偏移给具体下标，缩进数给具体值。
 */
class Para2Test {

    /** 正例：两段以一个空行分隔，两块、无多余空行合并、无软换行，PLAIN。 */
    @Test
    fun twoBlocksSeparatedByBlank() {
        val report = ParagraphKernel2.normalize("甲。\n\n乙。")
        assertEquals(2, report.blocks.size)
        assertEquals(0, report.blankMerged)
        assertEquals(0, report.softWrapCount)
        assertEquals("甲。", report.blocks[0].lines[0].text)
        assertEquals(0, report.blocks[0].lines[0].rawStart)
        assertEquals(2, report.blocks[0].lines[0].rawEnd)
        assertEquals("乙。", report.blocks[1].lines[0].text)
        assertEquals(4, report.blocks[1].lines[0].rawStart)
        assertEquals(6, report.blocks[1].lines[0].rawEnd)
        assertEquals(IndentKind2.NONE, report.blocks[0].indent)
        assertEquals(ParaMark2.PLAIN, report.mark)
    }

    /** 多空行合并：三个连续空行合并为一个分隔，多余 2 行计入 blankMerged。 */
    @Test
    fun multipleBlankLinesMerged() {
        val report = ParagraphKernel2.normalize("甲。\n\n\n\n乙。")
        assertEquals(2, report.blocks.size)
        assertEquals(2, report.blankMerged)
        assertEquals(0, report.softWrapCount)
    }

    /** 首行缩进：首行 2 空格、次行顶格，判定 FIRST_LINE。 */
    @Test
    fun firstLineIndent() {
        val report = ParagraphKernel2.normalize("  首行缩进\n第二行无缩")
        assertEquals(1, report.blocks.size)
        assertEquals(IndentKind2.FIRST_LINE, report.blocks[0].indent)
        assertEquals(2, report.blocks[0].lines[0].leadingWhitespace)
        assertEquals(0, report.blocks[0].lines[1].leadingWhitespace)
        assertEquals(1, report.softWrapCount)
    }

    /** 悬挂缩进：首行顶格、次行 2 空格，判定 HANGING。 */
    @Test
    fun hangingIndent() {
        val report = ParagraphKernel2.normalize("首行无缩\n  次行缩进")
        assertEquals(1, report.blocks.size)
        assertEquals(IndentKind2.HANGING, report.blocks[0].indent)
        assertEquals(0, report.blocks[0].lines[0].leadingWhitespace)
        assertEquals(2, report.blocks[0].lines[1].leadingWhitespace)
    }

    /** 顶格：各行均无缩进，判定 NONE；同块两行记一条软换行。 */
    @Test
    fun noneIndent() {
        val report = ParagraphKernel2.normalize("第一行\n第二行")
        assertEquals(1, report.blocks.size)
        assertEquals(IndentKind2.NONE, report.blocks[0].indent)
        assertEquals(1, report.softWrapCount)
        assertEquals(false, report.blocks[0].lines[0].softBreak)
        assertTrue(report.blocks[0].lines[1].softBreak)
    }

    /** 软换行：一块三行，段内接续两条软换行。 */
    @Test
    fun softWrapCount() {
        val report = ParagraphKernel2.normalize("行一\n行二\n行三")
        assertEquals(1, report.blocks.size)
        assertEquals(3, report.blocks[0].lines.size)
        assertEquals(2, report.softWrapCount)
        assertEquals("行一\n行二\n行三", report.blocks[0].text)
    }

    /** 行首空白计数具体值：首行 2、次行 1，规则不一致判 MIXED。 */
    @Test
    fun leadingWhitespaceConcrete() {
        val report = ParagraphKernel2.normalize("  行一\n 行二")
        val block = report.blocks[0]
        assertEquals(2, block.lines[0].leadingWhitespace)
        assertEquals(1, block.lines[1].leadingWhitespace)
        assertEquals(IndentKind2.MIXED, block.indent)
        assertEquals(ParaMark2.ASSUMED, report.mark)
    }

    /** 非法：空串返回空块 INVALID。 */
    @Test
    fun emptySourceInvalid() {
        val report = ParagraphKernel2.normalize("")
        assertTrue(report.blocks.isEmpty())
        assertEquals(ParaMark2.INVALID, report.mark)
    }

    /** 非法：纯空白串返回空块 INVALID。 */
    @Test
    fun blankSourceInvalid() {
        val report = ParagraphKernel2.normalize("  \t\n ")
        assertTrue(report.blocks.isEmpty())
        assertEquals(ParaMark2.INVALID, report.mark)
    }

    /** 正例：无空行分隔的独一段落，一块、无空行合并、无软换行。 */
    @Test
    fun singleBlockNoSeparator() {
        val report = ParagraphKernel2.normalize("独一段")
        assertEquals(1, report.blocks.size)
        assertEquals(0, report.blankMerged)
        assertEquals(0, report.softWrapCount)
        assertEquals("独一段", report.blocks[0].text)
    }

    /** 推定：三行缩进 2 / 0 / 3 不一致，判 MIXED，回执 ASSUMED。 */
    @Test
    fun mixedIndentAssumed() {
        val report = ParagraphKernel2.normalize("  行一\n行二\n   行三")
        assertEquals(1, report.blocks.size)
        assertEquals(IndentKind2.MIXED, report.blocks[0].indent)
        assertEquals(ParaMark2.ASSUMED, report.mark)
    }

    /** 段尾空行收拢：段尾两个空行计入 blankMerged，不产生空块。 */
    @Test
    fun trailingBlanksMerged() {
        val report = ParagraphKernel2.normalize("甲。\n\n")
        assertEquals(1, report.blocks.size)
        assertEquals(2, report.blankMerged)
        assertEquals(0, report.softWrapCount)
    }

    /** 边界：CRLF 行尾收拢为 LF 口径，两段正常切块。 */
    @Test
    fun crlfNormalized() {
        val report = ParagraphKernel2.normalize("甲。\r\n\r\n乙。")
        assertEquals(2, report.blocks.size)
        assertEquals("甲。", report.blocks[0].text)
        assertEquals("乙。", report.blocks[1].text)
    }

    /** 钳制：三块超 maxBlocks=2，只保留前两块，CLAMPED。 */
    @Test
    fun clampedMaxBlocks() {
        val report = ParagraphKernel2.normalize("甲。\n\n乙。\n\n丙。", maxBlocks = 2)
        assertEquals(2, report.blocks.size)
        assertEquals(ParaMark2.CLAMPED, report.mark)
    }

    /** 统计快照三态分桶对账：PLAIN 1、ASSUMED 1、INVALID 1、CLAMPED 1。 */
    @Test
    fun snapshotBuckets() {
        val recorder = ParaStats2Recorder()
        recorder.recordNormalize(ParagraphKernel2.normalize("甲。\n\n乙。"))
        recorder.recordNormalize(ParagraphKernel2.normalize("  行一\n行二\n   行三"))
        recorder.recordNormalize(ParagraphKernel2.normalize(""))
        recorder.recordNormalize(ParagraphKernel2.normalize("甲。\n\n乙。\n\n丙。", maxBlocks = 2))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(5, snap.blockCount)
        assertEquals(7, snap.lineCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, ParaStats2.Empty.invalidCount)
    }
}
