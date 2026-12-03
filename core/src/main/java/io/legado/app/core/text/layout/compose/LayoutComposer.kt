package io.legado.app.core.text.layout.compose

import io.legado.app.core.text.layout.floatbox.CandidateLine
import io.legado.app.core.text.layout.floatbox.FloatLayout
import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.floatbox.LayoutMetrics
import io.legado.app.core.text.layout.footnote.FootArea
import io.legado.app.core.text.layout.footnote.FootnotePlanner
import io.legado.app.core.text.layout.footnote.NoteMetrics
import io.legado.app.core.text.layout.justify.CharKind
import io.legado.app.core.text.layout.justify.CharSlot
import io.legado.app.core.text.layout.justify.Indent
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.core.text.layout.justify.JustifyInput
import io.legado.app.core.text.layout.justify.MixedSpacing
import io.legado.app.core.text.layout.linebreak.BreakCandidate
import io.legado.app.core.text.layout.linebreak.BreakRules
import io.legado.app.core.text.layout.linebreak.BrokenLine
import io.legado.app.core.text.layout.linebreak.GlyphMetrics
import io.legado.app.core.text.layout.linebreak.LineBreaker
import io.legado.app.core.text.layout.paginate.PageInsets
import io.legado.app.core.text.layout.paginate.PagedInput
import io.legado.app.core.text.layout.paginate.PagedLine
import io.legado.app.core.text.layout.paginate.Paginator
import io.legado.app.core.text.layout.vertical.VerticalLayout
import io.legado.app.core.text.layout.vertical.VerticalMetrics
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 一次合成的封闭结果：最终版面 + 统计 + 降级留痕。
 *
 * @property plan 可直接绘制的版面计划。
 * @property stats 页数 / 行数 / 平均每页行数 / 降级层。
 * @property degradedAt 流水线掉线降级的层；未降级为 null。
 * @property degradeReason 掉线原因（异常消息或类名）；未降级为 null。
 */
data class ComposeResult(
    val plan: RenderPlan,
    val stats: ComposeStats,
    val degradedAt: ComposeLayer?,
    val degradeReason: String?,
)

/** 生产入口：编排一次「文本 → 可渲染版面」的合成流水线。 */
object LayoutComposer {

    /** 合成入口；同输入重复调用结果一致（各内核无随机、无状态残留）。 */
    fun compose(request: ComposeRequest): ComposeResult = Composer().compose(request)
}

/**
 * 内部编排器。[faultAt] 仅供单测在指定层注入故障，验证降级点名；生产入口不传。
 *
 * 流水线：断行 [LineBreaker] → 行内对齐 [Justifier] → 取向分支（横排直落 /
 * 竖排 [VerticalLayout] 换列）→ 分页 [Paginator] → 图文占位 [FloatLayout] →
 * 脚注 [FootnotePlanner]。任一层抛异常即转 [ComposeFallback] 兜底单页。
 */
internal class Composer(private val faultAt: ComposeLayer? = null) {

    fun compose(request: ComposeRequest): ComposeResult {
        return try {
            val fontSize = request.style.fontSize.coerceAtLeast(1.0)
            val glyphs = GlyphMetrics(
                fullWidth = fontSize,
                halfWidth = fontSize / 2.0,
                compressWidth = fontSize / 4.0,
            )

            val broken = stage(ComposeLayer.LINEBREAK) {
                LineBreaker.breakLines(
                    text = request.text,
                    maxWidth = request.page.width.coerceAtLeast(1.0),
                    metrics = glyphs,
                ).lines
            }

            val aligned = stage(ComposeLayer.JUSTIFY) {
                alignLines(request, broken, glyphs, fontSize)
            }

            val oriented = stage(ComposeLayer.ORIENT) {
                orient(request, aligned, fontSize)
            }

            val paged = stage(ComposeLayer.PAGINATE) {
                paginate(request, oriented)
            }

            val withFloats = stage(ComposeLayer.FLOAT) {
                placeFloats(request, paged)
            }

            val withNotes = stage(ComposeLayer.FOOTNOTE) {
                placeNotes(request, withFloats, fontSize)
            }

            val plan = RenderPlan(withNotes.map { it.plan })
            ComposeResult(plan, ComposeStats.of(plan.pages, null), null, null)
        } catch (fault: StageFault) {
            ComposeFallback.compose(request, fault.layer, fault.message ?: fault.layer.name)
        } catch (t: Throwable) {
            ComposeFallback.compose(
                request,
                ComposeLayer.ORIENT,
                t.message ?: t.javaClass.simpleName,
            )
        }
    }

    /** 单层执行包装：注入故障或内核异常都归到对应层，点名进降级结果。 */
    private fun <T> stage(layer: ComposeLayer, block: () -> T): T {
        if (faultAt == layer) throw StageFault(layer, "injected fault at ${layer.name}")
        return try {
            block()
        } catch (t: Throwable) {
            throw StageFault(layer, t.message ?: t.javaClass.simpleName, t)
        }
    }

    // ── 中间行模型 ────────────────────────────────────────────────────────────

