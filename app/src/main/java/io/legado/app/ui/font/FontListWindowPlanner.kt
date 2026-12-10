package io.legado.app.ui.font

import io.legado.app.core.index.IndexPageWindowState

/**
 * 字体选择列表虚拟分页窗口纯函数规划器（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 ui/font 同包：给定页大小、列表长度与锚项下 / 请求区间后，算「本页可见条目区间、
 * 锚项落在哪一页、前后各预取几页、请求越界首尾钳到 [0, len-1]」都是封闭下标规则判定；本件
 * 不读时钟、不读网络、不读写存储、不持有列表容器与视图状态，也不 import `android.*`、
 * `androidx.*` 与 `io.legado.app.ui.*`（同包类型可引用）。真正的 ViewHolder 挂载、手势滚动监听、
 * 列表容器接线归接线层另单，本件只回传窗口快照与区间。
 *
 * 〔判定顺序，固定不变〕
 * 1. 长度闸：[listLength] < 0 → [FontListWindowState.Rejected] 原因
 *    [FontListRejectReason.LIST_LENGTH_INVALID]，不按 0 兜底成空窗口；
 * 2. 页大小闸：[pageSize] ≤ 0 → [FontListRejectReason.PAGE_SIZE_NON_POSITIVE]；
 *    > [PAGE_SIZE_MAX] → [FontListRejectReason.PAGE_SIZE_OVER_MAX]，越界拒绝而非静默钳值；
 * 3. 空列表闸：长度为 0 → [FontListWindowState.Located] 空窗口，可见与预取区间皆空，不拒绝；
 * 4. 锚点闸：锚项 < 0 或 ≥ 长度 → [FontListRejectReason.ANCHOR_OUT_OF_RANGE]，不钳到首 / 末项；
 * 5. 常态切窗：按页大小算所在页闭区间；请求区间越界落 [FontListWindowState.Clamped] 并留痕；
 * 6. 预取回报：在主窗口之外附当前页 ± 预取页数的预取区间，两端不越全量边界；预取不改变主窗口。
 *
 * 〔纯函数约束〕不就地改动入参模型；同输入两次调用结论逐字段一致（幂等）；区间按下标升序给出，
 * 结果序确定，不依赖哈希表迭代序；不抛运行时异常，非法输入一律落封闭
 * [FontListWindowState.Rejected] 分支。
 */
object FontListWindowPlanner {

    /** 向前预取页数缺省：与名物索引窗口同口径，前后各一页。 */
    private const val PREFETCH_PAGES_BEFORE: Int = 1

    /** 向后预取页数缺省：与名物索引窗口同口径，前后各一页。 */
    private const val PREFETCH_PAGES_AFTER: Int = 1

    /** 页大小上限：复用名物索引窗口的同一门槛，避免两处漂移。 */
    private val PAGE_SIZE_MAX: Int = IndexPageWindowState.PAGE_SIZE_MAX

    /**
     * 开首页窗口：由页大小与列表长度推出第 0 页窗口；列表为空返回空窗口。
     *
     * 纯函数：不读全局状态、不改入参；预取前后页数缺省取 [PREFETCH_PAGES_BEFORE] / [PREFETCH_PAGES_AFTER]。
     *
     * @param pageSize 每页条目数；合法区间为 (0, PAGE_SIZE_MAX]。
     * @param listLength 列表条目总数；负数拒绝，0 返回空窗口。
     * @param prefetchBefore 向前预取页数；负值按 0 处理。
     * @param prefetchAfter 向后预取页数；负值按 0 处理。
     */
    fun openFirstPage(
        pageSize: Int,
        listLength: Int,
        prefetchBefore: Int = PREFETCH_PAGES_BEFORE,
        prefetchAfter: Int = PREFETCH_PAGES_AFTER,
    ): FontListWindowState {
        val invalid = validate(pageSize, listLength)
        if (invalid != null) return invalid
        if (listLength == 0) return emptyWindow(pageSize)
        val window = windowForPage(page = 0, pageSize = pageSize, listLength = listLength)
        return FontListWindowState.Located(
            window = window,
            prefetch = prefetchRange(window, prefetchBefore, prefetchAfter),
        )
    }

