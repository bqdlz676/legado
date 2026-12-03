package io.legado.app.core.index

import io.legado.app.core.index.PageScrollState.PageScrollClampDirection
import io.legado.app.core.index.PageScrollState.PageScrollEvent
import io.legado.app.core.index.PageScrollState.PageScrollModel
import io.legado.app.core.index.PageScrollState.PageScrollResult
import io.legado.app.core.index.PageScrollState.PAGE_COUNT_MAX

/**
 * 名物索引滚动偏移 ↔ 页码双向换算纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定满页高度、每页条目数与总条目数后，「偏移落在哪一页、页内偏移多少、
 * 末页不满时按实际条目数算页内偏移上限、偏移越界夹到首页顶 / 末页底并留方向痕、页码越界
 * 显式拒绝并回传请求页与最大页」都是封闭算术规则判定；本件不读时钟、不读网络、不读写存储、
 * 不持有视图状态，也不引用平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。条目排序、分桶与窗口预取归同包既有件，本件只做坐标换算与夹取。
 *
 * 〔判定顺序，固定不变〕
 * 1. 度量闸：每页高度 ≤ 0 → [PageScrollResult.Rejected.PageHeightNonPositiveRejected]；
 * 2. 每页条目数 ≤ 0 → [PageScrollResult.Rejected.EntriesPerPageNonPositiveRejected]；
 * 3. 总条目数 ≤ 0 → [PageScrollResult.Rejected.TotalEntriesEmptyRejected]，不按空页兜底；
 * 4. 页数闸：总页数 > [PAGE_COUNT_MAX] → [PageScrollResult.Rejected.PageCountExceedsLimitRejected]；
 * 5. 可表示范围闸：内容高度超出 [Int.MAX_VALUE] → [PageScrollResult.Rejected.OffsetOutOfRangeRejected]；
 * 6. 页码越界闸（仅 [pageToOffset]）：请求页 < 0 或 ≥ 总页数 →
 *    [PageScrollResult.Rejected.PageOutOfBoundsRejected]，回传请求页与最大页；
 * 7. 夹取：偏移 < 0 夹首页顶，偏移 > 内容高度夹末页底，[Converted.clamped] 显式置真并记方向。
 *
 * 〔纯函数约束〕不就地改动入参模型；同输入两次调用结论逐字段一致（幂等）；输出确定、不依赖
 * map 遍历序或 hash 序；不抛运行时异常，非法输入一律落封闭拒绝分支。两函数在非夹取区间内
 * 往返一致：[pageToOffset] 取某页起点偏移后，[offsetToPage] 回算仍落同一页、页内偏移 0。
 */
object PageScrollMapper {

    /**
     * 偏移 → 页码：由滚动偏移推出落定页码与页内偏移；越界偏移夹取并显式标注方向。
     *
     * 纯函数：不读全局状态、不改入参；末页不满时页内偏移上限按剩余条目数折算，不按满页算。
     *
     * @param model 页面度量（满页高度 / 每页条目数 / 总条目数）。
     * @param offsetPx 请求滚动偏移（px）；负值夹首页顶，超内容高度夹末页底。
     */
    fun offsetToPage(model: PageScrollModel, offsetPx: Int): PageScrollResult {
        val events = mutableListOf<PageScrollEvent>(
            PageScrollEvent.OffsetRequested(offsetPx),
            PageScrollEvent.MetricsSnapshot(model),
        )
        validate(model, events)?.let { return it }

        val totalPages = ceilPages(model.totalEntries, model.entriesPerPage)
        val contentHeight = contentHeightPx(model)
        val clamped: Boolean
        val direction: PageScrollClampDirection?
        val effectiveOffset: Long
        when {
            offsetPx < 0 -> {
                clamped = true
                direction = PageScrollClampDirection.TO_TOP
                effectiveOffset = 0
                events.add(PageScrollEvent.ClampedToTop)
            }

            offsetPx > contentHeight -> {
                clamped = true
                direction = PageScrollClampDirection.TO_BOTTOM
                effectiveOffset = contentHeight
                events.add(PageScrollEvent.ClampedToBottom)
            }

            else -> {
                clamped = false
                direction = null
                effectiveOffset = offsetPx.toLong()
            }
        }

        var page = (effectiveOffset / model.pageHeightPx).toInt()
        if (page >= totalPages) page = totalPages - 1
        var inPageOffset = (effectiveOffset - page.toLong() * model.pageHeightPx).toInt()
        val lastPageHeight = lastPageHeightPx(model, totalPages)
        if (page == totalPages - 1 && inPageOffset > lastPageHeight) {
            inPageOffset = lastPageHeight
        }
        return PageScrollResult.Converted(
            model = model,
            page = page,
            scrollOffsetPx = effectiveOffset.toInt(),
            inPageOffsetPx = inPageOffset,
            clamped = clamped,
            direction = direction,
            events = events,
        )
    }

