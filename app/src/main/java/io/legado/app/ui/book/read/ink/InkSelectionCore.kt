package io.legado.app.ui.book.read.ink

import java.text.BreakIterator
import java.util.Locale
import kotlin.math.abs

/**
 * 选区状态机纯 JVM 核心（无 Android / View 依赖，可离线单测）。
 *
 * 搬迁口径对照旧面：
 *  - 长按选词：`ReadView.onLongPress`（旧 `ReadView.kt:710-795`）；
 *  - 词边界吸附：`BreakIterator.getWordInstance`（旧 `ReadView.kt:225,763-772`）；
 *  - 整段吸附：`visibleParagraphRange` / `selectableParagraphRange`（旧 `ReadView.kt:98-120,720-737`）；
 *  - 手柄拖动与反向交换：`selectStartMove` / `selectEndMove`（旧 `ContentTextView.kt:696-739`）；
 *  - 列边界夹取：起点列 `max(0, …)`、终点列 `min(…, lastIndex)`（旧 `ContentTextView.kt:930,956`）；
 *  - 选区可见性 / 新建门禁：`getSelectedText` 与 `createHighlight` 校验（旧
 *    `ContentTextView.kt:1084-1128,1702-1727`）。
 *
 * 本件只裁决偏移 / 粒度 / 可见性；字位表由 View 层灌入，落库由 [InkHighlightCore]
 * 与控制器经 `ReadBook` 既有方法完成，core 不碰持久化。
 *
 * 选区口径（不含端，见《行为规格-选中段来源.md》§3）：
 *  - [InkSelectionDraft.start] 为含端左界，[InkSelectionDraft.end] 为**开区间右端**
 *    （末字后一位，不含）；[InkSelectionModel.length] = `end.offset - start.offset`。
 *  - 终点锚点的偏移直接保留开区间右端数值；其页序号取末字所在页：先查
 *    `offset == end - 1` 的字位，取不到再取 `offset < end` 的最近字位，兜底 `glyphs.last()`。
 */
object InkSelectionCore {

    /** 字位表为空时是否无可选内容（空态兜底）。 */
    fun isEmpty(glyphs: List<InkGlyphSlot>): Boolean = glyphs.isEmpty()

    /**
     * 把触控偏移夹取到最近的有效字位；空字位表返回 null（落空不抛异常）。
     * 对应旧列边界夹取：起点不小于首列、终点不大于末列。
     */
    fun clampAnchor(glyphs: List<InkGlyphSlot>, offset: Int): InkSelectionAnchor? {
        if (glyphs.isEmpty()) return null
        val rangeStart = glyphs.first().offset
        val rangeEnd = glyphs.last().offset
        val clamped = offset.coerceIn(rangeStart, rangeEnd)
        val slot = glyphs.minByOrNull { abs(it.offset - clamped) } ?: return null
        return InkSelectionAnchor(slot.offset, slot.pageIndex)
    }

    /**
     * 长按落点吸附出选区草稿。
     *
     * @param glyphs 本章可视字位表（按偏移升序）。
     * @param bodyText 章正文（不含标题），用于提取选中文本与词边界。
     * @param hitOffset 落点章正文偏移。
     * @param level 期望粒度；[selectParagraph] 为真时升级为段级（旧偏好
     *    `AppConfig.longPressSelectParagraph`，旧 `ReadView.kt:720`）。
     * @param selectParagraph 长按是否整段选择（偏好灌入，core 不读偏好存储）。
     */
    fun snap(
        glyphs: List<InkGlyphSlot>,
        bodyText: String,
        hitOffset: Int,
        level: InkSelectionLevel,
        selectParagraph: Boolean,
    ): InkSelectionDraft? {
        val hit = clampAnchor(glyphs, hitOffset) ?: return null
        val slot = glyphs.first { it.offset == hit.offset }
        val effectiveLevel = if (selectParagraph) InkSelectionLevel.PARAGRAPH else level
        val (start, end) = when (effectiveLevel) {
            InkSelectionLevel.GLYPH -> glyphBounds(bodyText, slot.offset)
            InkSelectionLevel.WORD -> wordBounds(bodyText, slot.offset)
            InkSelectionLevel.PARAGRAPH -> paragraphBounds(slot)
        }
        val startSlot = glyphs.firstOrNull { it.offset == start } ?: glyphs.first()
        val endSlot = endPageSlot(glyphs, end)
        val text = bodyText.substring(
            start.coerceIn(0, bodyText.length),
            end.coerceIn(0, bodyText.length),
        )
        return InkSelectionDraft(
            start = InkSelectionAnchor(startSlot.offset, startSlot.pageIndex),
            end = InkSelectionAnchor(end, endSlot.pageIndex),
            level = effectiveLevel,
            selectedText = text,
        )
    }

    /** 拖起点手柄：落点不晚于终点则前移起点；越过终点则交叉交换（旧反向光标口径）。 */
    fun dragStart(
        glyphs: List<InkGlyphSlot>,
        bodyText: String,
        draft: InkSelectionDraft,
        newOffset: Int,
    ): InkSelectionDraft? = drag(glyphs, bodyText, draft, movedEnd = false, newOffset)