    /**
     * 按锚项定位：定位包含锚项下标的那一页；锚点合法落 [FontListWindowState.Anchored]，越界落拒绝。
     *
     * 纯函数：保留页大小与列表长度，只换锚项；同输入幂等。
     *
     * @param anchorIndex 锚项下标（从 0 起）；< 0 或 ≥ listLength 落拒绝分支。
     * @param pageSize 每页条目数；合法区间为 (0, PAGE_SIZE_MAX]。
     * @param listLength 列表条目总数；负数拒绝，0 时锚点无合法落点。
     * @param prefetchBefore 向前预取页数；负值按 0 处理。
     * @param prefetchAfter 向后预取页数；负值按 0 处理。
     */
    fun locateByAnchor(
        anchorIndex: Int,
        pageSize: Int,
        listLength: Int,
        prefetchBefore: Int = PREFETCH_PAGES_BEFORE,
        prefetchAfter: Int = PREFETCH_PAGES_AFTER,
    ): FontListWindowState {
        val invalid = validate(pageSize, listLength)
        if (invalid != null) return invalid
        if (listLength == 0) return emptyWindow(pageSize)
        if (anchorIndex < 0 || anchorIndex >= listLength) {
            return FontListWindowState.Rejected(
                reason = FontListRejectReason.ANCHOR_OUT_OF_RANGE,
                detail = "anchorIndex=$anchorIndex，合法闭区间 [0, ${listLength - 1}]",
            )
        }
        val page = anchorIndex / pageSize
        val window = windowForPage(page, pageSize, listLength)
        return FontListWindowState.Anchored(
            anchorIndex = anchorIndex,
            window = window,
            prefetch = prefetchRange(window, prefetchBefore, prefetchAfter),
        )
    }

    /**
     * 请求任意窗口：期望可见区间 [requestedFirst, requestedLast]；越界首尾钳到 [0, listLength-1] 并回报。
     *
     * 请求区间合法落 [FontListWindowState.Located]；越界落 [FontListWindowState.Clamped]，
     * 原始请求区间留在 [FontListWindowState.Clamped.requested]，不静默改写。
     *
     * @param requestedFirst 请求首下标（含），可能越界。
     * @param requestedLast 请求末下标（含），可能越界。
     * @param pageSize 每页条目数；合法区间为 (0, PAGE_SIZE_MAX]。
     * @param listLength 列表条目总数；负数拒绝，0 返回空窗口。
     * @param prefetchBefore 向前预取页数；负值按 0 处理。
     * @param prefetchAfter 向后预取页数；负值按 0 处理。
     */
    fun requestWindow(
        requestedFirst: Int,
        requestedLast: Int,
        pageSize: Int,
        listLength: Int,
        prefetchBefore: Int = PREFETCH_PAGES_BEFORE,
        prefetchAfter: Int = PREFETCH_PAGES_AFTER,
    ): FontListWindowState {
        val invalid = validate(pageSize, listLength)
        if (invalid != null) return invalid
        if (listLength == 0) return emptyWindow(pageSize)

        // 请求区间先按升序留痕；越界判定用原始请求值，不在快照里静默归位。
        val requested = FontListRange(minOf(requestedFirst, requestedLast), maxOf(requestedFirst, requestedLast))
        val outLow = requestedFirst < 0
        val outHigh = requestedLast >= listLength
        if (!outLow && !outHigh) {
            val window = windowForRange(requestedFirst, requestedLast, pageSize, listLength)
            return FontListWindowState.Located(
                window = window,
                prefetch = prefetchRange(window, prefetchBefore, prefetchAfter),
            )
        }
        val actualFirst = requestedFirst.coerceIn(0, listLength - 1)
        val actualLast = requestedLast.coerceIn(0, listLength - 1)
        val window = windowForRange(actualFirst, actualLast, pageSize, listLength)
        val direction = if (outLow) ClampDirection.TO_FIRST_ITEM else ClampDirection.TO_LAST_ITEM
        return FontListWindowState.Clamped(
            requested = requested,
            window = window,
            prefetch = prefetchRange(window, prefetchBefore, prefetchAfter),
            direction = direction,
        )
    }

    /**
     * 预取区间：按 [window] 所在页前后各扩 [prefetchBefore] / [prefetchAfter] 页，两端钳在
     * [0, listLength-1] 内；主窗口原样不动，本区间只作额外回报。
     *
     * @param window 主可见窗口快照。
     * @param prefetchBefore 向前预取页数；负值按 0 处理。
     * @param prefetchAfter 向后预取页数；负值按 0 处理。
     */
    fun prefetchRange(
        window: FontListWindow,
        prefetchBefore: Int,
        prefetchAfter: Int,
    ): FontListRange {
        if (window.listLength == 0 || window.size == 0) return FontListRange.EMPTY
        val totalPages = ceilPages(window.listLength, window.pageSize)
        val radiusLo = prefetchBefore.coerceAtLeast(0)
        val radiusHi = prefetchAfter.coerceAtLeast(0)
        val loPage = maxOf(0, window.page - radiusLo)
        val hiPage = minOf(totalPages - 1, window.page + radiusHi)
        val first = loPage * window.pageSize
        val last = minOf(window.listLength - 1, (hiPage + 1) * window.pageSize - 1)
        return if (first > last) FontListRange.EMPTY else FontListRange(first, last)
    }

