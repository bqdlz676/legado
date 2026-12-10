package io.legado.app.core.text.layout.qa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版质检内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：段首落页末 / 段末落页首判孤行、单字成行判孤字、
 * 跨页正常段落不误报、行尾挤与行内松双向检出、三连标点、行首禁则、行尾开引号、
 * 报告按页行号排序、空输入无问题、fixable / fatal 分级。每条用例标注改坏哪条生产
 * 规则会让它红。
 */
class QaCheckTest {

    /** 夹具参考字宽：平均字距折算按它走。 */
    private val charWidth = 10f

    /** 夹具挤 / 松阈值：行尾余白下限 5，平均字距上限 2。 */
    private val crowdingPolicy = CrowdingCheck.Policy(minTrailingGap = 5f, maxCharSpacing = 2f)

    /** 夹具：一行；默认非段首段尾、非页首页尾，余白充裕不挤。 */
    private fun line(
        page: Int,
        idx: Int,
        text: String,
        start: Boolean = false,
        end: Boolean = false,
        pageStart: Boolean = false,
        pageEnd: Boolean = false,
        charCount: Int = text.length,
        widthSum: Float = text.length * charWidth,
        trailingGap: Float = 20f,
    ) = QaLine(
        pageIndex = page,
        lineIndex = idx,
        text = text,
        isParagraphStart = start,
        isParagraphEnd = end,
        isPageStart = pageStart,
        isPageEnd = pageEnd,
        charCount = charCount,
        widthSum = widthSum,
        trailingGap = trailingGap,
    )

    @Test
    fun `段首落页末判孤行并给前推建议`() {
        // 改坏：orphan 口径认成段末行，或漏认页末标记 → 本用例红。
        val issue = WidowOrphan.check(
            listOf(line(0, 2, "山色空蒙", start = true, pageEnd = true)),
        ).single()
        assertEquals(IssueType.ORPHAN_LINE, issue.type)
        assertEquals(Severity.FIXABLE, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("前推一行"))
    }

    @Test
    fun `段末落页首判孤行并给回拉建议`() {
        // 改坏：widow 口径认成段首行，或漏认页首标记 → 本用例红。
        val issue = WidowOrphan.check(
            listOf(line(1, 0, "水光潋滟", end = true, pageStart = true)),
        ).single()
        assertEquals(IssueType.WIDOW_LINE, issue.type)
        assertEquals(Severity.FIXABLE, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("回拉一行"))
    }

