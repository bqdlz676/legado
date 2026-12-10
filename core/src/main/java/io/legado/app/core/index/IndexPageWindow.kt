package io.legado.app.core.index

import io.legado.app.core.index.IndexPageWindowState.ClampDirection
import io.legado.app.core.index.IndexPageWindowState.EntryRange
import io.legado.app.core.index.IndexPageWindowState.PAGE_SIZE_MAX
import io.legado.app.core.index.IndexPageWindowState.PAGE_SIZE_MIN
import io.legado.app.core.index.IndexPageWindowState.PREFETCH_RADIUS_PAGES
import io.legado.app.core.index.IndexPageWindowState.RejectReason
import io.legado.app.core.index.IndexPageWindowState.WindowEvent
import io.legado.app.core.index.IndexPageWindowState.WindowModel
import io.legado.app.core.index.IndexPageWindowState.WindowState

/**
 * 名物索引分页窗口与预取区间纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定页大小、当前页、条目总数与预取半径后，「本页可见条目区间、前后各预取
 * 几页、跳页越界钳到首页 / 末页、条目总数收缩后当前页钳回末页」都是封闭区间规则判定；本件
 * 不读时钟、不读网络、不读写存储、不持有视图状态，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。条目去重与别名归并归 WB15 / WB39，
 * 列表挂载与手势滚动归接线层，本件只出窗口快照与区间。
 *
 * 〔判定顺序，固定不变〕
 * 1. 总数闸：[totalEntries] < 0 → [WindowState.Rejected] 原因 [RejectReason.TOTAL_COUNT_NEGATIVE]，
 *    不按 0 兜底成空集；
 * 2. 页大小闸：[pageSize] 不在 [PAGE_SIZE_MIN, PAGE_SIZE_MAX] 闭区间 → [WindowState.Rejected]
 *    原因 [RejectReason.PAGE_SIZE_INVALID]，越界拒绝而非静默钳到边界值；
 * 3. 空集闸：总数为 0 → [WindowState.Empty]，可见与预取区间皆空；
 * 4. 越界钳回：目标页 < 0 钳首页、≥ 总页数钳末页，落 [WindowState.Clamped] 并显式标注；
 * 5. 常态落态：总数 ≤ 页大小落 [WindowState.SinglePage]，否则落 [WindowState.MultiPage]；
 * 6. 预取扩展：[extendPrefetch] 在可见区间之外附当前页 ± 半径页的预取区间，两端不越全量边界。
 *
 * 〔纯函数约束〕不就地改动入参模型；同输入两次调用结论逐字段一致（幂等）；不抛运行时异常，
 * 非法输入一律落封闭 [WindowState.Rejected] 分支。
 */
object IndexPageWindow {

    /**
     * 开窗：由页大小、当前页、条目总数与预取半径推出初始窗口状态。
     *
     * 纯函数：不读全局状态、不改入参；预取半径缺省取 [PREFETCH_RADIUS_PAGES]。
     *
     * @param pageSize 每页条目数；合法闭区间 [PAGE_SIZE_MIN, PAGE_SIZE_MAX]。
     * @param currentPage 当前页号，从 0 起；越界钳回并标注，不在本函数内静默改写。
     * @param totalEntries 已归并条目总数；负数拒绝，0 落空集。
     * @param prefetchRadius 预取半径（页数）；负值按 0 处理。
     */
    fun open(
        pageSize: Int,
        currentPage: Int,
        totalEntries: Int,
        prefetchRadius: Int = PREFETCH_RADIUS_PAGES,
    ): WindowState {
        // 闸一：总数为负——拒绝，不按 0 兜底成空集。
        if (totalEntries < 0) {
            return WindowState.Rejected(
                reason = RejectReason.TOTAL_COUNT_NEGATIVE,
                detail = "totalEntries=$totalEntries，条目总数不可为负",
            )
        }
        // 闸二：页大小非法——≤0 或越出 [MIN, MAX] 闭区间，拒绝而非静默钳值。
        if (pageSize < PAGE_SIZE_MIN || pageSize > PAGE_SIZE_MAX) {
            return WindowState.Rejected(
                reason = RejectReason.PAGE_SIZE_INVALID,
                detail = "pageSize=$pageSize，合法闭区间 [$PAGE_SIZE_MIN, $PAGE_SIZE_MAX]",
            )
        }
        val model = WindowModel(
            pageSize = pageSize,
            currentPage = currentPage,
            prefetchRadius = prefetchRadius,
            totalEntries = totalEntries,
        )
        // 闸三：空集——可见与预取区间皆空，不产出单页 / 多页态。
        if (totalEntries == 0) {
            return WindowState.Empty(model)
        }
        val totalPages = ceilPages(totalEntries, pageSize)
        return resolve(model, totalPages, requestedPage = currentPage)
    }

    /**
     * 跳页：在既有模型上请求目标页 [targetPage]；越界钳到首页 / 末页并标注。
     *
     * 纯函数：保留原模型的页大小、预取半径与总数，只换目标页；同输入幂等。
     */
    fun goto(model: WindowModel, targetPage: Int): WindowState =
        open(
            pageSize = model.pageSize,
            currentPage = targetPage,
            totalEntries = model.totalEntries,
            prefetchRadius = model.prefetchRadius,
        )

    /**
     * 向后翻一页：目标页 = 当前页 + 1；已在末页时按越界口径钳回末页并标注。
     */
    fun next(model: WindowModel): WindowState = goto(model, model.currentPage + 1)

    /**
     * 向前翻一页：目标页 = 当前页 - 1；已在首页时按越界口径钳回首页并标注。
     */
    fun prev(model: WindowModel): WindowState = goto(model, model.currentPage - 1)

