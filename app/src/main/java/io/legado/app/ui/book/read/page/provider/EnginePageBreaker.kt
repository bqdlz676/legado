package io.legado.app.ui.book.read.page.provider

import io.legado.app.core.text.layout.paginate.PageInsets
import io.legado.app.core.text.layout.paginate.PagedInput
import io.legado.app.core.text.layout.paginate.PagedLine
import io.legado.app.core.text.layout.paginate.Paginator
import io.legado.app.core.text.layout.paginate.PaginationResult

/**
 * 引擎分页适配器（横排主线）。
 *
 * 把 app 已排好的行（真实实测行高 px）喂给 core [Paginator]，拿回「每行落在哪一引擎页」
 * 的页序号；app 翻页边界与翻页进度记忆按该页序对齐。
 *
 * 〔口径〕
 * - 行高用 app paint 真实度量值（px），引擎只做纵向分账，不回查字体度量；行距取正文
 *   行高 ×（行距系数 − 1），与旧 `durY += lineHeight * lineSpacing` 入账口径对齐。
 * - 可用高 = pageSize − 上下边距 − 页眉页脚带；pageSize / 边距取自 [ChapterProvider]，
 *   与 `visibleHeight` 同源，避免适配层另立一套版面尺寸。
 * - 分页器纯算法、同输入重复调用结果一致；行序号在章节内连续累加，跨页不重置。
 *
 * 〔兜底〕引擎分页抛异常 / 结果为空 / 页区间不闭合时，[plan] 置 null，原因记到
 * [lastFailure]；调用方回落旧 app 高度阈值分页，掉线经 [CoreEngineBridge] 留痕，不静默。
 * 双页（[ChapterProvider.doublePage]）列拆分口径未对齐到 PageSpec，调用方不启用本适配器。
 */
class EnginePageBreaker(
    private val headerHeightPx: Int = 0,
    private val footerHeightPx: Int = 0,
    private val lineGapPx: Int,
) {

    /**
     * 一行的分页输入快照。
     *
     * @param text 行文本，仅留痕供回源，分页不解析。
     * @param heightPx 实测行高 px。
     * @param paragraphStart 是否段首行；供上层段首缩进 / 留白取用，分页不据此拆页。
     * @param keepWithNext 是否与下一行绑定同页（标题不与正文首行分离）。
     * @param chapterIndex 所属章节序号；缺省 null 表示跨章片段未标章。
     */
    data class Slot(
        val text: String,
        val heightPx: Int,
        val paragraphStart: Boolean,
        val keepWithNext: Boolean,
        val chapterIndex: Int?,
    )

    private val slots = ArrayList<Slot>()
    private var plan: PaginationResult? = null

    /** 最近一次分页失败原因；未失败为 null。供桥接层留痕点名。 */
    var lastFailure: String? = null
        private set

    /** 累计行序号（下一行将落的序号）。 */
    val size: Int get() = slots.size

    /** 追加一行；缓存的分页结果作废，下次查询重新分页。 */
    fun add(
        text: String,
        heightPx: Int,
        paragraphStart: Boolean,
        keepWithNext: Boolean,
        chapterIndex: Int?,
    ) {
        slots.add(Slot(text, heightPx, paragraphStart, keepWithNext, chapterIndex))
        plan = null
        lastFailure = null
    }

    /** 引擎分页结果是否可用；不可用时调用方走旧高度阈值兜底。 */
    fun active(): Boolean = ensurePlan() != null

    /** 第 [ordinal] 行所属引擎页序号；越界 / 结果不可用返回 null。 */
    fun pageIndex(ordinal: Int): Int? {
        val result = ensurePlan() ?: return null
        if (ordinal < 0 || ordinal >= slots.size) return null
        return result.mapping().ordinalToPage(ordinal)
    }

    /** 第 [ordinal] 行是否必须另起一页（与上一行不在同一引擎页）。 */
    fun startsNewPage(ordinal: Int): Boolean {
        if (ordinal <= 0) return false
        val here = pageIndex(ordinal) ?: return false
        val prev = pageIndex(ordinal - 1) ?: return false
        return here != prev
    }

    /** 引擎分页总页数；不可用返回 0。 */
    fun pageCount(): Int = ensurePlan()?.pageCount ?: 0

    private fun ensurePlan(): PaginationResult? {
        plan?.let { return it }
        if (slots.isEmpty()) return null
        return try {
            val lines = slots.map {
                PagedLine(
                    text = it.text,
                    height = it.heightPx.coerceAtLeast(1),
                    isParagraphStart = it.paragraphStart,
                    keepWithNext = it.keepWithNext,
                    chapterIndex = it.chapterIndex,
                )
            }
            val input = PagedInput(
                lines = lines,
                pageSize = ChapterProvider.viewHeight.coerceAtLeast(1),
                insets = PageInsets(
                    top = ChapterProvider.paddingTop,
                    bottom = ChapterProvider.paddingBottom,
                ),
                headerHeight = headerHeightPx,
                footerHeight = footerHeightPx,
                lineGap = lineGapPx.coerceAtLeast(0),
            )
            val result = Paginator().paginate(input)
            if (!isValid(result)) {
                lastFailure = "pagination invalid: pages=${result.pageCount}, lines=${slots.size}"
                null
            } else {
                plan = result
                result
            }
        } catch (t: Throwable) {
            lastFailure = t.message ?: t.javaClass.simpleName
            null
        }
    }

    /** 校验页序闭合：首页从 0 起、相邻页首尾相接、末行序号落在最后一页内。 */
    private fun isValid(result: PaginationResult): Boolean {
        val boxes = result.pages
        if (boxes.isEmpty()) return false
        if (boxes.first().firstLineOrdinal != 0) return false
        if (boxes.last().lastLineOrdinal != slots.lastIndex) return false
        for (i in 1 until boxes.size) {
            if (boxes[i].firstLineOrdinal != boxes[i - 1].lastLineOrdinal + 1) return false
        }
        return true
    }
}
