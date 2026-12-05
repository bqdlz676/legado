package io.legado.app.core.a2.align2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * align2 三件（Aligner2 / Width2 / AlignStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：分隔符按一致性识别；不齐行补齐；全空列裁剪；
 * 空白格向上继承合并并记 ASSUMED；左 / 中 / 右补白；空输入与无稳定列判 INVALID；
 * 统计分项对账。
 */
class Align2Test {

    /** 正常：逗号分隔两行字段数一致，识别为 COMMA，一致性满分。 */
    @Test
    fun detectDelimiterComma() {
        val guess = Aligner2.detectDelimiter(listOf("a,b,c", "d,e,f"))
        assertEquals(DelimKind2.COMMA, guess.kind)
        assertEquals(1.0, guess.consistency, 1e-9)
        assertEquals(Mark2.PLAIN, guess.mark)
    }

    /** 正常：竖线分隔识别为 PIPE。 */
    @Test
    fun detectDelimiterPipe() {
        val guess = Aligner2.detectDelimiter(listOf("a|b|c", "d|e|f"))
        assertEquals(DelimKind2.PIPE, guess.kind)
        assertEquals(1.0, guess.consistency, 1e-9)
    }

    /** 正常：制表符分隔识别为 TAB。 */
    @Test
    fun detectDelimiterTab() {
        val guess = Aligner2.detectDelimiter(listOf("a\tb\tc", "d\te\tf"))
        assertEquals(DelimKind2.TAB, guess.kind)
    }

    /** 正常：两空格以上分隔识别为 MULTI_SPACE。 */
    @Test
    fun detectDelimiterMultiSpace() {
        val guess = Aligner2.detectDelimiter(listOf("a  b  c", "d  e  f"))
        assertEquals(DelimKind2.MULTI_SPACE, guess.kind)
    }

    /** 正常：两列两行普通矩阵，列宽按显示宽度测算，全 PLAIN。 */
    @Test
    fun alignPlainTwoColumns() {
        val table = Aligner2.align(listOf(listOf("姓名", "年龄"), listOf("李白", "30")))
        assertEquals(2, table.rows.size)
        assertEquals(listOf(2, 2), table.columnWidths)
        assertEquals(0, table.trimmedEmptyColumns)
        assertEquals(0, table.mergedVertical)
        assertEquals(Mark2.PLAIN, table.mark)
    }

    /** 边界：短行补齐到最大列数，缺格落空白。 */
    @Test
    fun alignRaggedRowsPadded() {
        val table = Aligner2.align(listOf(listOf("a", "b"), listOf("c")))
        assertEquals(2, table.columnWidths.size)
        assertEquals("", table.rows[1][1].text)
    }

    /** 正常：整列全空被裁剪，剔除列数留痕。 */
    @Test
    fun trimEmptyColumn() {
        val table = Aligner2.align(listOf(listOf("a", "", "x"), listOf("b", "", "y")))
        assertEquals(2, table.columnWidths.size)
        assertEquals(1, table.trimmedEmptyColumns)
        assertEquals("a", table.rows[0][0].text)
        assertEquals("x", table.rows[0][1].text)
    }

    /** 正常：空白格向上继承上方同列内容，跨行跨度 2，记 ASSUMED。 */
    @Test
    fun mergeBlankUpInheritsAbove() {
        val table = Aligner2.align(listOf(listOf("甲", "x"), listOf("", "y")))
        assertEquals(1, table.mergedVertical)
        val inherited = table.rows[1][0]
        assertEquals("甲", inherited.text)
        assertEquals(2, inherited.spanRows)
        assertEquals(Mark2.ASSUMED, inherited.mark)
        assertEquals(Mark2.PLAIN, table.rows[1][1].mark)
    }

    /** 正常：左对齐补白落在右侧。 */
    @Test
    fun renderLeftPadding() {
        val table = Aligner2.align(listOf(listOf("a", "bb"), listOf("ccc", "d")))
        val lines = Aligner2.render(table, AlignStyle2.LEFT)
        assertEquals("a  bb", lines[0])
        assertEquals("ccc d", lines[1])
    }

    /** 正常：右对齐补白落在左侧。 */
    @Test
    fun renderRightAlign() {
        val table = Aligner2.align(listOf(listOf("a", "bb"), listOf("ccc", "d")))
        val lines = Aligner2.render(table, AlignStyle2.RIGHT)
        assertEquals("  a  bb", lines[0])
        assertEquals("ccc  d", lines[1])
    }

    /** 正常：居中两侧分摊，奇数余量落右侧。 */
    @Test
    fun renderCenterSplitsGap() {
        val table = Aligner2.align(listOf(listOf("a", "bb"), listOf("ccc", "d")))
        val lines = Aligner2.render(table, AlignStyle2.CENTER)
        assertEquals(" a  bb", lines[0])
        assertEquals("ccc d", lines[1])
    }

    /** 边界：CJK 宽 2、ASCII 宽 1；文本宽于目标时原样不裁剪。 */
    @Test
    fun displayWidthCjkDoubleAndPadWiderUnchanged() {
        assertEquals(4, Width2.displayWidth("中文"))
        assertEquals(2, Width2.displayWidth("ab"))
        assertEquals("宽宽宽", Width2.padTo("宽宽宽", 2, AlignStyle2.LEFT))
    }

    /** 非法：每行都是单字段，无候选能稳定切出两列，返 NONE / INVALID。 */
    @Test
    fun detectDelimiterNoStableColumnInvalid() {
        val guess = Aligner2.detectDelimiter(listOf("hello", "world", "foo"))
        assertEquals(DelimKind2.NONE, guess.kind)
        assertEquals(Mark2.INVALID, guess.mark)
    }

    /** 非法：空行矩阵入表，回执空矩阵并记 INVALID。 */
    @Test
    fun alignEmptyRowsInvalid() {
        val table = Aligner2.align(emptyList())
        assertTrue(table.rows.isEmpty())
        assertEquals(Mark2.INVALID, table.mark)
    }

    /** 边界：累加器承接表格与识别两条支路，三态分桶与裁剪 / 合并计数对账。 */
    @Test
    fun snapshotBucketsAndRecorder() {
        val table = Aligner2.align(listOf(listOf("甲", "x"), listOf("", "y")))
        val recorder = AlignStats2Recorder()
        recorder.recordTable(table)
        recorder.recordGuess(DelimGuess2(DelimKind2.NONE, "", 0.0, Mark2.INVALID))
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(2, stats.rowCount)
        assertEquals(2, stats.columnCount)
        assertEquals(4, stats.cellCount)
        assertEquals(1, stats.mergedSpans)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(AlignStats2.Empty, AlignStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