    /**
     * 条目总数变化后重定窗口：保留当前页号的相对位置；条目收缩到不足当前页时钳末页并标注。
     *
     * 纯函数：页大小与预取半径沿用原模型；总数为负 / 页大小非法仍走拒绝分支。
     */
    fun rebase(model: WindowModel, totalEntries: Int): WindowState =
        open(
            pageSize = model.pageSize,
            currentPage = model.currentPage,
            totalEntries = totalEntries,
            prefetchRadius = model.prefetchRadius,
        )

    /**
     * 展开预取：在可见区间之外附带当前页 ± 半径页的预取区间，两端不越过全量条目边界。
     *
     * 空集 / 拒绝 / 已是预取扩展态原样返回；钳回态按钳回后的实际页号算预取区间。
     */
    fun extendPrefetch(state: WindowState): WindowState = when (state) {
        is WindowState.Empty,
        is WindowState.Rejected,
        is WindowState.PrefetchExtended,
        -> state

        is WindowState.SinglePage -> attachPrefetch(state.model, state.visible, page = 0)
        is WindowState.MultiPage -> attachPrefetch(state.model, state.visible, page = state.model.currentPage)
        is WindowState.Clamped -> attachPrefetch(state.model, state.visible, page = state.actualPage)
    }

    /**
     * 事件派发：把 [WindowEvent] 落到当前状态上；拒绝态粘滞（任何事件都不再转出）。
     *
     * 纯函数：不就地改状态；空集只响应条目数变化，其余事件原样留空集。
     */
    fun apply(state: WindowState, event: WindowEvent): WindowState = when (state) {
        is WindowState.Rejected -> state

        is WindowState.Empty -> when (event) {
            is WindowEvent.EntriesChanged -> rebase(state.model, event.totalEntries)
            else -> state
        }

        is WindowState.SinglePage -> pageEvent(state.model, event)
        is WindowState.MultiPage -> pageEvent(state.model, event)
        is WindowState.Clamped -> pageEvent(state.model, event)
        is WindowState.PrefetchExtended -> pageEvent(state.model, event)
    }

    /** 有页态的公共事件派发：模型取自各态自身快照，口径与 [apply] 一致。 */
    private fun pageEvent(model: WindowModel, event: WindowEvent): WindowState = when (event) {
        is WindowEvent.GotoPage -> goto(model, event.page)
        WindowEvent.NextPage -> next(model)
        WindowEvent.PrevPage -> prev(model)
        is WindowEvent.EntriesChanged -> rebase(model, event.totalEntries)
        WindowEvent.ExpandPrefetch -> extendPrefetch(goto(model, model.currentPage))
    }

    /**
     * 常态 / 钳回分流：目标页合法落单页或多页态；越界落钳回态，模型内页号改为钳回后的实际页。
     */
    private fun resolve(model: WindowModel, totalPages: Int, requestedPage: Int): WindowState {
        val actualPage = when {
            requestedPage < 0 -> return clampTo(
                model = model,
                totalPages = totalPages,
                requestedPage = requestedPage,
                actualPage = 0,
                direction = ClampDirection.TO_FIRST_PAGE,
            )

            requestedPage >= totalPages -> return clampTo(
                model = model,
                totalPages = totalPages,
                requestedPage = requestedPage,
                actualPage = totalPages - 1,
                direction = ClampDirection.TO_LAST_PAGE,
            )

            else -> requestedPage
        }
        val visible = visibleRange(actualPage, model.pageSize, model.totalEntries)
        return if (model.totalEntries <= model.pageSize) {
            WindowState.SinglePage(model, visible)
        } else {
            WindowState.MultiPage(model, totalPages, visible)
        }
    }

    /** 构造钳回态：模型页号改为实际页，原始请求页与方向留痕，`clamped` 显式置真。 */
    private fun clampTo(
        model: WindowModel,
        totalPages: Int,
        requestedPage: Int,
        actualPage: Int,
        direction: ClampDirection,
    ): WindowState.Clamped {
        val clampedModel = model.copy(currentPage = actualPage)
        val visible = visibleRange(actualPage, model.pageSize, model.totalEntries)
        return WindowState.Clamped(
            model = clampedModel,
            totalPages = totalPages,
            visible = visible,
            requestedPage = requestedPage,
            actualPage = actualPage,
            direction = direction,
            clamped = true,
        )
    }

    /** 算本页可见闭区间 [page*size, min(total-1, (page+1)*size-1)]；越界即空区间。 */
    private fun visibleRange(page: Int, size: Int, total: Int): EntryRange {
        val first = page * size
        val last = minOf(total - 1, (page + 1) * size - 1)
        return if (first > last) EntryRange.EMPTY else EntryRange(first, last)
    }

    /** 附预取区间：页号 [page] 前后各扩半径页，两端钳在 [0, totalPages-1] 内。 */
    private fun attachPrefetch(model: WindowModel, visible: EntryRange, page: Int): WindowState {
        val totalPages = ceilPages(model.totalEntries, model.pageSize)
        val radius = model.prefetchRadius.coerceAtLeast(0)
        val loPage = maxOf(0, page - radius)
        val hiPage = minOf(totalPages - 1, page + radius)
        val first = loPage * model.pageSize
        val last = minOf(model.totalEntries - 1, (hiPage + 1) * model.pageSize - 1)
        val prefetch = if (first > last) EntryRange.EMPTY else EntryRange(first, last)
        return WindowState.PrefetchExtended(model, visible, prefetch)
    }

    /** 总页数 = 总数 / 页大小向上取整；总数为正时调用。 */
    private fun ceilPages(total: Int, size: Int): Int = (total + size - 1) / size
}
