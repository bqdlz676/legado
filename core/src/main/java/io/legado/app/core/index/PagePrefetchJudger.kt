package io.legado.app.core.index

import io.legado.app.core.index.PagePrefetchState.PREFETCH_RADIUS_PAGES
import io.legado.app.core.index.PagePrefetchState.PAGE_COUNT_MAX
import io.legado.app.core.index.PagePrefetchState.PageRange
import io.legado.app.core.index.PagePrefetchState.PrefetchEvent
import io.legado.app.core.index.PagePrefetchState.PrefetchModel
import io.legado.app.core.index.PagePrefetchState.PrefetchResult
import io.legado.app.core.index.PagePrefetchState.ScrollDirection

/**
 * 页窗口预取方向判定纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：滚动静止后，由「上一静止页 → 当前静止页」的走向判 [ScrollDirection]，再按方向
 * 与半径切出前 / 后两侧预取页窗，边界侧耗尽留痕、可见页与重复页号去重；都是封闭区间规则判定。
 * 本件不读时钟、不读写存储、不起线程，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔判定顺序，固定不变〕
 * 1. 总页数闸：0 → [RejectReason.TOTAL_PAGES_ZERO]；负 → [RejectReason.TOTAL_PAGES_NEGATIVE]。
 * 2. 上限闸：总页数 > [PAGE_COUNT_MAX] → [RejectReason.PAGE_COUNT_EXCEEDS_LIMIT]，不截尾页。
 * 3. 半径闸：radius < 0 → [RejectReason.RADIUS_NEGATIVE]，不按 0 兜底。
 * 4. 当前页闸：不在 `[0, totalPages-1]` → [RejectReason.PAGE_OUT_OF_BOUNDS]。
 * 5. 历史页闸：不在 `[-1, totalPages-1]` → [RejectReason.PREVIOUS_PAGE_OUT_OF_BOUNDS]。
 * 6. 方向落态：历史页 == 当前页（或首落位 -1）→ [ScrollDirection.STATIC]，两侧窗皆空；否则按
 *    大小关系落 FORWARD / BACKWARD，两侧窗钳在 `[0, totalPages-1]`，剔除可见页与交叠页号。
 *
 * 〔纯函数约束〕不就地改动入参模型；同输入两次判定结论逐字段一致（幂等）；不抛运行时异常，
 * 非法输入一律落封闭 [PrefetchResult.Rejected] 分支。
 */
object PagePrefetchJudger {