    @Test
    fun `单字成行判孤字`() {
        // 改坏：孤字口径改成字数 ≤2，或空行也计入 → 本用例红。
        val issue = WidowOrphan.check(
            listOf(line(0, 1, "远", charCount = 1, widthSum = charWidth)),
        ).single()
        assertEquals(IssueType.SINGLE_CHAR, issue.type)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("压缩到本行"))
    }

    @Test
    fun `跨页正常段落不误报`() {
        // 改坏：中间行被误判孤行，或段尾 / 段首标记松动 → 本用例红。
        val lines = listOf(
            line(0, 0, "苍槐夹道", start = true),
            line(0, 1, "溪声入耳", pageEnd = true),
            line(1, 0, "竹影扫阶", pageStart = true),
            line(1, 1, "日暮归人", end = true),
        )
        assertTrue(WidowOrphan.check(lines).isEmpty())
    }

    @Test
    fun `行尾挤检出且给回拉建议段尾行不误判`() {
        // 改坏：段尾行也参与挤判，或挤判漏认余白下限 → 本用例红。
        val crowded = line(0, 3, "松风满袖", trailingGap = 2f)
        val report = QaReport.run(listOf(crowded), crowdingPolicy, charWidth)
        val issue = report.issues.single { it.type == IssueType.CROWDED }
        assertEquals(Severity.FIXABLE, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("回拉一行"))

        // 段尾行余白同样小属正常留尾白，不应判挤。
        val tail = line(0, 4, "松风满袖", end = true, trailingGap = 2f)
        assertTrue(CrowdingCheck.check(listOf(tail), crowdingPolicy, charWidth).isEmpty())
    }

    @Test
    fun `字距过大检出`() {
        // 改坏：松判口径漏算拉伸量，或字数 ≤1 也参与折算 → 本用例红。
        // 四字正文宽 40，三间隙各拉 6，行宽合计 58，平均字距 6 超上限 2。
        val loose = line(0, 5, "秋山明净", widthSum = 58f)
        val report = QaReport.run(listOf(loose), crowdingPolicy, charWidth)
        val issue = report.issues.single { it.type == IssueType.LOOSE }
        assertEquals(Severity.FIXABLE, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("收紧字距"))
    }

    @Test
    fun `三连标点检出两字连写体不误报`() {
        // 改坏：叠用阈值改成两连，或非标点也计入连写 → 本用例红。
        val triple = line(0, 6, "好。。。")
        val repeat = PunctCheck.check(listOf(triple)).single { it.type == IssueType.PUNCT_REPEAT }
        assertEquals(Severity.FATAL, repeat.severity)

        // 省略号两字是合法连写体，不到三连阈值。
        val ellipsis = line(0, 7, "天地……")
        assertFalse(PunctCheck.check(listOf(ellipsis)).any { it.type == IssueType.PUNCT_REPEAT })
    }

    @Test
    fun `行首禁则标点检出`() {
        // 改坏：行首禁则表漏收闭标点，或行首判定漏看首字 → 本用例红。
        val issue = PunctCheck.check(
            listOf(line(0, 8, "，山行")) ,
        ).single { it.type == IssueType.PUNCT_LINE_START }
        assertEquals(Severity.FATAL, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("同行"))
    }

    @Test
    fun `行尾开引号检出`() {
        // 改坏：行尾禁则表漏收前引号，或行尾判定漏看末字 → 本用例红。
        val issue = PunctCheck.check(
            listOf(line(0, 9, "他说“")),
        ).single { it.type == IssueType.OPEN_QUOTE_LINE_END }
        assertEquals(Severity.FATAL, issue.severity)
        val suggestion = requireNotNull(issue.suggestion) { "质检建议应在场" }
        assertTrue(suggestion.contains("回拉一行"))
    }

    @Test
    fun `问题按页码行号排序`() {
        // 改坏：聚合入口只按页排或只按行排，排序不稳定 → 本用例红。
        fun issue(page: Int, line: Int) = QaIssue(
            type = IssueType.SINGLE_CHAR,
            pageIndex = page,
            lineIndex = line,
            severity = Severity.FIXABLE,
            message = "夹具",
            suggestion = null,
        )
        val report = QaReport.build(
            listOf(issue(1, 2), issue(0, 5), issue(1, 0)),
        )
        assertEquals(listOf(Pair(0, 5), Pair(1, 0), Pair(1, 2)), report.issues.map { Pair(it.pageIndex, it.lineIndex) })
    }

    @Test
    fun `空输入返回无问题且总数为零`() {
        // 改坏：空输入返回 null，或计数把空表算成 1 → 本用例红。
        val empty = QaReport.empty()
        assertTrue(empty.isClean)
        assertEquals("无问题", empty.message)
        assertEquals(0, empty.total)
        assertEquals(0, empty.fixableCount)
        assertEquals(0, empty.fatalCount)
        assertTrue(empty.byType.isEmpty())
        assertNull(empty.issues.firstOrNull())

        val runEmpty = QaReport.run(emptyList(), crowdingPolicy, charWidth)
        assertTrue(runEmpty.isClean)
        assertEquals(0, runEmpty.total)
    }

    @Test
    fun `fixable 与 fatal 分级正确`() {
        // 改坏：级别映射把硬规标成可自修，或观感问题标成 fatal → 本用例红。
        val lines = listOf(
            line(0, 2, "山色空蒙", start = true, pageEnd = true),          // 孤行 orphan
            line(1, 0, "水光潋滟", end = true, pageStart = true),          // 孤行 widow
            line(0, 3, "远", charCount = 1, widthSum = charWidth),         // 孤字
            line(0, 4, "松风满袖", trailingGap = 2f),                      // 挤
            line(0, 5, "秋山明净", widthSum = 58f),                        // 松
            line(0, 6, "好。。。"),                                          // 标点叠用
            line(0, 7, "，山行"),                                            // 行首禁则
            line(0, 8, "他说“"),                                             // 行尾开引号
        )
        val report = QaReport.run(lines, crowdingPolicy, charWidth)
        assertEquals(8, report.total)
        assertEquals(5, report.fixableCount)
        assertEquals(3, report.fatalCount)
        assertTrue(report.issues.filter { it.severity == Severity.FIXABLE }.all {
            it.type in setOf(
                IssueType.ORPHAN_LINE, IssueType.WIDOW_LINE, IssueType.SINGLE_CHAR,
                IssueType.CROWDED, IssueType.LOOSE,
            )
        })
        assertTrue(report.issues.filter { it.severity == Severity.FATAL }.all {
            it.type in setOf(IssueType.PUNCT_REPEAT, IssueType.PUNCT_LINE_START, IssueType.OPEN_QUOTE_LINE_END)
        })
    }
}
