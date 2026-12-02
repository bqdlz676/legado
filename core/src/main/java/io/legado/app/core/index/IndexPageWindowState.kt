package io.legado.app.core.index

/**
 * 名物索引「分页窗口 + 预取区间」状态机的窗口模型、事件、封闭状态与集中阈值（纯 JVM 内核件）。
 *
 * 为什么归 core：索引条目经 WB15 去重、WB39 别名归并落成稳定条目集合后，「当前落在哪一页、
 * 本页可见哪一段条目、前后各预取几页、跳页越界钳到哪一页、条目数收缩后当前页如何钳回」都是
 * 给定总数与页大小后的纯区间规则判定；本件不读网络、不读写存储、不读时钟、不起线程，也不持有
 * 任何视图状态。接线层把已归并的条目总数归一成本件入参后注入，本件不引用平台包与视觉层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。条目集合的去重与归并仍归 WB15 /
 * WB39，本件只管呈现窗口，不重复实现条目裁决。
 *
 * 〔边界分工，冻结在本件常量处〕
 * - 页大小合法区间 [PAGE_SIZE_MIN, PAGE_SIZE_MAX]：越界一律落 [WindowState.Rejected]，
 *   不静默钳到边界值；总数为负同样拒绝，禁 `null` 兜底、禁默认页大小兜底、禁空白态。
 * - 预取半径 [PREFETCH_RADIUS_PAGES]：当前页前后各扩半径页，区间两端不越过全量条目边界。
 * - 跳页 / 条目收缩导致当前页越界：钳到首页或末页，并在 [WindowState.Clamped] 上显式标注
 *   `clamped = true` 与钳回方向；不静默落在合法页而不留痕。
 * - 封闭六态互斥：空集 / 单页全容 / 多页 / 预取扩展 / 越界钳回 / 拒绝；非法输入只进拒绝分支。
 */
object IndexPageWindowState {

    /**
     * 页大小下限（含）：兜底取值，规格切片无「索引每页条数下限」逐字条文。
     *
     * 兜底理由：名物索引按类别懒加载（`docs/规格/功能/00-功能约束.md:72`），单页少于 20 条
     * 翻页过碎、首屏利用率低；取 20 覆盖常规单类一屏量级。调参只改本常量与对应单测。
     */
    const val PAGE_SIZE_MIN: Int = 20

    /**
     * 页大小上限（含）：兜底取值，规格切片无「索引每页条数上限」逐字条文。
     *
     * 兜底理由：单页超过 200 条会让懒加载首屏与重排成本失控，与「按类懒加载、首屏只出类别名
     * + 条目数」的口径（`docs/规格/功能/00-功能约束.md:72`）相悖；超出即疑页大小串号，交
     * 接线层核对，不静默截断。调参只改本常量与对应单测。
     */
    const val PAGE_SIZE_MAX: Int = 200

    /**
     * 预取半径（页数）：当前页前后各预取本数页；兜底取值，规格无「索引预取页数」逐字条文。
     *
     * 兜底理由：半径 1 页覆盖向前 / 向后各翻一页的相邻区间，预取量与可见量同量级，既不堆空
     * 缓存也不至于翻页即空；调参只改本常量与对应单测。
     */
    const val PREFETCH_RADIUS_PAGES: Int = 1

    /**
     * 窗口模型快照（不可变纯数据；窗口纯函数只读它，不就地改任何字段）。
     *
     * @param pageSize 每页条目数；合法区间 [PAGE_SIZE_MIN, PAGE_SIZE_MAX]，越界进拒绝分支。
     * @param currentPage 当前页号，从 0 起；越界由窗口函数钳回并标注，不在模型内静默改写。
     * @param prefetchRadius 预取半径（页数）；负值按 0 处理，即只预取当前页。
     * @param totalEntries 已归并条目总数；负数进拒绝分支，0 落空集态。
     */
    data class WindowModel(
        val pageSize: Int,
        val currentPage: Int,
        val prefetchRadius: Int,
        val totalEntries: Int,
    )

