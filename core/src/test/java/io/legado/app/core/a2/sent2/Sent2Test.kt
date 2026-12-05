package io.legado.app.core.a2.sent2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sent2 三件（SentenceKernel2 / Model / SentStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：句末标点收口、收尾引号并入本句；省略号整体识别；
 * 缩写点 / 小数点不切；段落换行强制句界；非正 / 空白入参 INVALID；超限 CLAMPED。
 * 偏移均给具体下标，文本为原文半开区间直摘。
 */
class Sent2Test {

    /** 正例：两句中文按 。 切分，偏移 [0,3)、[3,6)，PLAIN。 */
    @Test
    fun plainTwoChineseSentences() {
        val report = SentenceKernel2.split("你好。世界。")
        assertEquals(2, report.sentences.size)
        assertEquals("你好。", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(3, report.sentences[0].endExclusive)
        assertEquals("世界。", report.sentences[1].text)
        assertEquals(3, report.sentences[1].start)
        assertEquals(6, report.sentences[1].endExclusive)
        assertTrue(report.sentences.all { it.closedByTerminal })
        assertEquals(SentMark2.PLAIN, report.mark)
    }

    /** 引号收口：句末标点后的收尾引号并入本句，不丢到下一句。 */
    @Test
    fun quoteClosingAbsorbed() {
        val report = SentenceKernel2.split("他说：“你好。”我答。")
        assertEquals(2, report.sentences.size)
        assertEquals("他说：“你好。”", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(8, report.sentences[0].endExclusive)
        assertTrue(report.sentences[0].absorbedClosingQuote)
        assertEquals("我答。", report.sentences[1].text)
        assertEquals(8, report.sentences[1].start)
        assertEquals(11, report.sentences[1].endExclusive)
        assertEquals(1, report.closingQuoteCount)
    }

    /** 省略号：…… 整体识别为 1 个省略号，串内点号不产生断点。 */
    @Test
    fun ellipsisTokenNoSplit() {
        val report = SentenceKernel2.split("他走了……然后回头。")
        assertEquals(1, report.sentences.size)
        assertEquals("他走了……然后回头。", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(10, report.sentences[0].endExclusive)
        assertEquals(1, report.ellipsisCount)
        assertEquals(SentMark2.PLAIN, report.mark)
    }

    /** 小数点：3.14 两侧邻数字，点号不切；断点只在句末 。。 */
    @Test
    fun decimalDotNoFalseBreak() {
        val report = SentenceKernel2.split("3.14 元。")
        assertEquals(1, report.sentences.size)
        assertEquals("3.14 元。", report.sentences[0].text)
        assertEquals(1, report.abbrevDotCount)
        assertEquals(0, report.ellipsisCount)
    }

    /** 段落边界优先：无句号的行遇 \n 强制句界，靠边界推定收口，ASSUMED。 */
    @Test
    fun paragraphBoundaryAssumed() {
        val report = SentenceKernel2.split("第一行无句号\n第二行")
        assertEquals(2, report.sentences.size)
        assertEquals("第一行无句号", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(6, report.sentences[0].endExclusive)
        assertEquals("第二行", report.sentences[1].text)
        assertEquals(7, report.sentences[1].start)
        assertEquals(10, report.sentences[1].endExclusive)
        assertEquals(1, report.paragraphBreaks)
        assertTrue(report.sentences.none { it.closedByTerminal })
        assertEquals(SentMark2.ASSUMED, report.mark)
    }

    /** 边界：连续句末标点成簇吸收进同一句，不产生空句。 */
    @Test
    fun consecutiveTerminalCluster() {
        val report = SentenceKernel2.split("真好看！！！")
        assertEquals(1, report.sentences.size)
        assertEquals("真好看！！！", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(6, report.sentences[0].endExclusive)
        assertTrue(report.sentences[0].closedByTerminal)
    }

    /** 正例：问号、叹号各自断句。 */
    @Test
    fun questionExclamationSplit() {
        val report = SentenceKernel2.split("你好吗？很好。")
        assertEquals(2, report.sentences.size)
        assertEquals("你好吗？", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(4, report.sentences[0].endExclusive)
        assertEquals("很好。", report.sentences[1].text)
        assertEquals(4, report.sentences[1].start)
        assertEquals(7, report.sentences[1].endExclusive)
        assertEquals(SentMark2.PLAIN, report.mark)
    }

    /** 西文点号：`.` 后随空白才按句末点号断句。 */
    @Test
    fun asciiDotSpaceBreak() {
        val report = SentenceKernel2.split("Hi. Bye.")
        assertEquals(2, report.sentences.size)
        assertEquals("Hi. ", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(3, report.sentences[0].endExclusive)
        assertEquals("Bye.", report.sentences[1].text)
        assertEquals(4, report.sentences[1].start)
        assertEquals(8, report.sentences[1].endExclusive)
    }

    /** 非法：空串返回空表 INVALID。 */
    @Test
    fun emptySourceInvalid() {
        val report = SentenceKernel2.split("")
        assertTrue(report.sentences.isEmpty())
        assertEquals(SentMark2.INVALID, report.mark)
        assertEquals(0, report.paragraphBreaks)
    }

    /** 非法：纯空白串返回空表 INVALID。 */
    @Test
    fun blankSourceInvalid() {
        val report = SentenceKernel2.split("   \n\t ")
        assertTrue(report.sentences.isEmpty())
        assertEquals(SentMark2.INVALID, report.mark)
    }

    /** 推定：文末无句末标点，整句靠 EOF 推定收口，ASSUMED。 */
    @Test
    fun eofNoTerminalAssumed() {
        val report = SentenceKernel2.split("只有一句话没有标点")
        assertEquals(1, report.sentences.size)
        assertEquals("只有一句话没有标点", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(10, report.sentences[0].endExclusive)
        assertEquals(10, report.sentences[0].length)
        assertEquals(SentMark2.ASSUMED, report.mark)
    }

    /** 正例：分号 ； 作为句末标点断句。 */
    @Test
    fun semicolonSplit() {
        val report = SentenceKernel2.split("第一；第二。")
        assertEquals(2, report.sentences.size)
        assertEquals("第一；", report.sentences[0].text)
        assertEquals(0, report.sentences[0].start)
        assertEquals(3, report.sentences[0].endExclusive)
        assertEquals("第二。", report.sentences[1].text)
        assertEquals(3, report.sentences[1].start)
        assertEquals(6, report.sentences[1].endExclusive)
    }

    /** 钳制：四句超 maxSentences=2，只保留前两句，CLAMPED。 */
    @Test
    fun clampedMaxSentences() {
        val report = SentenceKernel2.split("甲。乙。丙。丁。", maxSentences = 2)
        assertEquals(2, report.sentences.size)
        assertEquals("甲。", report.sentences[0].text)
        assertEquals("乙。", report.sentences[1].text)
        assertEquals(SentMark2.CLAMPED, report.mark)
    }

    /** 缩写点：Mr.Smith 两侧邻字母，点号不切，留痕 abbrevDotCount。 */
    @Test
    fun abbreviationLetterJoinNoBreak() {
        val report = SentenceKernel2.split("Mr.Smith 来了。")
        assertEquals(1, report.sentences.size)
        assertEquals("Mr.Smith 来了。", report.sentences[0].text)
        assertEquals(1, report.abbrevDotCount)
    }

    /** 统计快照三态分桶对账：PLAIN 1、ASSUMED 1、INVALID 1、CLAMPED 1，句数 6、段界 1。 */
    @Test
    fun snapshotBuckets() {
        val recorder = SentStats2Recorder()
        recorder.recordSplit(SentenceKernel2.split("你好。世界。"))
        recorder.recordSplit(SentenceKernel2.split("第一行无句号\n第二行"))
        recorder.recordSplit(SentenceKernel2.split(""))
        recorder.recordSplit(SentenceKernel2.split("甲。乙。丙。丁。", maxSentences = 2))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(6, snap.sentenceCount)
        assertEquals(1, snap.paraBreakCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, SentStats2.Empty.sentenceCount)
    }
}
