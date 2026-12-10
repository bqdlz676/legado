package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.VerticalPage
import kotlin.math.abs

/**
 * 选区来源桥（N05）：竖排引擎字符流下标 ↔ 章正文文本下标 的对齐层（纯 JVM，无 Android / Compose 依赖）。
 *
 * 为什么需要这一层（断点事实，不修复即整条选区链不通）：
 *  - 引擎 [VerticalPage] 的 `CharCell.offset` 口径是「章节字符流下标，按发出顺序 0 起，
 *    **不含换行 / 空白占位**，且**章节标题字排在最前**」
 *    （`vertical/VerticalModels.kt:20-22`、`vertical/VerticalPaginator.kt:57-121`）；
 *  - 而 [BookHighlight] 的 `chapterPos / bookText`、[io.legado.app.help.HighlightAnchor.reanchor]
 *    的输入口径是「章正文文本下标」，含换行与空白（`data/entities/BookHighlight.kt:86-95`、
 *    `help/HighlightAnchor.kt:9-20`）；
 *  - 两套下标差「标题字数 + 全部空白数」，直接互用会让摘录错位（选区偏移被当正文下标去
 *    `substring`）——这正是 N05 链断在「正文选中文本 → 高亮内核」处的第一处硬伤。
 *
 * 本件只做纯函数换算，不持有页面 / 章 / 引擎，不落库、不绘制：
 *  1. [of]：把（标题 + 正文）折成 [BodyStream]，给出「流下标 → 正文下标」映射与正文段落表；
 *  2. [glyphsOf]：把引擎当前页字位折成 [InkGlyphSlot]，**偏移一律换成正文下标**，
 *     于是 [InkSelectionCore] / [InkHighlightCore] / [InkHighlightRenderCore] 全部沿用正文坐标，
 *     摘录 `bodyText.substring(start, end)` 天然带上换行（段末换行口径同旧 `getSelectedText`）；
 *  3. [boxOfBody] / [pageBodyRange]：正文下标 → 字位方框、当前页正文区间（覆盖层与渲染带用）。
 *
 * 标题字不产生可选槽（旧口径标题行拒绝选中：`ContentTextView.kt:1709`），
 * 长按标题的拒绝由调用侧先查 [BodyStream.isTitle] 完成。
 */
object InkSelectionSource {

    /** 正文段落区间：正文下标，[start] 含、[endExclusive] 不含。 */
    data class BodyParagraph(val start: Int, val endExclusive: Int)

    /** 字位方框（px，屏幕左上原点）；与 Compose `Rect` 解耦，便于纯 JVM 单测。 */
    data class GlyphBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * 本章文本流：引擎字符流（标题字在前、逐字去空白）→ 正文文本下标 的映射。
     *
     * @param bodyText 章正文原文（含换行 / 空白），高亮摘录口径的唯一来源。
     * @param title 归一后的章标题（去首尾空白）；引擎标题列逐字去空白上屏。
     * @param titleCellCount 标题字位数（= 标题去空白后长度），流下标 `< titleCellCount` 即标题字。
     * @param bodyIndexOfStream 流下标 → 正文下标；标题字为 -1。
     * @param paragraphs 正文段落表（按起点升序，只含非空段）。
     */
    class BodyStream internal constructor(
        val bodyText: String,
        val title: String,
        val titleCellCount: Int,
        private val bodyIndexOfStream: IntArray,
        val paragraphs: List<BodyParagraph>,
    ) {
        /** 流总长（标题字 + 正文字位，去空白后）。 */
        val cellCount: Int get() = bodyIndexOfStream.size

        /** 无任何字位（空章）。 */
        val isEmpty: Boolean get() = bodyIndexOfStream.isEmpty()

        /** 流下标是否落在标题字区。 */
        fun isTitle(streamOffset: Int): Boolean =
            streamOffset >= 0 && streamOffset < titleCellCount

        /** 流下标 → 正文下标；标题字 / 越界返回 -1。 */
        fun bodyIndexOf(streamOffset: Int): Int =
            if (streamOffset >= 0 && streamOffset < bodyIndexOfStream.size) {
                bodyIndexOfStream[streamOffset]
            } else {
                -1
            }

        /** 正文下标 → 不小于它的首个流下标（跳过换行 / 空白靶位）；无则 -1。 */
        fun streamOfBody(bodyIndex: Int): Int {
            if (bodyIndex < 0 || bodyIndexOfStream.isEmpty()) return -1
            var low = 0
            var high = bodyIndexOfStream.lastIndex
            var found = -1
            while (low <= high) {
                val mid = (low + high) ushr 1
                if (bodyIndexOfStream[mid] >= bodyIndex) {
                    found = mid
                    high = mid - 1
                } else {
                    low = mid + 1
                }
            }
            return found
        }

        /** 正文下标所在段落；越界返回 null。 */
        fun paragraphAt(bodyIndex: Int): BodyParagraph? =
            paragraphs.lastOrNull { bodyIndex >= it.start }

        /** 取正文片段（含段间换行）；越界自动夹取，不抛异常。 */
        fun excerpt(start: Int, endExclusive: Int): String {
            if (bodyText.isEmpty()) return ""
            val from = start.coerceIn(0, bodyText.length)
            val to = endExclusive.coerceIn(from, bodyText.length)
            return bodyText.substring(from, to)
        }
    }

