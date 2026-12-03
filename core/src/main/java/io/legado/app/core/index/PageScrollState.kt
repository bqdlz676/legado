package io.legado.app.core.index

/**
 * 名物索引「滚动偏移 ↔ 页码双向换算（含越界夹取）」状态机的度量模型、换算结果 sealed、
 * 事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定满页高度、每页条目数、总条目数后，「滚动落在哪一页、页内偏移多少、
 * 偏移越界夹到首页顶 / 末页底并留方向痕、请求页码越界显式拒绝并回传请求页与最大页」都是
 * 纯算术坐标换算判定；本件不读网络、不读写存储、不读时钟、不起线程，也不持有任何视图状态，
 * 不引用平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。列表挂载、
 * 手势滚动与可视区测量归后置接线层，本件只出坐标换算结果与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `IndexPageWindow` / `IndexPageWindowState`：条目下标空间的分页窗口与预取区间，单位是
 *  「页码 / 条目下标区间」，跳页越界按页钳回；本件单位是「滚动像素偏移 / 页码 / 页内偏移」，
 *  只做坐标换算与夹取，不切窗口区间、不算预取半径。
 * - `IndexBucketer` / 分桶件：条目按字母 / 首字分桶；本件不分组、不分桶，只消费已排好序的
 *  条目总数。
 * - `PageSizePreset` / `PageSizeProfile`：排版档位选择；本件只接收档位归一后的满页高度与
 *  每页条目数，自身不挑档位、不做字号档位降级。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 非法度量（每页高度非正 / 每页条目数非正 / 总条目数为空 / 页数超上限 / 内容高度超出 Int
 *   可表示范围）一律落封闭 [PageScrollResult.Rejected] 分支并带原因码与 detail；禁 `null`
 *   兜底、禁默认值兜底、禁静默降级。
 * - 滚动偏移越内容高度：夹取到末页底并标 [PageScrollClampDirection.TO_BOTTOM]；负偏移夹取
 *   到首页顶并标 [PageScrollClampDirection.TO_TOP]；不静默归零不留痕。
 * - 页码越界：显式拒绝并回传请求页与最大页，不替调用方钳到边界页。
 */
object PageScrollState {

    /**
     * 总页数上限（兜底取值：规格切片 01–27、`docs/落文-设计规格.md` 与
     * `docs/规格/功能/00-功能约束.md` 均无「索引页数上限」逐字条文）。
     *
     * 兜底理由：名物索引按类别懒加载、首屏只出类别名 + 条目数
     * （`docs/规格/功能/00-功能约束.md:72`），单类别面上条目量级有限；取 1000 页，按每页
     * 20 条对应 2 万条目，超出即疑度量串号、跨类混入或整段正文误入索引，整体拒绝并在 detail
     * 留痕，不静默截断。调参只改本常量与对应单测。
     */
    const val PAGE_COUNT_MAX: Int = 1000

    /**
     * 页面度量快照（不可变纯数据；换算纯函数只读它，不就地改任何字段）。
     *
     * @param pageHeightPx 满页高度（px，> 0 才合法）；不满页的末页高度按实际剩余条目数折算。
     * @param entriesPerPage 满页条目数（> 0 才合法）；每页条目与满页高度同比例折算单条目高。
     * @param totalEntries 已排序条目总数（> 0 才合法）；0 为空集，负数同样按空集拒绝。
     */
    data class PageScrollModel(
        val pageHeightPx: Int,
        val entriesPerPage: Int,
        val totalEntries: Int,
    )

    /**
     * 拒绝原因码：每条拒绝裁决必须带本码与 detail，禁止只给一句自由文本。
     */
    enum class PageScrollRejectReason {

        /** 每页高度 ≤ 0：版心高无可用像素行位；整条拒绝，不钳值。 */
        PAGE_HEIGHT_NON_POSITIVE,

        /** 每页条目数 ≤ 0：每页无可落条目；整条拒绝，不钳值。 */
        ENTRIES_PER_PAGE_NON_POSITIVE,

        /** 总条目数为空（0 条 / 负数）：无任何可换算条目；整条拒绝，不按空页兜底。 */
        TOTAL_ENTRIES_EMPTY,

        /** 总页数超 [PAGE_COUNT_MAX] 上限；整体拒绝，不静默截断尾部页。 */
        PAGE_COUNT_EXCEEDS_LIMIT,

        /** 内容高度超出 Int 可表示范围（算术溢出）；偏移无法在本度量下安全落定。 */
        OFFSET_OUT_OF_RANGE,

        /** 请求页码越界（< 0 或 ≥ 总页数）；拒绝并回传请求页与最大页，不钳到边界页。 */
        PAGE_OUT_OF_BOUNDS,
    }