    /**
     * 页码 → 偏移：由请求页码推出该页起点偏移；页码越界显式拒绝并回传请求页与最大页。
     *
     * 纯函数：保留度量模型，只换目标页；同输入幂等。合法页返回页内偏移 0 的起点换算结果。
     *
     * @param model 页面度量（满页高度 / 每页条目数 / 总条目数）。
     * @param page 请求页码（0 起）；< 0 或 ≥ 总页数落拒绝分支，不钳到边界页。
     */
    fun pageToOffset(model: PageScrollModel, page: Int): PageScrollResult {
        val events = mutableListOf<PageScrollEvent>(
            PageScrollEvent.PageRequested(page),
            PageScrollEvent.MetricsSnapshot(model),
        )
        validate(model, events)?.let { return it }

        val totalPages = ceilPages(model.totalEntries, model.entriesPerPage)
        if (page < 0 || page >= totalPages) {
            val maxPage = totalPages - 1
            events.add(PageScrollEvent.PageOutOfBounds(page, maxPage))
            return PageScrollResult.PageOutOfBoundsRejected(
                requestedPage = page,
                maxPage = maxPage,
                detail = "page=$page 越界，最大可用页 $maxPage（总页数 $totalPages）",
                events = events,
            )
        }
        val startOffset = (page.toLong() * model.pageHeightPx).toInt()
        return PageScrollResult.Converted(
            model = model,
            page = page,
            scrollOffsetPx = startOffset,
            inPageOffsetPx = 0,
            clamped = false,
            direction = null,
            events = events,
        )
    }

    /** 度量闸：任一闸不过返回对应拒绝态并写事件；全部通过返回 `null`。 */
    private fun validate(model: PageScrollModel, events: MutableList<PageScrollEvent>): PageScrollResult.Rejected? {
        if (model.pageHeightPx <= 0) {
            return PageScrollResult.PageHeightNonPositiveRejected(
                pageHeightPx = model.pageHeightPx,
                detail = "pageHeightPx=${model.pageHeightPx}，每页高度须为正数",
                events = events,
            )
        }
        if (model.entriesPerPage <= 0) {
            return PageScrollResult.EntriesPerPageNonPositiveRejected(
                entriesPerPage = model.entriesPerPage,
                detail = "entriesPerPage=${model.entriesPerPage}，每页条目数须为正数",
                events = events,
            )
        }
        if (model.totalEntries <= 0) {
            return PageScrollResult.TotalEntriesEmptyRejected(
                totalEntries = model.totalEntries,
                detail = "totalEntries=${model.totalEntries}，总条目数为空（0 条 / 负数）",
                events = events,
            )
        }
        val totalPages = ceilPages(model.totalEntries, model.entriesPerPage)
        if (totalPages > PAGE_COUNT_MAX) {
            return PageScrollResult.PageCountExceedsLimitRejected(
                pageCount = totalPages,
                limit = PAGE_COUNT_MAX,
                detail = "总页数 $totalPages 超上限 $PAGE_COUNT_MAX",
                events = events,
            )
        }
        val contentHeight = contentHeightPx(model)
        if (contentHeight > Int.MAX_VALUE) {
            return PageScrollResult.OffsetOutOfRangeRejected(
                offsetPx = 0,
                contentHeightPx = contentHeight,
                detail = "内容高度 $contentHeight px 超出 Int 可表示范围 ${Int.MAX_VALUE}",
                events = events,
            )
        }
        return null
    }

    /** 总页数 = 总数 / 每页条目数向上取整；调用前总数与每页条目数已过正数闸，按 Long 算术防溢出。 */
    private fun ceilPages(total: Int, perPage: Int): Int =
        ((total.toLong() + perPage - 1) / perPage).toInt()

    /** 内容总高度（px）= 条目数 × 单条目高；单条目高 = 满页高 / 每页条目数，按 Long 算术防溢出。 */
    private fun contentHeightPx(model: PageScrollModel): Long =
        model.totalEntries.toLong() * model.pageHeightPx / model.entriesPerPage

    /** 末页高度（px）= 末页剩余条目数 × 单条目高；满页时即满页高。 */
    private fun lastPageHeightPx(model: PageScrollModel, totalPages: Int): Int {
        val lastEntries = model.totalEntries.toLong() - (totalPages - 1).toLong() * model.entriesPerPage
        return (lastEntries * model.pageHeightPx / model.entriesPerPage).toInt()
    }
}
