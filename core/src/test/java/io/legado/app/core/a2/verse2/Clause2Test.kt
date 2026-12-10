package io.legado.app.core.a2.verse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * verse2 分句内核（Clause2 / Splitter2 / ClauseStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：句宽只数汉字；括号衬字整段剥离；相邻等宽句成联并标
 * 对位槽位；宽窄不齐判形制不齐；空 / 全空白判 INVALID；超宽句走钳制回落。
 */
class Clause2Test {

    /** 正例：五言绝句四句等宽，归 PLAIN，形制整齐。 */
    @Test
    fun fiveJueUniformPlain() {
        val report = ClauseSplitter2.splitLines(
            listOf("床前明月光", "疑是地上霜", "举头望明月", "低头思故乡")
        )
        assertEquals(4, report.clauses.size)
        assertEquals(5, report.uniformWidth)
        assertFalse(report.malformed)
        assertEquals(ClauseMark2.PLAIN, report.mark)
    }

    /** 正例：七言绝句两联，每联槽位数等于句宽 7。 */
    @Test
    fun sevenJuePairsAnnotated() {
        val report = ClauseSplitter2.splitLines(
            listOf("两个黄鹂鸣翠柳", "一行白鹭上青天", "窗含西岭千秋雪", "门泊东吴万里船")
        )
        assertEquals(2, report.pairs.size)
        assertEquals(7, report.pairs[0].width)
        assertEquals(7, report.pairs[0].slots.size)
        assertEquals(7, report.pairs[1].slots.size)
    }

    /** 边界：句尾标点剥离并计入剥离字符数，汉字宽不受标点影响。 */
    @Test
    fun punctuationStrippedCounted() {
        val (hanzi, stripped) = ClauseSplitter2.stripAuxiliary("春眠不觉晓，")
        assertEquals("春眠不觉晓", hanzi)
        assertEquals(5, hanzi.length)
        assertEquals(1, stripped)
    }

    /** 边界：括号衬字段整段删除，正文语序保留。 */
    @Test
    fun parenthesizedAuxiliaryRemoved() {
        val (hanzi, stripped) = ClauseSplitter2.stripAuxiliary("（填词）花开见佛")
        assertEquals("花开见佛", hanzi)
        assertEquals(4, hanzi.length)
        assertEquals(4, stripped)
    }

    /** 正例：对仗联槽位与句内位置一一对应。 */
    @Test
    fun parallelSlotsCorrespondPosition() {
        val report = ClauseSplitter2.splitLines(listOf("高山流水曲", "淡月落花天"))
        assertEquals(1, report.pairs.size)
        assertEquals(listOf(0, 1, 2, 3, 4), report.pairs[0].slots)
    }

    /** 边界：句宽五七言混杂，判形制不齐并走推定态。 */
    @Test
    fun mixedWidthsMalformedAssumed() {
        val report = ClauseSplitter2.splitLines(listOf("床前明月光", "一行白鹭上青天"))
        assertTrue(report.malformed)
        assertEquals(0, report.uniformWidth)
        assertEquals(ClauseMark2.ASSUMED, report.mark)
    }

    /** 非法：空序列直接判 INVALID，回执不带分句。 */
    @Test
    fun emptyListInvalid() {
        val report = ClauseSplitter2.splitLines(emptyList())
        assertEquals(ClauseMark2.INVALID, report.mark)
        assertTrue(report.clauses.isEmpty())
        assertEquals(0, report.lineCount)
    }

    /** 非法：全空白句序列判 INVALID。 */
    @Test
    fun blankOnlyLinesInvalid() {
        val report = ClauseSplitter2.splitLines(listOf("   ", ""))
        assertEquals(ClauseMark2.INVALID, report.mark)
        assertTrue(report.clauses.isEmpty())
    }

    /** 边界：单句汉字超宽上限，走钳制态而不是当成正常长短句。 */
    @Test
    fun overLongLineClamped() {
        val report = ClauseSplitter2.splitLines(listOf("一二三四五六七八九十十一"))
        assertEquals(ClauseMark2.CLAMPED, report.mark)
        assertEquals(12, report.clauses.first().width)
    }

    /** 非法兜底：拉丁字母与数字不计入汉字宽。 */
    @Test
    fun latinDigitsDropped() {
        val (hanzi, stripped) = ClauseSplitter2.stripAuxiliary("abc123床前")
        assertEquals("床前", hanzi)
        assertEquals(2, hanzi.length)
        assertEquals(6, stripped)
    }

    /** 正例：便捷入口按句读断点切开成两句。 */
    @Test
    fun convenienceSplitOnSentenceEnds() {
        val report = ClauseSplitter2.split("床前明月光。疑是地上霜。")
        assertEquals(2, report.clauses.size)
        assertEquals(5, report.uniformWidth)
        assertEquals(ClauseMark2.PLAIN, report.mark)
    }

    /** 边界：空白句保留在原序位，宽 0 并判不齐。 */
    @Test
    fun emptyClauseKeptInOrder() {
        val report = ClauseSplitter2.splitLines(listOf("床前明月光", "", "低头思故乡"))
        assertEquals(3, report.clauses.size)
        assertEquals(0, report.clauses[1].width)
        assertTrue(report.clauses[1].malformed)
        assertTrue(report.malformed)
    }

    /** 统计：正常五言绝句入账，分型 / 联数 / 三态分桶对账。 */
    @Test
    fun statsRecorderPlainFlow() {
        val report = ClauseSplitter2.splitLines(
            listOf("床前明月光", "疑是地上霜", "举头望明月", "低头思故乡")
        )
        val recorder = ClauseStats2Recorder()
        recorder.record(report)
        val snap = recorder.snapshot()
        assertEquals(1, snap.rounds)
        assertEquals(4, snap.clauseCount)
        assertEquals(4, snap.fiveCount)
        assertEquals(2, snap.pairCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(ClauseStats2.Empty, ClauseStats2.Empty)
    }

    /** 正例：句宽归类五 / 七 / 其他三档分明。 */
    @Test
    fun widthKindClassification() {
        assertEquals(ClauseWidth2.FIVE, ClauseSplitter2.splitLines(listOf("床前明月光")).clauses.first().widthKind)
        assertEquals(ClauseWidth2.SEVEN, ClauseSplitter2.splitLines(listOf("两个黄鹂鸣翠柳")).clauses.first().widthKind)
        assertEquals(ClauseWidth2.OTHER, ClauseSplitter2.splitLines(listOf("短章")).clauses.first().widthKind)
    }

    /** 统计：非法轮次入账，非法桶 +1，句数与分型均为 0。 */
    @Test
    fun statsRecorderInvalidFlow() {
        val recorder = ClauseStats2Recorder()
        recorder.record(ClauseSplitter2.splitLines(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(1, snap.rounds)
        assertEquals(0, snap.clauseCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.fiveCount)
        assertEquals(0, snap.sevenCount)
    }
}