    /**
     * 条目闭区间 [first, last]；空区间用 [EMPTY]，不返回 `null`。
     *
     * @param first 区间首条目下标（含）。
     * @param last 区间末条目下标（含）；首大于末即空区间。
     */
    data class EntryRange(
        val first: Int,
        val last: Int,
    ) {

        /** 区间是否为空：首下标大于末下标。 */
        val isEmpty: Boolean get() = first > last

        companion object {
            /** 空区间常量：首 0、末 -1，调用方判 [isEmpty]。 */
            val EMPTY: EntryRange = EntryRange(0, -1)
        }
    }

    /**
     * 拒绝原因码：每条拒绝裁决必须带本码与原文留痕，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 页大小非法：≤0，或落在 [PAGE_SIZE_MIN, PAGE_SIZE_MAX] 闭区间之外；整条拒绝，不钳值。 */
        PAGE_SIZE_INVALID,

        /** 条目总数为负：总数不可为负；整条拒绝，不按 0 兜底成空集。 */
        TOTAL_COUNT_NEGATIVE,
    }

    /**
     * 钳回方向：目标页小于首页钳到首页，大于等于末页钳到末页。
     */
    enum class ClampDirection {

        /** 目标页 < 0，钳回第 0 页。 */
        TO_FIRST_PAGE,

        /** 目标页 ≥ 总页数，钳回末页。 */
        TO_LAST_PAGE,
    }

    /**
     * 窗口事件：翻页 / 跳页 / 条目数变化 / 展开预取；事件只携带意图，不就地改模型。
     */
    sealed interface WindowEvent {

        /** 跳转到目标页 [page]；越界由窗口函数钳回并标注。 */
        data class GotoPage(val page: Int) : WindowEvent

        /** 向后翻一页；已在末页时按越界口径钳回末页并标注。 */
        data object NextPage : WindowEvent

        /** 向前翻一页；已在首页时按越界口径钳回首页并标注。 */
        data object PrevPage : WindowEvent

        /** 条目总数变为 [totalEntries]；当前页号尽量保留，收缩到不足当前页时钳末页。 */
        data class EntriesChanged(val totalEntries: Int) : WindowEvent

        /** 在当前可见区间之外展开预取区间（当前页 ± 半径页，不越全量边界）。 */
        data object ExpandPrefetch : WindowEvent
    }

    /**
     * 窗口封闭六态：空集 / 单页全容 / 多页 / 预取扩展 / 越界钳回 / 拒绝；互斥，禁 `null` 兜底。
     */
    sealed interface WindowState {

        /**
         * 空集：总数为 0；不产出可见区间，预取区间亦为空。
         */
        data class Empty(val model: WindowModel) : WindowState

        /**
         * 单页全容：0 < 总数 ≤ 页大小；当前页恒为 0，整批条目落在同一可见区间。
         */
        data class SinglePage(
            val model: WindowModel,
            val visible: EntryRange,
        ) : WindowState

        /**
         * 多页：总数 > 页大小；携带当前页、总页数与本页可见区间。
         */
        data class MultiPage(
            val model: WindowModel,
            val totalPages: Int,
            val visible: EntryRange,
        ) : WindowState

        /**
         * 预取扩展：在可见区间之外附带已预取区间（当前页 ± 半径页，两端不越全量边界）。
         */
        data class PrefetchExtended(
            val model: WindowModel,
            val visible: EntryRange,
            val prefetch: EntryRange,
        ) : WindowState

        /**
         * 越界钳回：目标页越界，已钳到 [actualPage]；[clamped] 恒为 `true` 显式标注，
         * [requestedPage] 留痕原始请求页，[direction] 记钳回方向。
         */
        data class Clamped(
            val model: WindowModel,
            val totalPages: Int,
            val visible: EntryRange,
            val requestedPage: Int,
            val actualPage: Int,
            val direction: ClampDirection,
            val clamped: Boolean = true,
        ) : WindowState

        /**
         * 拒绝：非法输入（页大小非法 / 总数为负）；带原因码 [reason] 与留痕 [detail]，
         * 不产出任何窗口区间。
         */
        data class Rejected(
            val reason: RejectReason,
            val detail: String,
        ) : WindowState
    }
}