    /**
     * 夹取方向：负偏移夹到首页顶，超内容高度夹到末页底。
     */
    enum class PageScrollClampDirection {

        /** 偏移 < 0，夹取到第 0 页顶（偏移 0）。 */
        TO_TOP,

        /** 偏移 > 内容总高度，夹取到末页底（内容高度位置）。 */
        TO_BOTTOM,
    }

    /**
     * 换算事件：偏移请求 / 页码请求 / 度量快照 / 夹取留痕 / 越界留痕；事件只携带意图与留痕，
     * 不就地改模型。
     */
    sealed interface PageScrollEvent {

        /** 收到滚动偏移请求 [offsetPx]。 */
        data class OffsetRequested(val offsetPx: Int) : PageScrollEvent

        /** 收到页码请求 [page]。 */
        data class PageRequested(val page: Int) : PageScrollEvent

        /** 本次换算使用的度量快照 [model]。 */
        data class MetricsSnapshot(val model: PageScrollModel) : PageScrollEvent

        /** 负偏移被夹取到首页顶。 */
        data object ClampedToTop : PageScrollEvent

        /** 超内容高度偏移被夹取到末页底。 */
        data object ClampedToBottom : PageScrollEvent

        /** 请求页 [requestedPage] 越界，最大可用页为 [maxPage]。 */
        data class PageOutOfBounds(val requestedPage: Int, val maxPage: Int) : PageScrollEvent
    }

    /**
     * 换算封闭两态：已换算 / 拒绝；互斥，禁 `null` 兜底。
     * 两态都带 [events] 事件留痕；拒绝态必须显式携带原因码与 detail。
     */
    sealed interface PageScrollResult {

        /** 本次换算发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<PageScrollEvent>

        /**
         * 已换算：[page] 为落定页码（0 起），[scrollOffsetPx] 为落定后的绝对滚动偏移（夹取后
         * 为夹取位置），[inPageOffsetPx] 为页内偏移；[clamped] 为是否发生过夹取，[direction]
         * 在夹取时记方向、未夹取为 `null`。
         */
        data class Converted(
            val model: PageScrollModel,
            val page: Int,
            val scrollOffsetPx: Int,
            val inPageOffsetPx: Int,
            val clamped: Boolean,
            val direction: PageScrollClampDirection?,
            override val events: List<PageScrollEvent>,
        ) : PageScrollResult

        /**
         * 拒绝：非法度量或越界页码；[reason] 为原因码，[detail] 为可回源的中文说明，
         * 不产出任何换算坐标。
         */
        sealed interface Rejected : PageScrollResult {

            /** 拒绝原因码。 */
            val reason: PageScrollRejectReason

            /** 可回源的中文说明（含实测值与阈值）。 */
            val detail: String
        }

        /** 每页高度非正被拒绝；[pageHeightPx] 为实测高度。 */
        data class PageHeightNonPositiveRejected(
            val pageHeightPx: Int,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.PAGE_HEIGHT_NON_POSITIVE
        }

        /** 每页条目数非正被拒绝；[entriesPerPage] 为实测条目数。 */
        data class EntriesPerPageNonPositiveRejected(
            val entriesPerPage: Int,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.ENTRIES_PER_PAGE_NON_POSITIVE
        }

        /** 总条目数为空被拒绝；[totalEntries] 为实测条目总数。 */
        data class TotalEntriesEmptyRejected(
            val totalEntries: Int,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.TOTAL_ENTRIES_EMPTY
        }

        /** 页数超上限被拒绝；[pageCount] 实测页数，[limit] 生效上限 [PAGE_COUNT_MAX]。 */
        data class PageCountExceedsLimitRejected(
            val pageCount: Int,
            val limit: Int,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.PAGE_COUNT_EXCEEDS_LIMIT
        }

        /** 偏移超可表示范围被拒绝；[offsetPx] 为请求偏移，[contentHeightPx] 为实测内容高度。 */
        data class OffsetOutOfRangeRejected(
            val offsetPx: Int,
            val contentHeightPx: Long,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.OFFSET_OUT_OF_RANGE
        }

        /** 页码越界被拒绝；[requestedPage] 原始请求页，[maxPage] 最大可用页（0 起）。 */
        data class PageOutOfBoundsRejected(
            val requestedPage: Int,
            val maxPage: Int,
            override val detail: String,
            override val events: List<PageScrollEvent>,
        ) : Rejected {
            override val reason: PageScrollRejectReason = PageScrollRejectReason.PAGE_OUT_OF_BOUNDS
        }
    }
}
