package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.legado.app.core.compute.AlignBaseline
import io.legado.app.core.compute.CaptionSlot
import io.legado.app.core.compute.FitMode
import io.legado.app.core.compute.PlatePlacement

/**
 * [LinePageAssembler] 段 → 行 / 页 / 可视页 装配裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖面口径：竖排 ≥2、横排 ≥2、段跨页回指 ≥2、超长段连续跨页 ≥1、图版块占位 ≥2、
 * 空页不产出 ≥1、孤行规则 ≥1、双向映射逐字对齐 ≥2；每条用例标注「改坏哪条生产规则
 * 会让它红」。本文件不跑编译、不接渲染层、不读平台 API。
 *
 * 固定夹具口径：字宽 10px、行高 20px、列间距 10px；横排版心 100×40（10 字 / 行，
 * 2 行 / 页）；竖排版心 60×40（2 字 / 列，3 列 / 页）；孤行用例版心宽 30（3 字 / 行）。
 */
class LinePageAssemblerTest {

    // ─────────────────────────── 夹具 ───────────────────────────

    private fun segment(
        offset: Int,
        text: String,
        kind: ParagraphSegmenter.SegmentKind = ParagraphSegmenter.SegmentKind.BODY,
        breakable: Boolean = true,
        leading: String = "",
    ): ParagraphSegmenter.ParagraphSegment = ParagraphSegmenter.ParagraphSegment(
        offset = offset,
        endOffset = offset + leading.length + text.length,
        kind = kind,
        indentLevel = 0,
        breakableAcrossPages = breakable,
        preserveLeadingWhitespace = leading.isNotEmpty(),
        leadingWhitespace = leading,
        text = text,
        hardWrapped = false,
        marker = if (kind == ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER) text else null,
    )

    private val metrics = LinePageAssembler.AssemblerMetrics(
        lineHeightPx = 20f,
        charWidthPx = 10f,
        columnGapPx = 10f,
    )

    /** 横排版心：10 字 / 行，2 行 / 页。 */
    private val viewportHorizontal = LinePageAssembler.ViewportBox(100f, 40f)

    /** 竖排版心：2 字 / 列，3 列 / 页。 */
    private val viewportVertical = LinePageAssembler.ViewportBox(60f, 40f)

    /** 孤行用例版心：3 字 / 行，2 行 / 页。 */
    private val viewportNarrow = LinePageAssembler.ViewportBox(30f, 40f)

    private fun placement(plateNo: Int) = PlateTextFlowArbiter.PlatePlacement(
        plateNo = plateNo,
        rect = RectCells(0f, 0f, 4f, 2f),
        clearanceCells = PlateTextFlowArbiter.PLATE_BODY_CLEARANCE_CELLS,
        fit = PlateTextFlowArbiter.FitMode.PRESERVED_RATIO,
        scaleRatio = 1f,
        align = PlateTextFlowArbiter.AlignBaseline.MIDDLE,
    )

    private fun plateSlot(segmentIndex: Int, occupiedStrips: Int, plateNo: Int) =
        LinePageAssembler.PlateBlockSlot(
            segmentIndex = segmentIndex,
            occupiedStrips = occupiedStrips,
            plateNo = plateNo,
            placement = placement(plateNo),
            caption = null,
        )

    private fun assemble(
        segments: List<ParagraphSegmenter.ParagraphSegment>,
        viewport: LinePageAssembler.ViewportBox,
        orientation: ParagraphSegmenter.TextOrientation,
        plates: List<LinePageAssembler.PlateBlockSlot> = emptyList(),
    ): LinePageAssembler.AssemblyResult.Paged = LinePageAssembler
        .assemble(segments, metrics, viewport, orientation, plates)
        .let { it as LinePageAssembler.AssemblyResult.Paged }

    // ─────────────────────────── 一、横排覆盖面 ───────────────────────────

    /** 横排单段折两行入一页；改坏流带容量折算会让本用例红。 */
    @Test
    fun horizontal_shortSegment_fitsSinglePage() {
        val segments = listOf(segment(offset = 0, text = "短段八字文字"))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertEquals(1, paged.pages.size)
        val page = paged.pages.first()
        assertEquals(1, page.lines.size)
        assertFalse("段内首行不是跨页续行", page.lines.first().continues)
        assertEquals(0, page.lines.first().stripIndex)
    }

