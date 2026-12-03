package io.legado.app.core.text.layout.quote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引文块缩排内核单测：完整引号块识别、未闭合不成块、引出语分离、左右同量缩进、
 * 深度递增与钳制、窄版心回缩、内外层引号交替、引号独占行、出处右对齐、失败不抛、
 * 统计一致。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class QuoteKernelTest {

    private val detect = QuoteDetect()

    /** ① 识别完整引号块：开闭引号同段闭合，正文成行、无引出语。 */
    @Test
    fun `complete quoted block detected`() {
        val block = detect.detect(listOf("「蒹葭苍苍，白露为霜。」"))
        assertNotNull(block)
        assertEquals(1, block!!.bodyLineCount)
        assertEquals("「蒹葭苍苍，白露为霜。」", block.bodyLines.first())
        assertNull(block.lead)
        assertEquals(1, block.depth)
        assertFalse(block.clamped)
    }

    /** ② 引号未闭合不判块：有开无闭，候选返回 null，不强行成块。 */
    @Test
    fun `unclosed quote does not form block`() {
        val block = detect.detect(listOf("「蒹葭苍苍，", "白露为霜。"))
        assertNull(block)
    }

    /** ③ 引出语与引文分离：同行前缀「孔子云」拆到 lead，正文只留引文。 */
    @Test
    fun `lead separated from quoted body`() {
        val block = detect.detect(listOf("孔子云：「三人行必有我师焉。」"))
        assertNotNull(block)
        assertEquals("孔子云", block!!.lead)
        assertEquals(1, block.bodyLineCount)
        assertTrue(block.bodyLines.first().contains("三人行必有我师焉。"))
    }

    /** ③补 独立引出语行：「诗云：」独占一行，引文自下一行起。 */
    @Test
    fun `standalone lead line precedes body`() {
        val block = detect.detect(listOf("诗云：", "「关关雎鸠，在河之洲。」"))
        assertNotNull(block)
        assertEquals("诗云", block!!.lead)
        assertEquals(1, block.bodyLineCount)
    }

    /** ④ 左缩两字且右侧同量：第一层左右各让两字，正文宽相应收窄。 */
    @Test
    fun `indent two chars left and equal right`() {
        val block = QuoteBlock(null, listOf("正文一行。"), rawDepth = 1)
        val spec = QuoteIndentSpec(availableWidth = 100, charWidth = 10)
        val result = QuoteIndent().measure(block, spec)
        assertEquals(20, result.leftIndent)
        assertEquals(20, result.rightIndent)
        assertEquals(60, result.bodyWidth)
        assertEquals(2, result.indentChars)
        assertFalse(result.narrowed)
    }

    /** ⑤ depth 递增缩进：第二层三字、第三层四字；越界深度钳到三层并标 clamped。 */
    @Test
    fun `depth grows indent and clamps out of range`() {
        val spec = QuoteIndentSpec(availableWidth = 200, charWidth = 10)
        val indent = QuoteIndent()

        val depth2 = QuoteBlock(null, listOf("正文。"), rawDepth = 2)
        val r2 = indent.measure(depth2, spec)
        assertEquals(3, r2.indentChars)
        assertEquals(30, r2.leftIndent)

        val depth5 = QuoteBlock(null, listOf("正文。"), rawDepth = 5)
        assertEquals(QUOTE_DEPTH_MAX, depth5.depth)
        assertTrue(depth5.clamped)
        val r5 = indent.measure(depth5, spec)
        assertEquals(4, r5.indentChars)
    }

    /** ⑥ 收窄不足标 narrowed：版心过窄，缩进逐档回缩到零仍记回缩标记。 */
    @Test
    fun `narrow viewport flagged narrowed after stepping back`() {
        val block = QuoteBlock(null, listOf("正文。"), rawDepth = 1)
        val spec = QuoteIndentSpec(availableWidth = 30, charWidth = 10, minBodyChars = 2)
        val result = QuoteIndent().measure(block, spec)
        assertTrue(result.narrowed)
        assertEquals(0, result.indentChars)
        assertEquals(0, result.leftIndent)
        assertEquals(30, result.bodyWidth)
    }

    /** ⑦ 内外层引号交替：奇数层外层双引号，偶数层内层单引号。 */
    @Test
    fun `outer and inner marks alternate by depth`() {
        val marks = QuoteMarks()
        val (open1, close1) = marks.marksFor(1)
        assertEquals("“", open1)
        assertEquals("”", close1)
        val (open2, close2) = marks.marksFor(2)
        assertEquals("‘", open2)
        assertEquals("’", close2)

        val corner = QuoteMarks(QuoteMarkStyle.corner())
        assertEquals("『", corner.marksFor(2).first)
    }

    /** ⑧ 首末引号独占行：首行只放开引号，末引号行只放闭引号，不与正文同行。 */
    @Test
    fun `opening and closing marks occupy own lines`() {
        val block = QuoteBlock(null, listOf(" body 甲句。", "body 乙句。"), rawDepth = 1)
        val lines = QuoteMarks().decorate(block)
        assertEquals(QuoteLineRole.MARK_OPEN, lines.first().role)
        assertEquals("“", lines.first().text)
        val closeLine = lines.last { it.role == QuoteLineRole.MARK_CLOSE }
        assertEquals("”", closeLine.text)
        val bodyLines = lines.filter { it.role == QuoteLineRole.BODY }
        assertTrue(bodyLines.none { it.text.startsWith("“") || it.text.endsWith("”") })
    }

    /** ⑨ 出处右对齐挂块尾：出处行角色 SOURCE、rightAligned，排在末引号之后。 */
    @Test
    fun `source right aligned at block tail`() {
        val block = QuoteBlock(
            lead = null,
            bodyLines = listOf("蒹葭苍苍，白露为霜。"),
            rawDepth = 1,
            source = "《诗经·秦风》",
        )
        val lines = QuoteMarks().decorate(block)
        val sourceLine = lines.last()
        assertEquals(QuoteLineRole.SOURCE, sourceLine.role)
        assertTrue(sourceLine.rightAligned)
        assertEquals("《诗经·秦风》", sourceLine.text)
        assertEquals(QuoteLineRole.MARK_CLOSE, lines[lines.lastIndex - 1].role)
    }

    /** ⑨补 识别时拆出尾注出处：闭引号后的书名号注记归入 source，不留在正文行。 */
    @Test
    fun `detect splits trailing source book mark`() {
        val block = detect.detect(listOf("「蒹葭苍苍，白露为霜。」《诗经·秦风》"))
        assertNotNull(block)
        assertEquals("《诗经·秦风》", block!!.source)
    }

    /** ⑩ 识别失败返回 null 不抛：散文特征不足直出 null；扫描器计入 failed 计数。 */
    @Test
    fun `unrecognized candidate returns null without throwing`() {
        assertNull(detect.detect(listOf("一段平铺直叙的散文正文没有任何引号也没有引出语。")))
        val result = detect.scan(
            listOf(
                "「未闭合的引文一直没有收尾。",
                "另一段散文正文照常往下写。",
            )
        )
        assertEquals(0, result.blocks.size)
        assertEquals(1, result.failed)
    }

    /** ⑪ 统计与输入一致：块数、各层计数、钳制次数、回缩次数、失败数逐项对账。 */
    @Test
    fun `stats match input blocks`() {
        val depth1 = QuoteBlock(null, listOf("甲。"), rawDepth = 1)
        val depth2 = QuoteBlock("传曰", listOf("乙。"), rawDepth = 2)
        val clamped = QuoteBlock(null, listOf("丙。"), rawDepth = 9)
        val stats = QuoteStats.ofMany(
            blocks = listOf(depth1, depth2, clamped),
            failedCount = 2,
            narrowedCount = 1,
        )
        assertEquals(3, stats.quoteCount)
        assertEquals(1, stats.depthCounts.getValue(1))
        assertEquals(1, stats.depthCounts.getValue(2))
        assertEquals(1, stats.depthCounts.getValue(QUOTE_DEPTH_MAX))
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.narrowedCount)
        assertEquals(2, stats.failedCount)
    }

    /** 补充 空输入不抛：扫描直出空结果，统计全零。 */
    @Test
    fun `empty input yields empty result without throwing`() {
        val result = detect.scan(emptyList())
        assertEquals(0, result.blocks.size)
        assertEquals(0, result.failed)
        val stats = QuoteStats.ofMany(result.blocks, result.failed)
        assertEquals(0, stats.quoteCount)
        assertEquals(0, stats.clampedCount)
        assertTrue(QuoteStats.Empty.depthCounts.isEmpty())
    }
}
