package io.legado.app.core.text.layout.heading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷章标题版式内核单测：另页与右页补空白、题居中、字号层级、副题题下注排布、
 * 超页高三档降级、空标题兜底、统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class HeadingKernelTest {

    private val breakRule = HeadingBreak()
    private val box = HeadingBox()
    private val metrics = HeadingMetricsKernel()

    private val spec = HeadingSpec(availableWidth = 100, availableHeight = 100, charWidth = 10, lineHeight = 20)

    /** ① 卷强制新页：卷级标题 startNewPage 为真，且自带右页起要求。 */
    @Test
    fun `volume forces a new page`() {
        val heading = Heading(title = "卷一", level = HeadingLevel.VOLUME)
        val decision = breakRule.decide(heading, PageSide.RECTO)
        assertTrue(decision.startNewPage)
        assertTrue(decision.startOnRecto)
        assertFalse(decision.insertedBlank)
    }

    /** ② 卷要求右页起且当前落在左页：先补一空白页并标 insertedBlank；方位未知不补。 */
    @Test
    fun `recto start on verso side inserts blank and flags`() {
        val heading = Heading(title = "卷一", level = HeadingLevel.VOLUME)
        val left = breakRule.decide(heading, PageSide.VERSO)
        assertTrue(left.insertedBlank)
        assertTrue(left.startNewPage)

        val unknown = breakRule.decide(heading, PageSide.UNKNOWN)
        assertFalse(unknown.insertedBlank)
    }

    /** ③ 章不另页：startNewPage 为假，题前上空行数注入后原样生效。 */
    @Test
    fun `chapter does not break but leading blank lines apply`() {
        val heading = Heading(title = "第一章", level = HeadingLevel.CHAPTER)
        val decision = breakRule.decide(heading, PageSide.RECTO, leadingBlankLines = 2)
        assertFalse(decision.startNewPage)
        assertFalse(decision.startOnRecto)
        assertEquals(2, decision.leadingBlankLines)
    }

    /** ④ 横排卷题居中：左空 =（版心宽 − 题宽）/2，题宽 = 字数 × 单字估宽。 */
    @Test
    fun `horizontal volume title centered by half remainder`() {
        val heading = Heading(title = "卷首之一", level = HeadingLevel.VOLUME)
        val result = box.layout(heading, spec)
        val title = result.lines.first()
        assertEquals(HeadingRole.TITLE, title.role)
        // 题宽 4×10=40，左空 (100−40)/2=30。
        assertEquals(30, title.primaryOffset)
    }

    /** ⑤ 竖排卷题竖向居中：竖向偏移 =（版心高 − 题高）/2。 */
    @Test
    fun `vertical volume title centered along height`() {
        val heading = Heading(title = "卷首之一", level = HeadingLevel.VOLUME)
        val verticalSpec = spec.copy(vertical = true)
        val result = box.layout(heading, verticalSpec)
        val title = result.lines.first()
        assertEquals(30, title.crossOffset)
    }

    /** ⑥ 字号随级别递增：书名页 > 卷 > 章 > 节。 */
    @Test
    fun `font size grows with heading rank`() {
        fun font(level: HeadingLevel): Int {
            val result = box.layout(Heading("题", level = level), spec)
            return result.lines.first().fontSize
        }
        assertTrue(font(HeadingLevel.BOOK_TITLE) > font(HeadingLevel.VOLUME))
        assertTrue(font(HeadingLevel.VOLUME) > font(HeadingLevel.CHAPTER))
        assertTrue(font(HeadingLevel.CHAPTER) > font(HeadingLevel.SECTION))
    }

    /** ⑦ 副题另起一行且小一号；右对齐，左空 = 版心宽 − 副题宽。 */
    @Test
    fun `subtitle starts own line one size smaller and right aligned`() {
        val heading = Heading(title = "卷一", subtitle = "附考证", level = HeadingLevel.VOLUME)
        val result = box.layout(heading, spec)
        assertEquals(2, result.lineCount)
        val title = result.lines.first()
        val subtitle = result.lines[1]
        assertEquals(HeadingRole.SUBTITLE, subtitle.role)
        assertEquals(title.fontSize - 2, subtitle.fontSize)
        // 副题宽 3×10=30，右对齐左空 100−30=70。
        assertEquals(70, subtitle.primaryOffset)
    }

    /** ⑧ 题下注缩进且字号最小：缩进两个字宽，字号低于副题。 */
    @Test
    fun `note indented and smallest font`() {
        val heading = Heading(
            title = "卷一",
            subtitle = "附考证",
            note = "据宋本校",
            level = HeadingLevel.VOLUME,
        )
        val result = box.layout(heading, spec)
        val subtitle = result.lines[1]
        val note = result.lines[2]
        assertEquals(HeadingRole.NOTE, note.role)
        assertEquals(20, note.indent)
        assertTrue(note.fontSize < subtitle.fontSize)
    }

    /** ⑨ 整块超页高按三档降级：放不下先缩空白，再缩字号，最后允许跨页并标降级。 */
    @Test
    fun `oversize block degrades through three tiers`() {
        // 一档内：题前题后空白尚够。
        val fit = metrics.measure(fakeLayout(1), pageHeight = 100, leadingSpace = 20, trailingSpace = 20)
        assertEquals(DegradeTier.NONE, fit.tier)
        assertFalse(fit.downgraded)

        // 一档：空白压到最小气口后放下。
        val gap = metrics.measure(fakeLayout(3), pageHeight = 100, leadingSpace = 60, trailingSpace = 60)
        assertEquals(DegradeTier.GAP_REDUCED, gap.tier)
        assertTrue(gap.downgraded)

        // 二档：空白压满后再缩行高，仍可放下。
        val shrunk = metrics.measure(fakeLayout(6), pageHeight = 100, leadingSpace = 60, trailingSpace = 60)
        assertEquals(DegradeTier.SHRUNK_FONT, shrunk.tier)
        assertTrue(shrunk.downgraded)

        // 三档：缩空白缩字号仍超页高，允许跨页。
        val split = metrics.measure(fakeLayout(10), pageHeight = 100, leadingSpace = 60, trailingSpace = 60)
        assertEquals(DegradeTier.SPLIT_ALLOWED, split.tier)
        assertTrue(split.downgraded)
    }

    /** ⑩ 空标题（含空白串）不产出版式：行列表为空，度量占高为 0。 */
    @Test
    fun `blank title yields no layout`() {
        val heading = Heading(title = "   ", subtitle = "副题", note = "注", level = HeadingLevel.CHAPTER)
        val result = box.layout(heading, spec)
        assertEquals(0, result.lineCount)
        val empty = metrics.measure(result, pageHeight = 100, leadingSpace = 20, trailingSpace = 20)
        assertEquals(0, empty.totalHeight)
        assertEquals(DegradeTier.NONE, empty.tier)
    }

    /** ⑪ 统计与输入一致：各级计数、另页次数、补空白次数、降级次数与手数一致。 */
    @Test
    fun `stats match recorded input`() {
        val volume = Heading(title = "卷一", level = HeadingLevel.VOLUME)
        val volumeDecision = breakRule.decide(volume, PageSide.VERSO)
        val volumeMetrics = metrics.measure(box.layout(volume, spec), 100, 20, 20)

        val chapter = Heading(title = "第一章", level = HeadingLevel.CHAPTER)
        val chapterDecision = breakRule.decide(chapter, PageSide.RECTO, leadingBlankLines = 2)
        val chapterMetrics = metrics.measure(box.layout(chapter, spec), 100, 20, 20)

        val section = Heading(title = "节一", level = HeadingLevel.SECTION)
        val sectionDecision = breakRule.decide(section, PageSide.RECTO)
        val sectionMetrics = metrics.measure(
            fakeLayout(10), pageHeight = 100, leadingSpace = 60, trailingSpace = 60,
        )

        val stats = HeadingStats.ofMany(
            listOf(
                HeadingRecord(volume, volumeDecision, volumeMetrics),
                HeadingRecord(chapter, chapterDecision, chapterMetrics),
                HeadingRecord(section, sectionDecision, sectionMetrics),
            ),
        )
        assertEquals(1, stats.levelCounts.getValue(HeadingLevel.VOLUME))
        assertEquals(1, stats.levelCounts.getValue(HeadingLevel.CHAPTER))
        assertEquals(1, stats.levelCounts.getValue(HeadingLevel.SECTION))
        assertEquals(1, stats.pageBreakCount)
        assertEquals(1, stats.insertedBlankCount)
        assertEquals(1, stats.degradedCount)
    }

    /** 补充：空记录集统计全零、映射为空，不抛异常。 */
    @Test
    fun `empty record set yields zero stats`() {
        assertTrue(HeadingStats.Empty.levelCounts.isEmpty())
        assertEquals(0, HeadingStats.Empty.pageBreakCount)
        assertEquals(0, HeadingStats.Empty.insertedBlankCount)
        assertEquals(0, HeadingStats.Empty.degradedCount)
        assertEquals(0, HeadingStats.ofMany(emptyList()).degradedCount)
    }

    /** 补充：另页标题不吃注入的上空行，新页天头留白归度量层。 */
    @Test
    fun `page break heading drops injected leading lines`() {
        val heading = Heading(title = "卷一", level = HeadingLevel.VOLUME)
        val decision = breakRule.decide(heading, PageSide.RECTO, leadingBlankLines = 3)
        assertEquals(0, decision.leadingBlankLines)
    }

    /** 按给定行数伪造一块排布结果，专供度量降级档位核算。 */
    private fun fakeLayout(lineCount: Int): HeadingLayoutResult {
        val heading = Heading(title = "题", level = HeadingLevel.CHAPTER)
        val lines = List(lineCount) {
            LaidHeadingLine(HeadingRole.TITLE, "题", 0, 0, 20, 0)
        }
        return HeadingLayoutResult(heading, spec, lines)
    }
}