    /** 横排长段折两行一页后续到次页；改坏跨页续排会让本用例红。 */
    @Test
    fun horizontal_longSegment_spillsOntoSecondPage() {
        val text = "一二三四五六七八九十一二三四五六七八九十一二三四五"
        assertEquals(25, text.length)
        val segments = listOf(segment(offset = 0, text = text))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertEquals(2, paged.pages.size)
        assertEquals(1, paged.pages[0].lines.size)
        assertEquals(2, paged.pages[1].lines.size)
        val continued = paged.pages[1].lines.first()
        assertTrue("次页首行标记为跨页续行", continued.continues)
        assertEquals(10, continued.segmentOffsetStart)
    }

    // ─────────────────────────── 二、竖排覆盖面 ───────────────────────────

    /** 竖排五字分三列入一页；改坏竖排容量口径（字 / 列、列 / 页）会让本用例红。 */
    @Test
    fun vertical_fiveChars_flowIntoThreeColumnsOnePage() {
        val segments = listOf(segment(offset = 0, text = "一二三四五"))

        val paged = assemble(segments, viewportVertical, ParagraphSegmenter.TextOrientation.VERTICAL)

        assertEquals(1, paged.pages.size)
        val page = paged.pages.first()
        assertEquals(3, page.lines.size)
        assertEquals(listOf(0, 1, 2), page.lines.map { it.stripIndex })
    }

    /** 竖排八字满三列后续列到次页；改坏竖排跨列续排会让本用例红。 */
    @Test
    fun vertical_eightChars_spillToSecondPageColumn() {
        val segments = listOf(segment(offset = 0, text = "一二三四五六七八"))

        val paged = assemble(segments, viewportVertical, ParagraphSegmenter.TextOrientation.VERTICAL)

        assertEquals(2, paged.pages.size)
        assertEquals(2, paged.pages[0].lines.size)
        assertEquals(2, paged.pages[1].lines.size)
        val continued = paged.pages[1].lines.first()
        assertTrue("次页首列标记为跨页续列", continued.continues)
        assertEquals(4, continued.segmentOffsetStart)
    }

    // ─────────────────────────── 三、段跨页回指 ───────────────────────────

    /** 回指①：同段跨页时次页首行回指同一段 id，段内偏移与上一页末行首尾相接。 */
    @Test
    fun crossPage_sameSegment_nextPageFirstLinePointsBackToSegment() {
        val text = "一二三四五六七八九十一二三四五六七八九十一二三四五"
        val segments = listOf(segment(offset = 0, text = text))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        val lastOfFirst = paged.pages[0].lines.last()
        val firstOfSecond = paged.pages[1].lines.first()
        assertEquals("次页首行回指同一段", lastOfFirst.segmentId, firstOfSecond.segmentId)
        assertEquals("段内偏移首尾相接", lastOfFirst.segmentOffsetEnd, firstOfSecond.segmentOffsetStart)
        assertEquals("全局偏移首尾相接", lastOfFirst.globalEndOffset, firstOfSecond.globalStartOffset)
    }

    /** 回指②：段界跨页时次页首行起于新段段首，不回指上一段；改坏段边界切分会让本用例红。 */
    @Test
    fun crossPage_newSegment_nextPageFirstLineStartsAtSegmentHead() {
        val segments = listOf(
            segment(offset = 0, text = "一二三四五六七八九十一二"),
            segment(offset = 12, text = "后继段文字五"),
        )

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertEquals(2, paged.pages.size)
        val firstOfSecond = paged.pages[1].lines.first()
        assertEquals(1, firstOfSecond.segmentId)
        assertEquals(0, firstOfSecond.segmentOffsetStart)
        assertFalse("新段首行不是续行", firstOfSecond.continues)
    }

    // ─────────────────────────── 四、超长段连续跨页 ───────────────────────────