    /**
     * Java 空白口径判定（[Character.isWhitespace]）。
     *
     * 注意：Kotlin 内建 [Char.isWhitespace] 在 JVM 上是
     * `Character.isWhitespace(this) || Character.isSpaceChar(this)` 的并集，
     * 会把 NBSP（U+00A0）、U+2007、U+202F 一并判成空白；而 W8-A 条目要求按
     * Java `Character.isWhitespace` 口径产字位——NBSP 不是 Java 空白，照常产字位。
     * 因此产字位 / 段首段尾裁剪一律走本判定，不直接用 [Char.isWhitespace]。
     */
    private fun javaWhitespace(ch: Char): Boolean = Character.isWhitespace(ch)

    /**
     * 折叠（标题 + 正文）为 [BodyStream]。
     *
     * 折叠口径与引擎排版逐字对齐（`VerticalPaginator.kt:84-121`）：
     *  - 标题：`title.trim()` 后逐字发出，空白字不产生字位；
     *  - 正文：按 `'\n'` 分段，每段 `trim()` 后逐字发出，空白字不产生字位；
     *  - 空段（trim 后为空）整段跳过，与引擎跳过空段一致。
     */
    fun of(title: String?, bodyText: String): BodyStream {
        val normalizedTitle = title?.trim().orEmpty()
        val streamToBody = ArrayList<Int>(bodyText.length + normalizedTitle.length)
        val paragraphs = ArrayList<BodyParagraph>()
        var titleCells = 0
        for (ch in normalizedTitle) {
            if (javaWhitespace(ch)) continue
            streamToBody.add(-1)
            titleCells++
        }
        var lineStart = 0
        for (raw in bodyText.split('\n')) {
            var start = 0
            var end = raw.length
            while (start < end && javaWhitespace(raw[start])) start++
            while (end > start && javaWhitespace(raw[end - 1])) end--
            var paragraphStart = -1
            var paragraphEnd = -1
            for (index in start until end) {
                val ch = raw[index]
                if (javaWhitespace(ch)) continue
                val bodyIndex = lineStart + index
                streamToBody.add(bodyIndex)
                if (paragraphStart < 0) paragraphStart = bodyIndex
                paragraphEnd = bodyIndex + 1
            }
            if (paragraphStart >= 0) paragraphs.add(BodyParagraph(paragraphStart, paragraphEnd))
            lineStart += raw.length + 1
        }
        return BodyStream(
            bodyText = bodyText,
            title = normalizedTitle,
            titleCellCount = titleCells,
            bodyIndexOfStream = streamToBody.toIntArray(),
            paragraphs = paragraphs,
        )
    }

    /**
     * 引擎当前页字位 → 选区槽表（偏移已换成正文下标，按偏移升序）。
     *
     * 标题字位不产生槽（不可选）；正文空白位本就无字位，因此槽偏移之间存在「洞」，
     * 夹取 / 拖动由 [InkSelectionCore.clampAnchor] 就近吸附，摘录仍按正文包络取整段文本。
     */
    fun glyphsOf(page: VerticalPage?, stream: BodyStream?): List<InkGlyphSlot> {
        if (page == null || stream == null || stream.isEmpty) return emptyList()
        val slots = ArrayList<InkGlyphSlot>(page.columns.size * 16)
        for (column in page.columns) {
            for (cell in column.cells) {
                val bodyIndex = stream.bodyIndexOf(cell.offset)
                if (bodyIndex < 0) continue
                val paragraph = stream.paragraphAt(bodyIndex) ?: continue
                slots.add(
                    InkGlyphSlot(
                        offset = bodyIndex,
                        pageIndex = page.pageIndex,
                        paragraphStart = paragraph.start,
                        paragraphEnd = paragraph.endExclusive,
                        char = cell.char,
                        isTitle = false,
                    )
                )
            }
        }
        slots.sortBy { it.offset }
        return slots
    }

