package io.legado.app.core.text.layout.mark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 专名线 / 着重号逐字落位内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：横排挂字下、竖排挂字右、半开区间切段、跨行跨页 continues 对称、
 * 标点跳过不计长、注音行上移半行、书名双线重叠优先顺延、空区间不落位、kind 不串色、统计对账。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class MarkKernelTest {

    /** 夹具参考字身：宽高均 10 格，行高 20 格（半行 10 格）。 */
    private val cellSize = 10f
    private val lineHeight = 20f
    private val offset = 2f

    /** 夹具：单字槽。 */
    private fun cell(
        ordinal: Int,
        x: Float,
        y: Float,
        isPunct: Boolean = false,
        rubySmall: Boolean = false,
        line: Int = 0,
        page: Int = 0,
    ) = GlyphCell(
        ordinal = ordinal, x = x, y = y,
        width = cellSize, height = cellSize,
        isPunct = isPunct, rubySmall = rubySmall,
        lineIndex = line, pageIndex = page,
    )

    /** 夹具：横排行，字沿 x 递增。 */
    private fun hLine(ordinals: List<Int>, line: Int = 0, page: Int = 0): LineFrame =
        LineFrame(
            lineIndex = line, pageIndex = page,
            orientation = Orientation.HORIZONTAL, lineHeight = lineHeight,
            cells = ordinals.mapIndexed { i, o -> cell(o, x = i * cellSize, y = 0f, line = line, page = page) },
        )

    /** 夹具：竖排列，字沿 y 递增。 */
    private fun vColumn(ordinals: List<Int>, line: Int = 0, page: Int = 0): LineFrame =
        LineFrame(
            lineIndex = line, pageIndex = page,
            orientation = Orientation.VERTICAL, lineHeight = lineHeight,
            cells = ordinals.mapIndexed { i, o -> cell(o, x = 0f, y = i * cellSize, line = line, page = page) },
        )

    /** 夹具：区间；样式细线、偏移 [offset]、密度 1。 */
    private fun span(id: Int, start: Int, end: Int, kind: MarkKind) =
        MarkSpan(id, start, end, kind, MarkStyle(thickness = 1f, offset = offset, dotDensity = 1f))

    /** 夹具：跑完整链路 切段 → 避让 → 落位，回传三段结果供断言。 */
    private fun run(spans: List<MarkSpan>, frames: List<LineFrame>): Triple<List<MarkSegment>, AvoidReport, List<Placement>> {
        val segments = MarkSplit.split(spans, frames)
        val report = MarkAvoid.resolve(segments, frames)
        val placements = MarkPlacer.place(report, segments, frames, spans)
        return Triple(segments, report, placements)
    }

    @Test
    fun `横排标记落在字身下方沿水平延展`() {
        val frames = listOf(hLine(listOf(0, 1, 2, 3)))
        val spans = listOf(span(0, 0, 2, MarkKind.PERSON_LINE))

        val (_, _, placements) = run(spans, frames)

        assertEquals(2, placements.size)
        val first = placements.first()
        assertEquals(0, first.ordinal)
        // 横排：x 取字左沿，y 取字身下沿下偏移，长度取字宽。
        assertEquals(0f, first.x, 0.001f)
        assertEquals(cellSize + offset, first.y, 0.001f)
        assertEquals(cellSize, first.length, 0.001f)
        assertEquals(Orientation.HORIZONTAL, frames.first().orientation)
    }

    @Test
    fun `竖排标记落在字身右侧沿纵向延展`() {
        val frames = listOf(vColumn(listOf(0, 1, 2, 3)))
        val spans = listOf(span(0, 0, 2, MarkKind.PLACE_WAVE))

        val (_, _, placements) = run(spans, frames)

        assertEquals(2, placements.size)
        val first = placements.first()
        assertEquals(0, first.ordinal)
        // 竖排：x 取字身右沿外距点，y 取字身上沿，长度取字高。
        assertEquals(cellSize + offset, first.x, 0.001f)
        assertEquals(0f, first.y, 0.001f)
        assertEquals(cellSize, first.length, 0.001f)
    }

    @Test
    fun `区间不跨行时只切一段不收笔标记`() {
        val frames = listOf(hLine(listOf(0, 1, 2, 3)))
        val spans = listOf(span(0, 0, 2, MarkKind.PERSON_LINE))

        val (segments, _, placements) = run(spans, frames)

        assertEquals(1, segments.size)
        val segment = segments.first()
        assertFalse(segment.continuesPrev)
        assertFalse(segment.continuesNext)
        assertEquals(2, placements.size)
    }

    @Test
    fun `跨行切成两段前后续段标记互相对称`() {
        val frames = listOf(hLine(listOf(0, 1), line = 0), hLine(listOf(2, 3), line = 1))
        val spans = listOf(span(0, 0, 4, MarkKind.PERSON_LINE))

        val (segments, _, placements) = run(spans, frames)

        assertEquals(2, segments.size)
        val head = segments[0]
        val tail = segments[1]
        assertEquals(0, head.lineIndex)
        assertEquals(1, tail.lineIndex)
        // 首段：无前段、有后段；尾段：有前段、无后段。
        assertFalse(head.continuesPrev)
        assertTrue(head.continuesNext)
        assertTrue(tail.continuesPrev)
        assertFalse(tail.continuesNext)
        assertEquals(4, placements.size)
    }

    @Test
    fun `跨页切段与跨行同一口径续段标记对称`() {
        val frames = listOf(hLine(listOf(0, 1), page = 0), hLine(listOf(2, 3), page = 1))
        val spans = listOf(span(0, 0, 4, MarkKind.BOOK_DOUBLE))

        val (segments, _, placements) = run(spans, frames)

        assertEquals(2, segments.size)
        assertEquals(0, segments[0].pageIndex)
        assertEquals(1, segments[1].pageIndex)
        assertTrue(segments[0].continuesNext)
        assertTrue(segments[1].continuesPrev)
        assertFalse(segments[0].continuesPrev)
        assertFalse(segments[1].continuesNext)
        assertEquals(4, placements.size)
    }

    @Test
    fun `标点位跳过不计线长长度按实际字数算`() {
        val cells = listOf(
            cell(0, x = 0f, y = 0f),
            cell(1, x = cellSize, y = 0f, isPunct = true),
            cell(2, x = cellSize * 2, y = 0f),
        )
        val frames = listOf(LineFrame(0, 0, Orientation.HORIZONTAL, lineHeight, cells))
        val spans = listOf(span(0, 0, 3, MarkKind.PERSON_LINE))

        val (_, report, placements) = run(spans, frames)

        // 标点位跳过：保留两个非标点字，线长合计为两字宽。
        assertEquals(1, report.skippedPunctCount)
        assertEquals(2, placements.size)
        assertEquals(listOf(0, 2), placements.map { it.ordinal })
        assertEquals(cellSize * 2, placements.sumOf { it.length.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun `注音小字行标记上移半行`() {
        val cells = listOf(
            cell(0, x = 0f, y = 0f),
            cell(1, x = cellSize, y = 0f, rubySmall = true),
        )
        val frames = listOf(LineFrame(0, 0, Orientation.HORIZONTAL, lineHeight, cells))
        val spans = listOf(span(0, 1, 2, MarkKind.DOT))

        val (_, report, placements) = run(spans, frames)

        assertEquals(1, report.rubyShiftedCount)
        assertEquals(1, placements.size)
        val placed = placements.first()
        assertTrue(placed.rubyShifted)
        // 正常下沿偏移 12；上移半行（10）后为 2。
        val normalY = cellSize + offset
        assertEquals(normalY - lineHeight * MarkPlacer.RUBY_SHIFT_RATIO, placed.y, 0.001f)
    }

    @Test
    fun `重叠保留书名单行人名顺延并标重叠`() {
        val frames = listOf(hLine(listOf(0, 1)))
        // 书名双线占第 0 位；人名跨 0、1 两位，第 0 位被挤后顺延到第 1 位。
        val spans = listOf(
            span(0, 0, 1, MarkKind.BOOK_DOUBLE),
            span(1, 0, 2, MarkKind.PERSON_LINE),
        )

        val (_, report, placements) = run(spans, frames)

        assertEquals(1, report.overlappedCount)
        // 书名双线保留在原第 0 位。
        val book = placements.single { it.kind == MarkKind.BOOK_DOUBLE }
        assertEquals(0, book.ordinal)
        // 人名原冲突位留 overlapped 痕，顺延落点在第 1 位。
        val clash = report.cells.single { it.overlapped && it.spanId == 1 }
        assertEquals(0, clash.ordinal)
        assertEquals(1, clash.delayedTo)
        val relief = placements.single { it.spanId == 1 }
        assertEquals(1, relief.ordinal)
        assertTrue(relief.overlapped)
        assertEquals(MarkKind.PERSON_LINE, relief.kind)
    }

    @Test
    fun `空区间不产生任何落位`() {
        val frames = listOf(hLine(listOf(0, 1, 2)))
        val spans = listOf(
            span(0, 0, 0, MarkKind.PERSON_LINE),
            span(1, 2, 1, MarkKind.DOT),
        )

        val (segments, report, placements) = run(spans, frames)

        assertTrue(segments.isEmpty())
        assertTrue(report.cells.isEmpty())
        assertTrue(placements.isEmpty())
        val stats = MarkStats.summarize(spans, segments, report, placements)
        assertEquals(0, stats.spanCount)
        assertEquals(0, stats.placementCount)
    }

    @Test
    fun `多种类并存各自保留种类互不串色`() {
        val frames = listOf(hLine(listOf(0, 1, 2, 3)))
        val spans = listOf(
            span(0, 0, 1, MarkKind.PERSON_LINE),
            span(1, 2, 3, MarkKind.PLACE_WAVE),
        )

        val (_, _, placements) = run(spans, frames)

        assertEquals(2, placements.size)
        val first = placements.first { it.spanId == 0 }
        val second = placements.first { it.spanId == 1 }
        assertEquals(MarkKind.PERSON_LINE, first.kind)
        assertEquals(MarkKind.PLACE_WAVE, second.kind)
        assertEquals(0, first.ordinal)
        assertEquals(2, second.ordinal)
    }

    @Test
    fun `统计计数与输入裁决逐项一致`() {
        val cells = listOf(
            cell(0, x = 0f, y = 0f),
            cell(1, x = cellSize, y = 0f, isPunct = true),
            cell(2, x = cellSize * 2, y = 0f, rubySmall = true),
            cell(3, x = cellSize * 3, y = 0f),
        )
        val frames = listOf(LineFrame(0, 0, Orientation.HORIZONTAL, lineHeight, cells))
        val spans = listOf(
            span(0, 0, 3, MarkKind.PERSON_LINE),
            span(1, 3, 4, MarkKind.PERSON_LINE),
            span(2, 0, 1, MarkKind.BOOK_DOUBLE),
        )

        val (segments, report, placements) = run(spans, frames)
        val stats = MarkStats.summarize(spans, segments, report, placements)

        assertEquals(3, stats.spanCount)
        assertEquals(2, stats.byKind[MarkKind.PERSON_LINE])
        assertEquals(1, stats.byKind[MarkKind.BOOK_DOUBLE])
        assertEquals(0, stats.byKind[MarkKind.RING])
        assertEquals(segments.size, stats.segmentCount)
        assertEquals(1, report.skippedPunctCount)
        assertEquals(1, report.rubyShiftedCount)
        assertEquals(2, stats.avoidedCount)
        assertEquals(1, report.overlappedCount)
        assertEquals(placements.size, stats.placementCount)
    }
}
