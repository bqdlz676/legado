package io.legado.app.core.index

/**
 * 名物索引「页窗口预取方向判定」状态机模型、封闭结果与集中阈值（纯 JVM 内核件）。
 *
 * 为什么归 core：给定总页数、静止后当前页、上一静止页与预取半径，「朝哪一侧预取、边界侧是否
 * 还有相邻页、预取窗与可见页 / 两侧窗之间重叠的页号」都是封闭规则判定；本件不读时钟、不读
 * 网络、不读写存储、不起线程，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与既有件分工，冻结在本件 KDoc〕
 * - `IndexPageWindow` / `IndexPageWindowState`：条目下标空间的对称双侧预取快照；本件只按滚动
 *   静止位置与方向判上 / 下预取窗，不算条目下标区间、不出对称快照。
 * - `AlphaJumpReachJudger`：字母首字可达性；`PinyinKeyBuilder`：拼音排序键；`IndexHotRanker`：
 *   热度排序；分页索引编排与跳转归接线层及上述既有件，本件不管。
 *
 * 〔边界六类，固定入 sealed，禁 null / 静默降级 / 默认窗口兜底〕
 * 1. 总页数为零 / 为负 → [PrefetchResult.Rejected]（[RejectReason.TOTAL_PAGES_ZERO] /
 *    [RejectReason.TOTAL_PAGES_NEGATIVE]），不按单页兜底。
 * 2. 当前页越界 → [RejectReason.PAGE_OUT_OF_BOUNDS]，留痕请求页与最大可用页。
 * 3. 方向为静止（上一静止页 == 当前页，或首落位无历史）→ [PrefetchResult.Determined] 落
 *    [ScrollDirection.STATIC]，两侧预取窗皆空。
 * 4. 预取窗越界 → 钳在 `[0, totalPages-1]`，耗尽侧标 `exhausted`，不出界页号。
 * 5. 窗口重叠 → 可见页与两侧窗重复的页号从预取窗剔除，剔除部分落在 [PrefetchResult.Determined.overlap]。
 * 6. 页数超上限 → [RejectReason.PAGE_COUNT_EXCEEDS_LIMIT]，不截断尾部页。
 */
object PagePrefetchState {

    /**
     * 预取半径（页数）：主动侧 / 缓冲侧各预取本数页。
     *
     * 锚点：`core/src/main/java/io/legado/app/core/index/IndexPageWindowState.kt:46`
     * `PREFETCH_RADIUS_PAGES = 1`，同域同口径沿用；调参只改本常量与对应单测。
     */
    const val PREFETCH_RADIUS_PAGES: Int = 1

    /**
     * 总页数上限（含）：锚 `core/src/main/java/io/legado/app/core/index/PageScrollState.kt:41`
     * `PAGE_COUNT_MAX = 1000`。`IndexPageWindowState.kt` 未设页数上限常量，本件取滚动坐标域同一
     * 上限；超出即疑页数串号，交接线层核对，不静默截断。
     */
    const val PAGE_COUNT_MAX: Int = 1000

    /**
     * 滚动静止方向：由上一静止页与当前页比较得出；本件只判方向，不持有手势 / 视图状态。
     */
    enum class ScrollDirection {

        /** 页码增大方向（向后翻）：previousPage < currentPage。 */
        FORWARD,

        /** 页码减小方向（向前翻）：previousPage > currentPage。 */
        BACKWARD,

        /** 静止：previousPage == currentPage，或首落位无历史；两侧均不预取。 */
        STATIC,
    }

    /** 拒绝原因码：每条拒绝裁决必须带本码与留痕 [PrefetchResult.Rejected.detail]，禁止只给自由文本。 */
    enum class RejectReason {

        /** 总页数为 0：无任何可见页，整条拒绝，不按单页兜底。 */
        TOTAL_PAGES_ZERO,

        /** 总页数为负：页数不可为负；整条拒绝。 */
        TOTAL_PAGES_NEGATIVE,

        /** 当前页越界：不在 `[0, totalPages-1]` 闭区间；整条拒绝。 */
        PAGE_OUT_OF_BOUNDS,

        /** 上一静止页越界：不在 `[-1, totalPages-1]`（-1 表示首落位无历史）；整条拒绝。 */
        PREVIOUS_PAGE_OUT_OF_BOUNDS,

        /** 总页数超 [PAGE_COUNT_MAX] 上限；整条拒绝，不截断尾部页。 */
        PAGE_COUNT_EXCEEDS_LIMIT,

        /** 预取半径为负；整条拒绝，不按 0 静默兜底。 */
        RADIUS_NEGATIVE,
    }