    /** 超长段连续跨页内排完：偏移无缝无重叠，页内行号（流带序）每页从 0 起续排。 */
    @Test
    fun oversizedParagraph_continuousAcrossPagesOffsetsNoGapNoOverlap() {
        val text = "一二三四五六七八九十一二三四五六七八九十一二三四五"
        val segments = listOf(segment(offset = 0, text = text))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        val allLines = paged.pages.flatMap { it.lines }
        assertEquals(3, allLines.size)
        // 页内流带序号每页从 0 起。
        assertEquals(0, paged.pages[0].lines.first().stripIndex)
        assertEquals(0, paged.pages[1].lines.first().stripIndex)
        // 全局偏移连续：下一带起点 == 上一带终点。
        allLines.zipWithNext { a, b -> assertEquals(a.globalEndOffset, b.globalStartOffset) }
        assertEquals(0, allLines.first().globalStartOffset)
        assertEquals(25, allLines.last().globalEndOffset)
    }

    // ─────────────────────────── 五、图版块占位 ───────────────────────────

    /** 图版①：图版块独占流带，落位引用随页挂载，本页不排文字行。 */
    @Test
    fun plateBlock_occupiesStripsAndAttachesPlacementRef() {
        val segments = listOf(
            segment(offset = 0, text = "正文一段文字"),
            segment(offset = 6, text = "【图：周公辅政图】", kind = ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER, breakable = false),
        )
        val slots = listOf(plateSlot(segmentIndex = 1, occupiedStrips = 2, plateNo = 1))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL, slots)