    /** 正文下标 → 正文字位方框；页面未就绪 / 无字位返回 null（覆盖层不落空框）。 */
    fun boxOfBody(page: VerticalPage?, stream: BodyStream?, bodyIndex: Int): GlyphBox? {
        if (page == null || stream == null) return null
        var best: GlyphBox? = null
        var bestDistance = Int.MAX_VALUE
        for (column in page.columns) {
            for (cell in column.cells) {
                val cellBody = stream.bodyIndexOf(cell.offset)
                if (cellBody < 0) continue
                val distance = abs(cellBody - bodyIndex)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = GlyphBox(
                        left = cell.x,
                        top = cell.y,
                        right = cell.x + cell.width,
                        bottom = cell.y + cell.height,
                    )
                }
            }
        }
        return best
    }

    /**
     * 逐行字框（跨行高亮的**正确**画法，替代首末字框并集的大矩形）。
     *
     * 按「列」分组——竖排版式一列即一行；每列只取 `[startBody, endBodyExclusive)` 内的字位，
     * 再取该列子集的并集框。行缝（字身空档）与短行右侧留白因此不会被填满。
     *
     * @return 每行一个框，顺序同 `page.columns`；无字位 / 空区间返回空表。
     */
    fun lineRectsOf(
        page: VerticalPage?,
        stream: BodyStream?,
        startBody: Int,
        endBodyExclusive: Int,
    ): List<GlyphBox> {
        if (page == null || stream == null) return emptyList()
        if (endBodyExclusive <= startBody) return emptyList()
        val out = ArrayList<GlyphBox>(page.columns.size)
        for (column in page.columns) {
            var left = Float.MAX_VALUE
            var top = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var bottom = -Float.MAX_VALUE
            for (cell in column.cells) {
                val body = stream.bodyIndexOf(cell.offset)
                if (body < startBody || body >= endBodyExclusive) continue
                if (cell.x < left) left = cell.x
                if (cell.y < top) top = cell.y
                if (cell.x + cell.width > right) right = cell.x + cell.width
                if (cell.y + cell.height > bottom) bottom = cell.y + cell.height
            }
            if (right > left && bottom > top) {
                out.add(GlyphBox(left = left, top = top, right = right, bottom = bottom))
            }
        }
        return out
    }

    /** 引擎当前页覆盖的正文区间（含首字、到末字后一位）；页无正文字位返回 null。 */
    fun pageBodyRange(page: VerticalPage?, stream: BodyStream?): IntRange? {
        if (page == null || stream == null) return null
        var min = Int.MAX_VALUE
        var max = -1
        for (column in page.columns) {
            for (cell in column.cells) {
                val bodyIndex = stream.bodyIndexOf(cell.offset)
                if (bodyIndex < 0) continue
                if (bodyIndex < min) min = bodyIndex
                if (bodyIndex > max) max = bodyIndex
            }
        }
        if (max < 0) return null
        return min until (max + 1)
    }

    /**
     * 归一化：入参草稿已是开区间 `[start, end)`（`end` = 末字后一位，不含端），本处只把两端
     * 夹进正文长度并按正文重取摘录，不再做含端 → 不含端的 +1 换算。
     *
     * 口径依据：《行为规格-选中段来源.md》§3 —— 选区 `[start, end)` 不含端，
     * `InkSelectionModel.length = end.offset - start.offset`；`InkHighlightCore` /
     * `HighlightAnchor.reanchor` 以 `end - start == bookText.length` 为等长前置。
     * 核心件本版（`InkSelectionCore.snap/drag`）产出的 `end` 已是开区间右端，故这里只夹取。
     */
    fun toExclusive(raw: InkSelectionDraft, bodyText: String): InkSelectionDraft {
        val start = raw.start.offset.coerceIn(0, bodyText.length)
        val endExclusive = raw.end.offset.coerceIn(start, bodyText.length)
        return raw.copy(
            start = InkSelectionAnchor(start, raw.start.pageIndex),
            end = InkSelectionAnchor(endExclusive, raw.end.pageIndex),
            selectedText = bodyText.substring(start, endExclusive),
        )
    }

    /** 不含端草稿 → 核心件含端入参（拖动换算用）；端不早于起点。 */
    fun toInclusive(draft: InkSelectionDraft): InkSelectionDraft =
        draft.copy(
            end = InkSelectionAnchor(
                (draft.end.offset - 1).coerceAtLeast(draft.start.offset),
                draft.end.pageIndex,
            ),
            selectedText = "",
        )
}