    /**
     * 预取模型快照（不可变纯数据；判定纯函数只读它，不就地改任何字段）。
     *
     * @param totalPages 总页数（>0 且 ≤ [PAGE_COUNT_MAX] 才合法）。
     * @param currentPage 静止后可见页号，从 0 起。
     * @param previousPage 上一静止页号；-1 表示首落位无历史。
     * @param radius 预取半径（页数，≥0）。
     */
    data class PrefetchModel(
        val totalPages: Int,
        val currentPage: Int,
        val previousPage: Int,
        val radius: Int,
    )

    /**
     * 页号闭区间 [first, last]；空区间用 [EMPTY]，不返回 `null`。
     *
     * @param first 区间首页号（含）。
     * @param last 区间末页号（含）；首大于末即空区间。
     */
    data class PageRange(
        val first: Int,
        val last: Int,
    ) {

        /** 区间是否为空：首页号大于末页号。 */
        val isEmpty: Boolean get() = first > last

        companion object {
            /** 空区间常量：首 0、末 -1，调用方判 [isEmpty]。 */
            val EMPTY: PageRange = PageRange(0, -1)
        }
    }

    /**
     * 预取判定封闭结果：判定成立落 [Determined]，非法输入落 [Rejected]；互斥，禁 `null` 兜底。
     */
    sealed interface PrefetchResult {

        /**
         * 判定成立：给出静止方向、两侧预取页窗、可见页、边界耗尽标记与剔除的重叠页号。
         *
         * @param direction 静止方向；[ScrollDirection.STATIC] 时两侧窗皆空。
         * @param forwardWindow 页码增大方向（后页）预取窗，闭区间页号；已到末页即空。
         * @param backwardWindow 页码减小方向（前页）预取窗，闭区间页号；已到首页即空。
         * @param visiblePage 静止可见页号。
         * @param forwardExhausted 后侧已到末页，无相邻后页可预取。
         * @param backwardExhausted 前侧已到首页，无相邻前页可预取。
         * @param overlap 可见页与两侧窗、两侧窗之间被剔除的重复页号；无重叠为 [PageRange.EMPTY]。
         */
        data class Determined(
            val model: PrefetchModel,
            val direction: ScrollDirection,
            val forwardWindow: PageRange,
            val backwardWindow: PageRange,
            val visiblePage: Int,
            val forwardExhausted: Boolean,
            val backwardExhausted: Boolean,
            val overlap: PageRange,
        ) : PrefetchResult

        /** 拒绝分支公共面：带原因码 [reason] 与留痕 [detail]，不产出任何预取窗。 */
        sealed interface Rejected : PrefetchResult {
            val reason: RejectReason
            val detail: String
        }

        /** 总页数为 0 被拒绝；不产出窗口。 */
        data class TotalPagesZeroRejected(
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.TOTAL_PAGES_ZERO
        }

        /** 总页数为负被拒绝；[totalPages] 实测页数。 */
        data class TotalPagesNegativeRejected(
            val totalPages: Int,
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.TOTAL_PAGES_NEGATIVE
        }

        /** 当前页越界被拒绝；[requestedPage] 原始请求页，[maxPage] 最大可用页（0 起）。 */
        data class PageOutOfBoundsRejected(
            val requestedPage: Int,
            val maxPage: Int,
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.PAGE_OUT_OF_BOUNDS
        }

        /** 上一静止页越界被拒绝；[previousPage] 原始历史页，[maxPage] 最大可用页（0 起）。 */
        data class PreviousPageOutOfBoundsRejected(
            val previousPage: Int,
            val maxPage: Int,
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.PREVIOUS_PAGE_OUT_OF_BOUNDS
        }

        /** 页数超上限被拒绝；[pageCount] 实测页数，[limit] 生效上限 [PAGE_COUNT_MAX]。 */
        data class PageCountExceedsLimitRejected(
            val pageCount: Int,
            val limit: Int,
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.PAGE_COUNT_EXCEEDS_LIMIT
        }

        /** 预取半径为负被拒绝；[radius] 实测半径。 */
        data class RadiusNegativeRejected(
            val radius: Int,
            override val detail: String,
        ) : Rejected {
            override val reason: RejectReason = RejectReason.RADIUS_NEGATIVE
        }
    }

    /**
     * 预取事件：落位静止 / 总页数变化；事件只携带意图，不就地改模型。
     */
    sealed interface PrefetchEvent {

        /** 滚动静止在 [currentPage]，上一静止页为 [previousPage]（-1 表示首落位无历史）。 */
        data class Settled(val previousPage: Int, val currentPage: Int) : PrefetchEvent

        /** 总页数变为 [totalPages]；保留当前页与历史页，越界由判定器拒绝。 */
        data class TotalPagesChanged(val totalPages: Int) : PrefetchEvent
    }
}