        assertEquals(2, paged.pages.size)
        val platePage = paged.pages[1]
        assertTrue("图版页不排文字行", platePage.lines.isEmpty())
        assertEquals(1, platePage.plates.size)
        val ref = platePage.plates.first()
        assertEquals(1, ref.plateNo)
        assertEquals(2, ref.occupiedStrips)
        assertNotNull("落位矩形随引用挂载", ref.placement)
        assertEquals(1, ref.placement?.plateNo)
    }

    /** 图版②：图版带图注槽随引用携带；段下标越界的非法槽列入未安置留痕，不静默丢弃。 */
    @Test
    fun plateBlock_captionSlotCarriedAndInvalidSlotRecordedUnmatched() {
        val segments = listOf(
            segment(offset = 0, text = "【图：梦境图】", kind = ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER, breakable = false),
        )
        val caption = PlateTextFlowArbiter.CaptionSlot(
            plateNo = 1,
            text = "梦境图注",
            rect = RectCells(0f, 2f, 4f, 1f),
            samePage = true,
            deferred = false,
            gapCells = PlateTextFlowArbiter.CAPTION_PLATE_GAP_CELLS,
        )
        val validSlot = LinePageAssembler.PlateBlockSlot(
            segmentIndex = 0,
            occupiedStrips = 1,
            plateNo = 1,
            placement = placement(1),
            caption = caption,
        )
        val badSlot = plateSlot(segmentIndex = 99, occupiedStrips = 1, plateNo = 2)

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL, listOf(validSlot, badSlot))

        val ref = paged.pages.first().plates.first()
        assertNotNull("图注槽随引用挂载", ref.caption)
        assertEquals("梦境图注", ref.caption?.text)
        assertEquals(1, paged.unmatchedPlates.size)
        assertEquals(99, paged.unmatchedPlates.first().segmentIndex)
    }

    // ─────────────────────────── 六、空页不产出 ───────────────────────────

    /** 纯空白段不占流带、不出页；改坏空白段折叠会让本用例红。 */
    @Test
    fun blankOnlySegments_produceNoPagesAndEmptyMapping() {
        val segments = listOf(
            segment(offset = 0, text = "", kind = ParagraphSegmenter.SegmentKind.BLANK, breakable = false),
            segment(offset = 1, text = "", kind = ParagraphSegmenter.SegmentKind.BLANK, breakable = false),
        )

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertTrue("空页不产出", paged.pages.isEmpty())
        assertTrue("空清单双向映射", paged.mapping.offsetToLocator.isEmpty())
        assertTrue("空清单反向映射", paged.mapping.locatorToOffset.isEmpty())
        assertNull("区间命中无流带", paged.mapping.locate(0))
    }

    // ─────────────────────────── 七、孤行规则 ───────────────────────────

    /** 孤行：跨页拆分次页将只剩 1 行时回退一行，使次页至少两条流带；改坏寡行回退会让本用例红。 */
    @Test
    fun orphanBackoff_nextPageKeepsAtLeastTwoStrips() {
        // 7 字 / 3 字每行：自然排 0-3、3-6、6-7；若不回退次页只剩 6-7 一行孤行。
        val segments = listOf(segment(offset = 0, text = "一二三四五六七"))

        val paged = assemble(segments, viewportNarrow, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertEquals(2, paged.pages.size)
        assertEquals(2, paged.pages[0].lines.size)
        assertEquals("孤行回退后次页至少两条流带", 2, paged.pages[1].lines.size)
        // 次页两条流带偏移仍连续相接。
        val secondPage = paged.pages[1].lines
        assertEquals(secondPage[0].globalEndOffset, secondPage[1].globalStartOffset)
    }

    // ─────────────────────────── 八、双向映射逐字对齐 ───────────────────────────

    /** 映射①：每条流带起点偏移与定位坐标双向互查一致；区间命中落在同行内。 */
    @Test
    fun mapping_bidirectional_roundTripStartOffsets() {
        val segments = listOf(
            segment(offset = 0, text = "一二三四五六七八九十一二"),
            segment(offset = 12, text = "后继段文字五"),
        )

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        paged.pages.forEach { page ->
            page.lines.forEachIndexed { lineIndex, line ->
                val locator = LinePageAssembler.PageLineLocator(page.pageNumber, lineIndex, line.segmentId)
                assertEquals("定位 → 偏移", line.globalStartOffset, paged.mapping.locatorToOffset[locator])
                assertEquals("偏移 → 定位", locator, paged.mapping.offsetToLocator[line.globalStartOffset])
                val hit = paged.mapping.locate(line.globalStartOffset)
                assertEquals("起点偏移区间命中同行", locator, hit)
                if (line.segmentOffsetEnd > line.segmentOffsetStart) {
                    val middle = line.globalStartOffset + 1
                    assertEquals("行内偏移仍命中同行", locator, paged.mapping.locate(middle))
                }
            }
        }
    }

    /** 映射②：越界偏移不命中任何流带；次页流带反向回查偏移可复算。 */
    @Test
    fun mapping_locateMissesOutOfRangeAndReverseLookupSecondPage() {
        val text = "一二三四五六七八九十一二三四五六七八九十一二三四五"
        val segments = listOf(segment(offset = 0, text = text))

        val paged = assemble(segments, viewportHorizontal, ParagraphSegmenter.TextOrientation.HORIZONTAL)

        assertNull("首行起点之前的偏移不命中", paged.mapping.locate(-1))
        assertNull("末行终点之后的偏移不命中", paged.mapping.locate(text.length + 1))
        val secondPageLine = paged.pages[1].lines.first()
        val locator = LinePageAssembler.PageLineLocator(
            paged.pages[1].pageNumber,
            0,
            secondPageLine.segmentId,
        )
        assertEquals("次页流带反向回查偏移", secondPageLine.globalStartOffset, paged.mapping.locatorToOffset[locator])
    }

    // ─────────────────────────── 九、几何非法兜底 ───────────────────────────

    /** 几何非法：版心宽非正落数据不足分支，不抛异常、不出占位页。 */
    @Test
    fun invalidGeometry_returnsInsufficientData() {
        val segments = listOf(segment(offset = 0, text = "正文"))

        val result = LinePageAssembler.assemble(
            segments = segments,
            metrics = metrics,
            viewport = LinePageAssembler.ViewportBox(0f, 40f),
            orientation = ParagraphSegmenter.TextOrientation.HORIZONTAL,
        )

        assertTrue(result is LinePageAssembler.AssemblyResult.InsufficientData)
        val reason = (result as LinePageAssembler.AssemblyResult.InsufficientData).reason
        assertTrue("原因短句含处置方向", reason.isNotBlank())
    }
}