    /** 中间行内单字：字符 + 行内 x + 字身宽；横竖两套取向都折算成这一份几何。 */
    private data class MidChar(val char: Char, val x: Double, val width: Double)

    /**
     * 中间行模型：一段文字 + 原文区间 + 行高 + 逐字几何 + 段首标记。
     *
     * 为什么横排竖排共用这一份而不复制两套流程：方向差异只影响「字符落在哪一列、
     * x 怎么折算」，分页、绕排、脚注、落版只需要「一行有多高、字在哪」。取向分支
     * 负责把各自内核的几何归一成 [MidLine]，下游六步只认本模型；复制两套流程会让
     * 分页 / 绕排规则在横竖两身上各改一遍，边界口径必然漂移。
     */
    private data class MidLine(
        val text: String,
        val start: Int,
        val end: Int,
        val height: Double,
        val chars: List<MidChar>,
        val stretched: Boolean,
        val paragraphStart: Boolean,
    )

    /** 页内行列在中间行序列中的全局序号区间；注锚归属按此区间粗配，不进最终版面。 */
    private data class PageWithSpan(val plan: PagePlan, val lineSpan: IntRange)

    // ── 行内对齐（横排） ────────────────────────────────────────────────────────

    private fun alignLines(
        request: ComposeRequest,
        broken: List<BrokenLine>,
        glyphs: GlyphMetrics,
        fontSize: Double,
    ): List<MidLine> {
        val last = broken.lastIndex
        return broken.mapIndexed { index, line ->
            val isStart = index == 0 || broken[index - 1].kind is BreakCandidate.Forced
            val isEnd = index == last || line.kind is BreakCandidate.Forced
            val slots = line.text.map { CharSlot(it, classify(it)) }
            val input = JustifyInput(
                line = slots,
                isParagraphStart = isStart,
                isParagraphEnd = isEnd,
                availableWidth = request.page.width.toFloat(),
                widthOf = { glyphs.widthOf(it.char).toFloat() },
            )
            val result = Justifier.align(
                input = input,
                mode = request.style.align,
                indent = Indent.Policy(request.style.indentChars.coerceAtLeast(0), hanging = false),
                spacing = MixedSpacing.Policy.ENABLED,
                charWidth = fontSize.toFloat(),
            )
            val midChars = result.slots.map {
                MidChar(it.slot.char, it.x.toDouble(), it.width.toDouble())
            }
            MidLine(
                text = line.text,
                start = line.start,
                end = line.end,
                height = fontSize,
                chars = midChars,
                stretched = result.stretched,
                paragraphStart = isStart,
            )
        }
    }

    /** 字符归类：对齐候选位与混排间隙都按归类裁决；归类口径与 justify 内核枚举对齐。 */
    private fun classify(c: Char): CharKind = when {
        c.isWhitespace() -> CharKind.WHITESPACE
        BreakRules.isLineStartForbidden(c) || BreakRules.isLineEndForbidden(c) -> CharKind.HANZI_PUNCT
        isFullWidth(c) -> CharKind.HANZI
        c.isDigit() -> CharKind.DIGIT
        c.isLetter() -> CharKind.LATIN
        else -> CharKind.OTHER
    }

    private fun isFullWidth(c: Char): Boolean {
        val code = c.code
        return code in 0x4E00..0x9FFF || code in 0x3000..0x303F || code in 0xFF00..0xFFEF
    }

    // ── 取向分支 ──────────────────────────────────────────────────────────────

    private fun orient(request: ComposeRequest, aligned: List<MidLine>, fontSize: Double): List<MidLine> {
        if (request.style.orientation == Orientation.HORIZONTAL) return aligned

        val usable = request.page.height - request.page.topInset - request.page.bottomInset -
            request.page.headerHeight - request.page.footerHeight
        val rowPitch = fontSize + request.style.letterSpacing.coerceAtLeast(0.0)
        val capacity = floor(usable / rowPitch).toInt().coerceAtLeast(1)
        val metrics = VerticalMetrics.of(
            charHeight = fontSize.toFloat(),
            columnCapacity = capacity,
            columnGap = request.style.lineGap.toFloat(),
            charGap = request.style.letterSpacing.toFloat(),
        )
        val result = VerticalLayout.layout(request.text, metrics)

        // 列号 0 为最右列，自右向左递增；按列归组，列内保持原文下标序。
        return result.chars
            .groupBy { it.point.column }
            .toSortedMap()
            .map { (column, placed) ->
                val columnLeft = request.page.width - column * metrics.columnPitch - metrics.columnWidth
                val chars = placed.map {
                    val x = columnLeft + (metrics.columnWidth - metrics.charHeight) / 2f
                    MidChar(it.char, x.toDouble(), metrics.charHeight.toDouble())
                }
                val text = placed.joinToString("") { it.char.toString() }
                MidLine(
                    text = text,
                    start = placed.first().point.charIndex,
                    end = placed.last().point.charIndex + 1,
                    height = placed.size * metrics.rowPitch.toDouble(),
                    chars = chars,
                    stretched = false,
                    paragraphStart = column == 0,
                )
            }
    }