    /**
     * 事件派发：把 [FontListWindowEvent] 落到当前状态上；拒绝态粘滞（任何事件都不再转出）。
     *
     * 纯函数：不就地改状态；长度变化沿用原状态页大小与锚项位置重定窗口，不丢既有定位。
     */
    fun apply(state: FontListWindowState, event: FontListWindowEvent): FontListWindowState = when (state) {
        is FontListWindowState.Rejected -> state

        is FontListWindowState.Located,
        is FontListWindowState.Anchored,
        is FontListWindowState.Clamped,
        -> when (event) {
            is FontListWindowEvent.OpenFirstPage -> openFirstPage(
                pageSize = event.pageSize,
                listLength = event.listLength,
            )

            is FontListWindowEvent.AnchorScrolled -> locateByAnchor(
                anchorIndex = event.anchorIndex,
                pageSize = event.pageSize,
                listLength = event.listLength,
            )

            is FontListWindowEvent.WindowRequested -> requestWindow(
                requestedFirst = event.requestedFirst,
                requestedLast = event.requestedLast,
                pageSize = event.pageSize,
                listLength = event.listLength,
            )

            is FontListWindowEvent.ListLengthChanged -> rebase(state, event.listLength)
        }
    }

    /** 重定窗口：长度变化后沿用原页大小；锚点态尽量保留原锚项，其余按原窗口首下标所在页重定。 */
    private fun rebase(state: FontListWindowState, listLength: Int): FontListWindowState {
        val pageSize = when (state) {
            is FontListWindowState.Located -> state.window.pageSize
            is FontListWindowState.Anchored -> state.window.pageSize
            is FontListWindowState.Clamped -> state.window.pageSize
            is FontListWindowState.Rejected -> return state
        }
        val anchor = (state as? FontListWindowState.Anchored)?.anchorIndex
        return if (anchor != null) {
            locateByAnchor(anchor, pageSize, listLength)
        } else {
            val first = when (state) {
                is FontListWindowState.Located -> state.window.first
                is FontListWindowState.Anchored -> state.window.first
                is FontListWindowState.Clamped -> state.window.first
                is FontListWindowState.Rejected -> return state
            }
            requestWindow(first, first + pageSize - 1, pageSize, listLength)
        }
    }

    /** 入参闸：长度为负 / 页大小非正 / 超上限落对应拒绝分支；合法返回 null。 */
    private fun validate(pageSize: Int, listLength: Int): FontListWindowState.Rejected? {
        if (listLength < 0) {
            return FontListWindowState.Rejected(
                reason = FontListRejectReason.LIST_LENGTH_INVALID,
                detail = "listLength=$listLength，列表长度不可为负",
            )
        }
        if (pageSize <= 0) {
            return FontListWindowState.Rejected(
                reason = FontListRejectReason.PAGE_SIZE_NON_POSITIVE,
                detail = "pageSize=$pageSize，页大小必须为正整数",
            )
        }
        if (pageSize > PAGE_SIZE_MAX) {
            return FontListWindowState.Rejected(
                reason = FontListRejectReason.PAGE_SIZE_OVER_MAX,
                detail = "pageSize=$pageSize，合法上沿 PAGE_SIZE_MAX=$PAGE_SIZE_MAX",
            )
        }
        return null
    }

    /** 空列表窗口：可见与预取区间皆空，不产出单页 / 多页态。 */
    private fun emptyWindow(pageSize: Int): FontListWindowState {
        val window = FontListWindow(
            first = FontListRange.EMPTY.first,
            last = FontListRange.EMPTY.last,
            pageSize = pageSize,
            listLength = 0,
        )
        return FontListWindowState.Located(window = window, prefetch = FontListRange.EMPTY)
    }

    /** 算某一页的可见闭区间 [page*size, min(len-1, (page+1)*size-1)]；列表非空时窗口长度 ≥1。 */
    private fun windowForPage(page: Int, pageSize: Int, listLength: Int): FontListWindow {
        val first = page * pageSize
        val last = minOf(listLength - 1, first + pageSize - 1)
        return FontListWindow(first = first, last = last, pageSize = pageSize, listLength = listLength)
    }

    /** 按请求首尾下标归并到同一页窗口：首下标定页，末下标钳在本页上沿与列表末项之内。 */
    private fun windowForRange(first: Int, last: Int, pageSize: Int, listLength: Int): FontListWindow {
        val clampedFirst = first.coerceIn(0, listLength - 1)
        val page = clampedFirst / pageSize
        val pageFirst = page * pageSize
        val pageLast = minOf(listLength - 1, pageFirst + pageSize - 1)
        val actualLast = minOf(last.coerceIn(0, listLength - 1), pageLast)
        return FontListWindow(
            first = pageFirst,
            last = actualLast,
            pageSize = pageSize,
            listLength = listLength,
        )
    }

    /** 总页数 = 总数 / 页大小向上取整；列表非空时调用。 */
    private fun ceilPages(total: Int, size: Int): Int = (total + size - 1) / size
}