    /** 拖终点手柄：落点不早于起点则后移终点；越过起点则交叉交换。 */
    fun dragEnd(
        glyphs: List<InkGlyphSlot>,
        bodyText: String,
        draft: InkSelectionDraft,
        newOffset: Int,
    ): InkSelectionDraft? = drag(glyphs, bodyText, draft, movedEnd = true, newOffset)

    private fun drag(
        glyphs: List<InkGlyphSlot>,
        bodyText: String,
        draft: InkSelectionDraft,
        movedEnd: Boolean,
        newOffset: Int,
    ): InkSelectionDraft? {
        val anchor = clampAnchor(glyphs, newOffset) ?: return null
        var start = draft.start.offset
        var end = draft.end.offset
        var flipped = draft.flipped
        if (movedEnd) {
            if (anchor.offset < start) {
                flipped = true
                end = start
                start = anchor.offset
            } else {
                end = anchor.offset
                flipped = false
            }
        } else {
            if (anchor.offset > end) {
                flipped = true
                start = end
                end = anchor.offset
            } else {
                start = anchor.offset
                flipped = false
            }
        }
        val startSlot = glyphs.firstOrNull { it.offset == start } ?: glyphs.first()
        val endSlot = endPageSlot(glyphs, end)
        val text = bodyText.substring(
            start.coerceIn(0, bodyText.length),
            end.coerceIn(0, bodyText.length),
        )
        return draft.copy(
            start = InkSelectionAnchor(startSlot.offset, startSlot.pageIndex),
            end = InkSelectionAnchor(end, endSlot.pageIndex),
            selectedText = text,
            flipped = flipped,
        )
    }

    /**
     * 终点锚点页序号字位查询：开区间右端 `end` 不对应字位，末字即 `end - 1` 位；
     * 查不到 `end - 1` 字位时退到 `offset < end` 的最近字位，再兜底末槽。
     */
    private fun endPageSlot(glyphs: List<InkGlyphSlot>, end: Int): InkGlyphSlot =
        glyphs.lastOrNull { it.offset == end - 1 }
            ?: glyphs.lastOrNull { it.offset < end }
            ?: glyphs.last()

    /** 选区菜单是否可弹出：草稿存在且选区非空（旧 UP / CANCEL 有选区即出菜单，`ReadView.kt:465-466`）。 */
    fun selectMenuVisible(draft: InkSelectionDraft?): Boolean =
        draft != null && draft.length > 0

    /** 新建高亮门禁：选区非空且摘录含可高亮文本（旧 `createHighlight` 校验，`ContentTextView.kt:1722-1724`）。 */
    fun canCreateHighlight(draft: InkSelectionDraft?): Boolean =
        draft != null && draft.length > 0 && draft.hasHighlightableText

    /** 正文偏移 → 布局偏移（加标题长度；旧 `BookHighlight.kt:72-78`）。 */
    fun toLayoutPosition(bodyOffset: Int, titleLength: Int): Int =
        bodyOffset + titleLength.coerceAtLeast(0)

    /** 布局偏移 → 正文偏移（扣标题长度，下限 0；旧 `BookHighlight.kt:86-89`）。 */
    fun toBodyOffset(layoutOffset: Int, titleLength: Int): Int =
        (layoutOffset - titleLength.coerceAtLeast(0)).coerceAtLeast(0)

    private fun glyphBounds(bodyText: String, offset: Int): Pair<Int, Int> {
        if (bodyText.isEmpty()) return offset to offset
        val clamped = offset.coerceIn(0, bodyText.length - 1)
        return clamped to clamped + 1
    }

    private fun wordBounds(bodyText: String, offset: Int): Pair<Int, Int> {
        if (bodyText.isEmpty()) return offset to offset
        val boundary = BreakIterator.getWordInstance(Locale.getDefault())
        boundary.setText(bodyText)
        var start = boundary.preceding(offset + 1)
        if (start == BreakIterator.DONE) start = boundary.first()
        var end = boundary.following(offset)
        if (end == BreakIterator.DONE) end = boundary.last()
        if (end <= start) return glyphBounds(bodyText, offset)
        return start to end
    }

    private fun paragraphBounds(slot: InkGlyphSlot): Pair<Int, Int> {
        if (slot.paragraphEnd <= slot.paragraphStart) {
            return slot.offset to slot.offset + 1
        }
        return slot.paragraphStart to slot.paragraphEnd
    }

    /** 跨页判定：起终点页序号不同（旧相对页 0..2 可视范围，`ContentTextView.kt:973,1087`）。 */
    fun isCrossPage(draft: InkSelectionDraft): Boolean = draft.isCrossPage

    /** 选区长度（供空态 / 边界断言）。 */
    fun selectionLength(draft: InkSelectionDraft): Int = draft.length

    /** 区间相交判定（命中测试复用；旧 `highlightRangeIntersects`，`ContentTextView.kt:1953-1959`）。 */
    fun rangesIntersects(startA: Int, endA: Int, startB: Int, endB: Int): Boolean =
        startA < endB && endA > startB
}