    // ── 分页 ──────────────────────────────────────────────────────────────────

    private fun paginate(request: ComposeRequest, lines: List<MidLine>): List<PageWithSpan> {
        val paged = lines.map {
            PagedLine(
                text = it.text,
                height = ceil(it.height).toInt().coerceAtLeast(1),
                isParagraphStart = it.paragraphStart,
                keepWithNext = false,
                chapterIndex = request.chapterIndex,
            )
        }
        val input = PagedInput(
            lines = paged,
            pageSize = ceil(request.page.height).toInt().coerceAtLeast(1),
            insets = PageInsets(
                top = ceil(request.page.topInset).toInt(),
                bottom = ceil(request.page.bottomInset).toInt(),
            ),
            headerHeight = ceil(request.page.headerHeight).toInt(),
            footerHeight = ceil(request.page.footerHeight).toInt(),
            lineGap = ceil(request.style.lineGap).toInt().coerceAtLeast(0),
        )
        val result = Paginator().paginate(input)

        return result.pages.map { box ->
            val pageLines = (box.firstLineOrdinal..box.lastLineOrdinal).map { lines[it] }
            var y = 0.0
            val placedLines = pageLines.map { mid ->
                val placement = PlacedLine(
                    text = mid.text,
                    start = mid.start,
                    end = mid.end,
                    y = y,
                    height = mid.height,
                    chars = mid.chars.map { CharPlacement(it.char, it.x, it.width) },
                    stretched = mid.stretched,
                )
                y += mid.height + request.style.lineGap.coerceAtLeast(0.0)
                placement
            }
            val anchor = if (placedLines.isEmpty()) {
                IntRange.EMPTY
            } else {
                placedLines.first().start..(placedLines.last().end - 1).coerceAtLeast(0)
            }
            PageWithSpan(
                plan = PagePlan(
                    pageIndex = box.pageIndex,
                    lines = placedLines,
                    floats = emptyList(),
                    footnotes = emptyList(),
                    anchorRange = anchor,
                ),
                lineSpan = box.firstLineOrdinal..box.lastLineOrdinal,
            )
        }
    }

    // ── 图文占位 ──────────────────────────────────────────────────────────────

    private fun placeFloats(request: ComposeRequest, pages: List<PageWithSpan>): List<PageWithSpan> {
        if (request.floats.isEmpty()) return pages
        val bodyLineHeight = request.style.fontSize.coerceAtLeast(1.0)
        val metrics = LayoutMetrics(
            pageWidth = request.page.width.toFloat(),
            pageHeight = request.page.height.toFloat(),
            lineHeight = bodyLineHeight.toFloat(),
        )
        return pages.map { entry ->
            val candidates = entry.plan.lines.mapIndexed { index, line ->
                CandidateLine(index, line.y.toFloat())
            }
            val existing = mutableListOf<FloatRect>()
            val placedFloats = request.floats.map { box ->
                val outcome = FloatLayout.place(box, candidates, metrics, existing)
                if (outcome.placed && outcome.rect != null) {
                    existing += outcome.rect
                    PlacedFloat(outcome.rect, outcome.rowOrdinal, outcome.deferred)
                } else {
                    PlacedFloat(null, outcome.rowOrdinal, deferred = true)
                }
            }
            entry.copy(plan = entry.plan.copy(floats = placedFloats))
        }
    }

    // ── 脚注 ──────────────────────────────────────────────────────────────────

    private fun placeNotes(request: ComposeRequest, pages: List<PageWithSpan>, fontSize: Double): List<PageWithSpan> {
        if (request.notes.isEmpty()) return pages

        val charsPerLine = floor(request.page.width / fontSize).toInt().coerceAtLeast(1)
        val rowsByNote = request.notes.associate { ref ->
            val rows = ceil(ref.noteText.length.toDouble() / charsPerLine).toInt().coerceAtLeast(1)
            ref.noteId to rows
        }
        val noteMetrics = NoteMetrics.of(rowsByNote, fallback = 1)
        val footArea = FootArea(
            maxHeight = request.page.footerHeight.toFloat().coerceAtLeast(0f),
            lineHeight = fontSize.toFloat(),
            separatorHeight = (fontSize / 4.0).toFloat(),
        )

        return pages.map { entry ->
            // 注锚精确到字符坐标归上层索引层；本层按注号序对本页行序号区间做粗配，
            // 放不下的整注由 FootnotePlanner 记 spill 顺延，注文不切。
            val refsOnPage = request.notes.filter { ref -> ref.anchorOrdinal in entry.lineSpan }
            val plan = FootnotePlanner.plan(refsOnPage, footArea, noteMetrics)
            entry.copy(plan = entry.plan.copy(footnotes = plan.placed))
        }
    }

    /** 内部故障留痕：记录掉线层、消息与原始异常，供降级结果点名。 */
    private class StageFault(
        val layer: ComposeLayer,
        override val message: String,
        cause: Throwable? = null,
    ) : Exception(message, cause)
}
