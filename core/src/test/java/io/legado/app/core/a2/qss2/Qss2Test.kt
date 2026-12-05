package io.legado.app.core.a2.qss2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * qss2 四件（Model / QssRules2 / QssCore2 / QssStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：「」外层 0 层、『』内层 1 层；〔〕书内引注独立配平；
 * 跨行续接标 ASSUMED；错层越界钳制标 CLAMPED；未闭合 / 孤立闭引号 / 错配 / 未配平判 INVALID；
 * 统计分项对账。
 */
class Qss2Test {

    /** 正例：单行单层引文，文本、层级、行号逐字对账。 */
    @Test
    fun singleLinePlain() {
        val doc = QssCore2.scan(listOf("他说：「天朗气清，惠风和畅。」"))
        assertEquals(1, doc.quotes.size)
        val q = doc.quotes[0]
        assertEquals(0, q.level)
        assertEquals("天朗气清，惠风和畅。", q.text)
        assertEquals(1, q.openLine)
        assertEquals(1, q.closeLine)
        assertEquals(QssMark2.PLAIN, q.mark)
        assertNull(q.issue)
    }

    /** 正例：双层嵌套，外层「」包内层『』，内层文本独立归属。 */
    @Test
    fun nestedTwoLevel() {
        val doc = QssCore2.scan(listOf("「他说：『归去来兮』，便扶向路。」"))
        assertEquals(2, doc.quotes.size)
        // 记录按闭合顺序入账：内层先闭，外层后闭。
        val inner = doc.quotes[0]
        val outer = doc.quotes[1]
        assertEquals(1, inner.level)
        assertEquals("归去来兮", inner.text)
        assertEquals(QssMark2.PLAIN, inner.mark)
        assertEquals(0, outer.level)
        assertEquals("他说：『归去来兮』，便扶向路。", outer.text)
    }

    /** 正例：跨行续接，闭引号落第二行标 ASSUMED，两段文本以换行衔接。 */
    @Test
    fun multilineContinuation() {
        val doc = QssCore2.scan(listOf("「子曰：学而时习之，", "不亦说乎？」"))
        assertEquals(1, doc.quotes.size)
        val q = doc.quotes[0]
        assertEquals(1, q.openLine)
        assertEquals(2, q.closeLine)
        assertEquals(QssMark2.ASSUMED, q.mark)
        assertEquals("子曰：学而时习之，\n不亦说乎？", q.text)
    }

    /** 正例：书内引注〔〕抽取，注文与行内下标精确对账。 */
    @Test
    fun noteExtraction() {
        val doc = QssCore2.scan(listOf("见〔文选·卷十六〕所载。"))
        assertEquals(1, doc.notes.size)
        val n = doc.notes[0]
        assertEquals("文选·卷十六", n.text)
        assertEquals(1, n.line)
        assertEquals(1, n.at)
        assertEquals(QssMark2.PLAIN, n.mark)
    }

    /** 正例：一行多对引号，按开引号顺序归属，序号递增。 */
    @Test
    fun multipleQuotesOneLine() {
        val doc = QssCore2.scan(listOf("「甲」与「乙」相别。"))
        assertEquals(2, doc.quotes.size)
        assertEquals("甲", doc.quotes[0].text)
        assertEquals("乙", doc.quotes[1].text)
        assertEquals(1, doc.quotes[0].id)
        assertEquals(2, doc.quotes[1].id)
    }

    /** 正例：引注落在引文内部，引文与引注两条记录各自独立成立。 */
    @Test
    fun noteInsideQuote() {
        val doc = QssCore2.scan(listOf("「参见〔史通·内篇〕。」"))
        assertEquals(1, doc.quotes.size)
        assertEquals(1, doc.notes.size)
        assertEquals("史通·内篇", doc.notes[0].text)
        assertEquals("参见〔史通·内篇〕。", doc.quotes[0].text)
        assertEquals(QssMark2.PLAIN, doc.quotes[0].mark)
    }

    /** 边界：空入参记 EMPTY 留痕，无引文无引注。 */
    @Test
    fun emptyInput() {
        val doc = QssCore2.scan(emptyList())
        assertEquals(0, doc.quotes.size)
        assertEquals(0, doc.notes.size)
        assertEquals(1, doc.issues.size)
        assertEquals(QssIssueKind2.EMPTY, doc.issues[0].kind)
    }

