package io.legado.app.core.text.layout.excerptstyle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引文段样式内核单测：规格归一（负缩进钳平、越界倍率回落、负层数归 0、引号留痕）、
 * 递进缩进与封顶、出处三段拆分（无出处 / 只到人名 / 空正文兜底）、双层嵌套递进与降档压层、
 * 统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class ExcerptStyleKernelTest {

    private val indent = Indent()
    private val source = Source()
    private val nest = Nest()

    /** ① 缩进为负：钳到 0，标 clamped 与 invalid；区分「本来就是 0」与「负缩进被压平」。 */
    @Test
    fun `negative indent clamped to zero`() {
        val spec = QuoteSpec.create(rawIndentPx = -5, rawSizeScale = 1.0, rawNestedLevel = 0, keepQuoteMarks = true)
        assertEquals(0, spec.indentPx)
        assertTrue(spec.clamped)
        assertTrue(spec.invalid)
        assertFalse(spec.assumed)
    }

    /** ② 倍率 ≤0 或 >1：回落 0.9，标 assumed 与 invalid；引文不许比正文更大。 */
    @Test
    fun `out of range size scale falls back to assumed`() {
        val zero = QuoteSpec.create(0, rawSizeScale = 0.0, rawNestedLevel = 0, keepQuoteMarks = true)
        assertEquals(EXCERPT_FALLBACK_SIZE_SCALE, zero.sizeScale, 1e-9)
        assertTrue(zero.assumed)
        assertTrue(zero.invalid)

        val over = QuoteSpec.create(0, rawSizeScale = 1.2, rawNestedLevel = 0, keepQuoteMarks = true)
        assertEquals(EXCERPT_FALLBACK_SIZE_SCALE, over.sizeScale, 1e-9)
        assertTrue(over.assumed)
        assertTrue(over.invalid)
    }

    /** ③ 嵌套层数为负：归 0，标 invalid。 */
    @Test
    fun `negative nested level falls back to zero`() {
        val spec = QuoteSpec.create(0, 1.0, rawNestedLevel = -3, keepQuoteMarks = true)
        assertEquals(0, spec.nestedLevel)
        assertTrue(spec.invalid)
    }

    /** ④ 排版去引号但原文带引号：标 marksDropped；保留引号或原文无引号不留痕。 */
    @Test
    fun `dropped marks flagged only when source had marks`() {
        val dropped = QuoteSpec.create(0, 1.0, 0, keepQuoteMarks = false, rawText = "「三人行」")
        assertTrue(dropped.marksDropped)

        val kept = QuoteSpec.create(0, 1.0, 0, keepQuoteMarks = true, rawText = "「三人行」")
        assertFalse(kept.marksDropped)

        val noMarks = QuoteSpec.create(0, 1.0, 0, keepQuoteMarks = false, rawText = "三人行")
        assertFalse(noMarks.marksDropped)
    }

    /** ⑤ 缩进按嵌套层递进：第 0 层一个基础缩进，每深一层再加一个基础缩进。 */
    @Test
    fun `indent grows one step per nested level`() {
        val level0 = QuoteSpec.create(20, 1.0, 0, true)
        val level1 = QuoteSpec.create(20, 1.0, 1, true)
        val level2 = QuoteSpec.create(20, 1.0, 2, true)

        assertEquals(20, indent.indent(level0, baseIndentPx = 20, maxIndentPx = 200).indentPx)
        assertEquals(40, indent.indent(level1, baseIndentPx = 20, maxIndentPx = 200).indentPx)
        assertEquals(60, indent.indent(level2, baseIndentPx = 20, maxIndentPx = 200).indentPx)
    }

    /** ⑥ 缩进超上限：标 tooDeep 并压到上限，不把正文挤成一字一行。 */
    @Test
    fun `indent over max is clamped and flagged too deep`() {
        val level2 = QuoteSpec.create(20, 1.0, 2, true)
        val result = indent.indent(level2, baseIndentPx = 20, maxIndentPx = 40)
        assertTrue(result.tooDeep)
        assertEquals(40, result.indentPx)
        assertFalse(result.assumed)
    }

    /** ⑦ 上限 ≤0：判 invalid，回落为不限缩进，标 assumed；目标缩进不被硬压。 */
    @Test
    fun `missing max indent falls back to unlimited assumed`() {
        val level1 = QuoteSpec.create(20, 1.0, 1, true)
        val result = indent.indent(level1, baseIndentPx = 20, maxIndentPx = 0)
        assertTrue(result.invalid)
        assertTrue(result.assumed)
        assertFalse(result.tooDeep)
        assertEquals(40, result.indentPx)
    }

    /** ⑧ 无破折号：标 noAttribution，整段作正文，出处留空。 */
    @Test
    fun `no dash keeps whole paragraph as body`() {
        val split = source.source("蒹葭苍苍，白露为霜。")
        assertEquals(SourceStatus.NO_ATTRIBUTION, split.status)
        assertEquals("蒹葭苍苍，白露为霜。", split.body)
        assertNull(split.attribution)
        assertNull(split.work)
    }

    /** ⑨ 有破折号无书名：标 partialAttribution，出处只拆到人名，正文不被回吞。 */
    @Test
    fun `dash without book splits attribution only`() {
        val split = source.source("三人行必有我师焉。——孔子")
        assertEquals(SourceStatus.PARTIAL_ATTRIBUTION, split.status)
        assertEquals("三人行必有我师焉。", split.body)
        assertEquals("孔子", split.attribution)
        assertNull(split.work)
    }

    /** ⑩a 破折号前正文为空：判 invalid，返整段原文当正文，出处留空，不把正文全吞成出处。 */
    @Test
    fun `empty body falls back to original text invalid`() {
        val split = source.source("——孔子《论语》")
        assertEquals(SourceStatus.INVALID, split.status)
        assertEquals("——孔子《论语》", split.body)
        assertNull(split.attribution)
        assertNull(split.work)
    }

    /** ⑩b 完整出处：人名与书名号内文分开，正文不含尾注。 */
    @Test
    fun `dash with book splits attribution and work`() {
        val split = source.source("学而时习之。——孔子《论语·学而》")
        assertEquals(SourceStatus.OK, split.status)
        assertEquals("学而时习之。", split.body)
        assertEquals("孔子", split.attribution)
        assertEquals("论语·学而", split.work)
    }

    /** ⑩c 嵌套：内层层数在外层基础上递进一层，缩进两层累加。 */
    @Test
    fun `nest advances level and accumulates indent`() {
        val outer = QuoteSpec.create(20, 0.95, 0, true)
        val inner = QuoteSpec.create(20, 0.9, 1, true)
        val result = nest.nest(outer, inner)
        assertEquals(1, result.spec.nestedLevel)
        assertEquals(40, result.spec.indentPx)
        assertFalse(result.tooManyLevels)
    }

    /** ⑩d 内层字号不小于外层：判 invalid，归外层减一档，标 assumed；层次必须逐层更小。 */
    @Test
    fun `inner scale not smaller than outer steps down assumed`() {
        val outer = QuoteSpec.create(20, 0.95, 0, true)
        val inner = QuoteSpec.create(20, 0.95, 1, true)
        val result = nest.nest(outer, inner)
        assertTrue(result.invalid)
        assertTrue(result.assumed)
        assertEquals(0.95 * 0.9, result.spec.sizeScale, 1e-9)
    }

    /** ⑩e 层数超上限：标 tooManyLevels 压到上限，内容保留不裁。 */
    @Test
    fun `levels over cap are clamped but content kept`() {
        val outer = QuoteSpec.create(20, 0.9, EXCERPT_DEFAULT_MAX_LEVELS, true)
        val inner = QuoteSpec.create(20, 0.8, 1, true)
        val result = nest.nest(outer, inner, maxLevels = EXCERPT_DEFAULT_MAX_LEVELS)
        assertTrue(result.tooManyLevels)
        assertEquals(EXCERPT_DEFAULT_MAX_LEVELS, result.spec.nestedLevel)
        assertEquals(40, result.spec.indentPx)
    }

    /** ⑪ 统计与输入一致：各标记次数、缩进均值极值、出处段数、平均层数逐项对账。 */
    @Test
    fun `stats match input records`() {
        val ok = ExcerptRecord(
            spec = QuoteSpec.create(20, 1.0, 0, true),
            indent = IndentResult(20, tooDeep = false, assumed = false, invalid = false),
            source = SourceSplit("学而时习之。", "孔子", "论语·学而", SourceStatus.OK),
        )
        val clampedDeep = ExcerptRecord(
            spec = QuoteSpec.create(-5, 1.0, 0, true),
            indent = IndentResult(10, tooDeep = true, assumed = false, invalid = false),
            source = SourceSplit("三人行。", "孔子", null, SourceStatus.PARTIAL_ATTRIBUTION),
        )
        val unattributed = ExcerptRecord(
            spec = QuoteSpec.create(30, 1.0, 1, true),
            indent = IndentResult(30, tooDeep = false, assumed = false, invalid = false),
            source = SourceSplit("一段散文。", null, null, SourceStatus.NO_ATTRIBUTION),
            tooManyLevels = true,
        )

        val stats = ExcerptStats.ofMany(listOf(ok, clampedDeep, unattributed))

        assertEquals(3, stats.segmentCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.marksDroppedCount)
        assertEquals(1, stats.tooDeepCount)
        assertEquals(1, stats.partialAttributionCount)
        assertEquals(1, stats.noAttributionCount)
        assertEquals(1, stats.tooManyLevelsCount)
        assertEquals(2, stats.attributedCount)
        assertEquals(30, stats.maxIndentPx)
        assertEquals(20.0, stats.averageIndentPx, 1e-9)
        assertEquals(1.0 / 3.0, stats.averageNestedLevel, 1e-9)
    }

    /** 补充 嵌套降档的 assumed / invalid 进入统计，不被规格与缩进口径漏掉。 */
    @Test
    fun `nest assumed and invalid feed into stats`() {
        val outer = QuoteSpec.create(20, 0.95, 0, true)
        val inner = QuoteSpec.create(20, 0.95, 1, true)
        val result = nest.nest(outer, inner)
        val record = ExcerptRecord(
            spec = result.spec,
            indent = IndentResult(40, tooDeep = false, assumed = false, invalid = false),
            source = SourceSplit("一段引文。", null, null, SourceStatus.NO_ATTRIBUTION),
            nestAssumed = result.assumed,
            nestInvalid = result.invalid,
        )
        val stats = ExcerptStats.ofMany(listOf(record))
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
    }

    /** 补充 空输入不抛：统计直出全零快照。 */
    @Test
    fun `empty records yield empty stats without throwing`() {
        val stats = ExcerptStats.ofMany(emptyList())
        assertEquals(0, stats.segmentCount)
        assertEquals(0, stats.maxIndentPx)
        assertEquals(0.0, stats.averageIndentPx, 1e-9)
        assertEquals(0.0, stats.averageNestedLevel, 1e-9)
        assertEquals(ExcerptStats.Empty, stats)
    }
}
