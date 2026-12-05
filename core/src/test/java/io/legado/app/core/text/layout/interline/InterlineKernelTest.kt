package io.legado.app.core.text.layout.interline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双行夹注内核单测：槽序、句读换槽、比例折算、行高封顶与回收、双行同页断、
 * 超页降级单行、嵌套缩档、空注兜底与统计一致。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class InterlineKernelTest {

    private fun span(text: String, ordinal: Int = 0, nested: Boolean = false) =
        InterlineSpan(text = text, attachOrdinal = ordinal, nested = nested)

    private fun splitOf(s: InterlineSpan, charsPerSlot: Int = 4) =
        InterlineSplit.split(s, charsPerSlot)

    /** ① 左槽排满再排右槽：八字分两槽，左四右四成对。 */
    @Test
    fun `① 左槽排满再排右槽`() {
        val pairs = splitOf(span("一二三四五六七八"))

        assertEquals(1, pairs.size)
        assertEquals("一二三四", pairs[0].left)
        assertEquals("五六七八", pairs[0].right)
        assertFalse(pairs[0].singleLine)
    }

    /** ② 末行右槽可为空：注文不足一槽时只占左槽，右槽留空不留虚字。 */
    @Test
    fun `② 末行右槽可为空`() {
        val pairs = splitOf(span("五"))

        assertEquals(1, pairs.size)
        assertEquals("五", pairs[0].left)
        assertEquals("", pairs[0].right)
        assertTrue(pairs[0].singleLine)
    }

    /** ②附 有余字进右槽：五字四槽，右槽收尾字。 */
    @Test
    fun `②附 尾字进右槽不悬空`() {
        val pairs = splitOf(span("一二三四五"))

        assertEquals("一二三四", pairs[0].left)
        assertEquals("五", pairs[0].right)
        assertFalse(pairs[0].singleLine)
    }

    /** ③ 句读处优先换槽：容量窗口内最后一个句读之后断开，不在实字中间硬切。 */
    @Test
    fun `③ 句读处优先换槽不硬切实字`() {
        val pairs = splitOf(span("关关雎鸠，在河之洲。窈窕淑女，君子好逑。"), charsPerSlot = 7)

        assertEquals("关关雎鸠，", pairs[0].left)
        assertTrue(pairs[0].right.startsWith("在河之洲。"))
    }

    /** ④ 小字尺寸按比例折算：正文 20、比例 0.5，小字 10。 */
    @Test
    fun `④ 小字尺寸按比例折算`() {
        val spec = InterlineMetricsSpec(bodyTextSize = 20f, bodyLineHeight = 20f, ratio = 0.5f)
        val metrics = InterlineMetricsFactory.measure(spec, span("注"))

        assertEquals(10f, metrics.smallTextSize, 1e-6f)
        assertEquals(0.5f, metrics.effectiveRatio, 1e-6f)
        assertFalse(metrics.tightened)
    }

    /** ⑤ 双行总高不超正文行高：默认比例下两行小字合占一行正文高。 */
    @Test
    fun `⑤ 双行总高不超正文行高`() {
        val spec = InterlineMetricsSpec(bodyTextSize = 20f, bodyLineHeight = 20f, ratio = 0.5f)
        val metrics = InterlineMetricsFactory.measure(spec, span("注"))

        assertTrue(metrics.pairHeight <= 20f)
        assertEquals(20f, metrics.pairHeight, 1e-6f)
    }

    /** ⑥ 超高按比例回收并标 tightened：比例 0.8 压到两行合占一行高。 */
    @Test
    fun `⑥ 超高按比例回收并标 tightened`() {
        val spec = InterlineMetricsSpec(bodyTextSize = 20f, bodyLineHeight = 20f, ratio = 0.8f)
        val metrics = InterlineMetricsFactory.measure(spec, span("注"))

        assertTrue(metrics.tightened)
        assertTrue(metrics.effectiveRatio < 0.8f)
        assertTrue(metrics.pairHeight <= 20f)
        assertEquals(20f, metrics.pairHeight, 1e-6f)
    }

    /** ⑦ 跨页双行同页断并标 continued：整对下推新页，同注续排首对标 continued。 */
    @Test
    fun `⑦ 跨页双行同页断开续排标 continued`() {
        val pager = InterlinePager(pairsPerPage = 2, singleRowsPerPage = 2, singleCharsPerRow = 4)
        val spans = listOf(
            span("甲乙丙丁", ordinal = 0),
            span("戊己庚辛壬癸甲乙丙丁", ordinal = 1),
        )
        val result = pager.paginate(spans, { splitOf(it) }, listOf(false, false))

        assertEquals(2, result.pageCount)
        assertEquals(2, result.pages[0].pairs.size)
        assertEquals(1, result.pages[1].pairs.size)
        assertFalse(result.pages[0].pairs[0].continued)
        assertFalse(result.pages[0].pairs[1].continued)
        assertTrue(result.pages[1].pairs[0].continued)
        assertFalse(result.entries[1].degradedSingle)
    }

    /** ⑧ 注文超整页降级单行标 degradedSingle：右槽恒空，按行跨页流动。 */
    @Test
    fun `⑧ 超整页注文降级单行标 degradedSingle`() {
        val pager = InterlinePager(pairsPerPage = 1, singleRowsPerPage = 2, singleCharsPerRow = 4)
        val text = "一二三四五六七八九十一二三四五六七八九十"
        val result = pager.paginate(listOf(span(text, ordinal = 0)), { splitOf(it) }, listOf(false))

        assertTrue(result.entries[0].degradedSingle)
        val placed = result.pages.flatMap { it.pairs }
        assertTrue(placed.all { it.degradedSingle })
        assertTrue(placed.all { it.pair.right.isEmpty() })
        assertTrue(result.pageCount >= 2)
    }

    /** ⑨ 嵌套注标 nested 且尺寸更小：注中注在普通小字上再乘嵌套比例。 */
    @Test
    fun `⑨ 嵌套注标 nested 且字号更小`() {
        val spec = InterlineMetricsSpec(
            bodyTextSize = 20f, bodyLineHeight = 20f, ratio = 0.5f, nestedRatio = 0.75f,
        )
        val plainSpan = span("注")
        val nestedSpan = span("注", nested = true)
        val plain = InterlineMetricsFactory.measure(spec, plainSpan)
        val nested = InterlineMetricsFactory.measure(spec, nestedSpan)

        assertTrue(nestedSpan.nested)
        assertEquals(10f, plain.smallTextSize, 1e-6f)
        assertEquals(7.5f, nested.smallTextSize, 1e-6f)
        assertTrue(nested.smallTextSize < plain.smallTextSize)
    }

    /** ⑩ 空注不产生槽：空串与纯空白均不产槽、不产对、不产页。 */
    @Test
    fun `⑩ 空注不产生槽与页`() {
        val empty = span("")
        val blank = span("   ")

        assertTrue(InterlineSpan.slotOf(empty, 4).isEmpty())
        assertTrue(splitOf(empty).isEmpty())
        assertTrue(splitOf(blank).isEmpty())

        val pager = InterlinePager(pairsPerPage = 2, singleRowsPerPage = 2, singleCharsPerRow = 4)
        val result = pager.paginate(listOf(empty, blank), { splitOf(it) }, listOf(false, false))

        assertTrue(result.pages.isEmpty())
        assertEquals(0, InterlineStats.of(result).noteCount)
    }

    /** ⑪ 统计与输入一致：注条、槽对、回收、续排、降级、嵌套逐项对账。 */
    @Test
    fun `⑪ 统计与输入落位一致`() {
        val spans = listOf(
            span("甲乙丙丁", ordinal = 0),
            span("戊己庚辛壬癸甲乙丙丁", ordinal = 1),
            span("嵌套注文", ordinal = 2, nested = true),
        )
        val pager = InterlinePager(pairsPerPage = 2, singleRowsPerPage = 2, singleCharsPerRow = 4)
        val result = pager.paginate(spans, { splitOf(it) }, listOf(false, true, false))
        val stats = InterlineStats.of(result)

        assertEquals(3, stats.noteCount)
        assertEquals(4, stats.pairCount)
        assertEquals(1, stats.tightenedCount)
        assertEquals(1, stats.continuedCount)
        assertEquals(0, stats.degradedSingleCount)
        assertEquals(1, stats.nestedCount)
    }

    /** ⑫ 槽序交替：槽归属左、右、左、右，与切槽成对口径一致。 */
    @Test
    fun `⑫ 槽归属左右交替`() {
        val slots = InterlineSpan.slotOf(span("一二三四五六七八九十一二三四"), charsPerSlot = 4)

        assertEquals(
            listOf(InterlineSlot.LEFT, InterlineSlot.RIGHT, InterlineSlot.LEFT, InterlineSlot.RIGHT),
            slots,
        )
    }

    /** ⑬ 空输入直出零页空统计；重复分页结果确定一致。 */
    @Test
    fun `⑬ 空排版零页空统计且分页确定性`() {
        val pager = InterlinePager(pairsPerPage = 2, singleRowsPerPage = 2, singleCharsPerRow = 4)
        val empty = pager.paginate(emptyList(), { splitOf(it) }, emptyList())

        assertEquals(0, empty.pageCount)
        assertEquals(InterlineStats.Empty, InterlineStats.of(empty))

        val spans = listOf(span("甲乙丙丁戊己", ordinal = 0))
        val first = pager.paginate(spans, { splitOf(it) }, listOf(false))
        val second = pager.paginate(spans, { splitOf(it) }, listOf(false))
        assertEquals(
            first.pages.flatMap { it.pairs }.map { it.pair.left + it.pair.right },
            second.pages.flatMap { it.pairs }.map { it.pair.left + it.pair.right },
        )
    }
}