    /** 边界：空引号「」允许成立，文本为空串，记 PLAIN。 */
    @Test
    fun emptyQuote() {
        val doc = QssCore2.scan(listOf("「」"))
        assertEquals(1, doc.quotes.size)
        assertEquals("", doc.quotes[0].text)
        assertEquals(QssMark2.PLAIN, doc.quotes[0].mark)
    }

    /** 边界：文末未闭合引文记 UNCLOSED，标 INVALID，闭引号行号记为末行。 */
    @Test
    fun unclosedAtEof() {
        val doc = QssCore2.scan(listOf("「善万物之得时"))
        assertEquals(1, doc.quotes.size)
        val q = doc.quotes[0]
        assertEquals(QssMark2.INVALID, q.mark)
        assertEquals(1, q.closeLine)
        assertEquals("善万物之得时", q.text)
        assertTrue(doc.issues.any { it.kind == QssIssueKind2.UNCLOSED })
    }

    /** 边界：孤立闭引号记 ORPHAN_CLOSE，不产生引文记录。 */
    @Test
    fun orphanClose() {
        val doc = QssCore2.scan(listOf("」"))
        assertEquals(0, doc.quotes.size)
        assertEquals(1, doc.issues.size)
        assertEquals(QssIssueKind2.ORPHAN_CLOSE, doc.issues[0].kind)
    }

    /** 边界：第三层错层开引号记 BAD_DEPTH，钳制入账标 CLAMPED。 */
    @Test
    fun badDepthClamped() {
        val doc = QssCore2.scan(listOf("「『内层「越层」』」"))
        assertEquals(3, doc.quotes.size)
        // 最深层先闭合，记在首帧。
        val deep = doc.quotes[0]
        assertEquals(QssMark2.CLAMPED, deep.mark)
        assertTrue(doc.issues.any { it.kind == QssIssueKind2.BAD_DEPTH })
    }

    /** 边界：引注〔未配平，注文记 INVALID 并留痕 UNBALANCED_NOTE。 */
    @Test
    fun unbalancedNote() {
        val doc = QssCore2.scan(listOf("〔未闭合注"))
        assertEquals(1, doc.notes.size)
        assertEquals(QssMark2.INVALID, doc.notes[0].mark)
        assertTrue(doc.issues.any { it.kind == QssIssueKind2.UNBALANCED_NOTE })
    }

    /** 非法：闭引号与开引号错配，该引文判 INVALID 并留痕。 */
    @Test
    fun mismatchedClose() {
        val doc = QssCore2.scan(listOf("『错配」』"))
        assertEquals(1, doc.quotes.size)
        assertEquals(QssMark2.INVALID, doc.quotes[0].mark)
        assertTrue(doc.issues.any { it.kind == QssIssueKind2.ORPHAN_CLOSE })
    }

    /** 非法：续接途中夹空行，闭引号落第三行，仍按跨行续接推定。 */
    @Test
    fun continuationThroughBlank() {
        val doc = QssCore2.scan(listOf("「第一段", "", "第二段。」"))
        assertEquals(1, doc.quotes.size)
        val q = doc.quotes[0]
        assertEquals(3, q.closeLine)
        assertEquals(QssMark2.ASSUMED, q.mark)
        assertTrue(q.text.contains("第一段"))
        assertTrue(q.text.contains("第二段。"))
    }

    /** 统计：三帧画像分项对账；Empty 基线各项归零。 */
    @Test
    fun statsRecorder() {
        val recorder = QssStats2Recorder()
        recorder.recordDoc(QssCore2.scan(listOf("「规范」")))
        recorder.recordDoc(QssCore2.scan(listOf("「续接", "段」")))
        recorder.recordDoc(QssCore2.scan(listOf("「未闭")))
        val s = recorder.snapshot()
        assertEquals(3, s.documents)
        assertEquals(3, s.quotes)
        assertEquals(1, s.plainCount)
        assertEquals(1, s.assumedCount)
        assertEquals(0, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, QssStats2.Empty.quotes)
        assertEquals(0, QssStats2.Empty.invalidCount)
    }
}