    /**
     * 判定入口：由总页数、当前静止页、上一静止页与半径推出预取方向与两侧窗。
     *
     * @param totalPages 总页数；0 / 负值 / 超上限进拒绝分支。
     * @param currentPage 静止可见页号，从 0 起；越界进拒绝分支。
     * @param previousPage 上一静止页号；-1 表示首落位无历史；越界进拒绝分支。
     * @param radius 预取半径（页数）；缺省取 [PREFETCH_RADIUS_PAGES]；负值进拒绝分支。
     */
    fun judge(
        totalPages: Int,
        currentPage: Int,
        previousPage: Int,
        radius: Int = PREFETCH_RADIUS_PAGES,
    ): PrefetchResult {
        // 闸一：总页数为零 / 为负——拒绝，不按空页或单页兜底。
        if (totalPages == 0) {
            return PrefetchResult.TotalPagesZeroRejected(
                detail = "totalPages=0，无任何可见页，不产出预取窗",
            )
        }
        if (totalPages < 0) {
            return PrefetchResult.TotalPagesNegativeRejected(
                totalPages = totalPages,
                detail = "totalPages=$totalPages，总页数不可为负",
            )
        }
        // 闸二：页数超上限——拒绝，不静默截断尾部页。
        if (totalPages > PAGE_COUNT_MAX) {
            return PrefetchResult.PageCountExceedsLimitRejected(
                pageCount = totalPages,
                limit = PAGE_COUNT_MAX,
                detail = "总页数 $totalPages 超上限 $PAGE_COUNT_MAX",
            )
        }
        // 闸三：半径为负——拒绝，不按 0 静默兜底。
        if (radius < 0) {
            return PrefetchResult.RadiusNegativeRejected(
                radius = radius,
                detail = "radius=$radius，预取半径不可为负",
            )
        }
        val maxPage = totalPages - 1
        // 闸四：当前页越界——拒绝并留痕请求页与最大可用页。
        if (currentPage < 0 || currentPage > maxPage) {
            return PrefetchResult.PageOutOfBoundsRejected(
                requestedPage = currentPage,
                maxPage = maxPage,
                detail = "currentPage=$currentPage 越界，最大可用页 $maxPage（总页数 $totalPages）",
            )
        }
        // 闸五：上一静止页越界——-1 为首落位无历史，其余须落在合法闭区间。
        if (previousPage < -1 || previousPage > maxPage) {
            return PrefetchResult.PreviousPageOutOfBoundsRejected(
                previousPage = previousPage,
                maxPage = maxPage,
                detail = "previousPage=$previousPage 越界，合法区间 [-1, $maxPage]",
            )
        }

        val model = PrefetchModel(
            totalPages = totalPages,
            currentPage = currentPage,
            previousPage = previousPage,
            radius = radius,
        )
        val direction = when {
            previousPage == -1 -> ScrollDirection.STATIC
            previousPage == currentPage -> ScrollDirection.STATIC
            previousPage < currentPage -> ScrollDirection.FORWARD
            else -> ScrollDirection.BACKWARD
        }

        // 静止态：两侧均不预取；耗尽标记仍按是否贴边界给出，供接线层判断是否可继续翻。
        if (direction == ScrollDirection.STATIC) {
            return PrefetchResult.Determined(
                model = model,
                direction = direction,
                forwardWindow = PageRange.EMPTY,
                backwardWindow = PageRange.EMPTY,
                visiblePage = currentPage,
                forwardExhausted = currentPage == maxPage,
                backwardExhausted = currentPage == 0,
                overlap = PageRange.EMPTY,
            )
        }

        // 原始两侧窗：后页 [current+1, current+radius]，前页 [current-radius, current-1]，钳在边界内。
        val rawForward = PageRange(
            first = currentPage + 1,
            last = minOf(maxPage, currentPage + radius),
        )
        val rawBackward = PageRange(
            first = maxOf(0, currentPage - radius),
            last = currentPage - 1,
        )
        // 去重：可见页号不得落入预取窗；两侧窗交叠页号只留一侧，剔除部分记入 overlap。
        val visible = PageRange(currentPage, currentPage)
        val overlapForward = intersect(rawForward, visible)
        val overlapBackward = intersect(rawBackward, visible)
        val overlapSide = if (!overlapForward.isEmpty) overlapForward else overlapBackward
        val overlapCross = intersect(rawForward, rawBackward)
        val overlap = if (!overlapSide.isEmpty) overlapSide else overlapCross

        val forwardWindow = subtractPage(rawForward, currentPage)
        val backwardWindow = subtractPage(rawBackward, currentPage)

        return PrefetchResult.Determined(
            model = model,
            direction = direction,
            forwardWindow = forwardWindow,
            backwardWindow = backwardWindow,
            visiblePage = currentPage,
            forwardExhausted = currentPage == maxPage,
            backwardExhausted = currentPage == 0,
            overlap = overlap,
        )
    }

    /**
     * 事件派发：把 [PrefetchEvent] 落到当前判定结果上；拒绝态粘滞（任何事件都不再转出）。
     *
     * 纯函数：不就地改结果；[PrefetchEvent.Settled] 换静止页对，[PrefetchEvent.TotalPagesChanged]
     * 换总页数，半径沿用原模型；首落位 / 越界口径与 [judge] 一致。
     */
    fun apply(state: PrefetchResult, event: PrefetchEvent): PrefetchResult = when (state) {
        is PrefetchResult.Rejected -> state

        is PrefetchResult.Determined -> when (event) {
            is PrefetchEvent.Settled -> judge(
                totalPages = state.model.totalPages,
                currentPage = event.currentPage,
                previousPage = event.previousPage,
                radius = state.model.radius,
            )

            is PrefetchEvent.TotalPagesChanged -> judge(
                totalPages = event.totalPages,
                currentPage = state.model.currentPage,
                previousPage = state.model.previousPage,
                radius = state.model.radius,
            )
        }
    }

    /** 两区间交叠闭区间；无交叠返回 [PageRange.EMPTY]。 */
    private fun intersect(a: PageRange, b: PageRange): PageRange {
        val first = maxOf(a.first, b.first)
        val last = minOf(a.last, b.last)
        return if (first > last) PageRange.EMPTY else PageRange(first, last)
    }

    /** 从区间剔除单个可见页号；区间不含该页原样返回；剔成空段返回 [PageRange.EMPTY]。 */
    private fun subtractPage(range: PageRange, page: Int): PageRange {
        if (range.isEmpty || page < range.first || page > range.last) return range
        return when {
            range.first == range.last -> PageRange.EMPTY
            page == range.first -> PageRange(range.first + 1, range.last)
            page == range.last -> PageRange(range.first, range.last - 1)
            else -> range
        }
    }
}
