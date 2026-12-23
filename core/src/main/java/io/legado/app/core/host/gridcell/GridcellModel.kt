package io.legado.app.core.host.gridcell

/**
 * 方格版心纯数据模型（为什么这样做：把版心宽高与格边长收口成不可变快照，
 * 横纵格数与余边均衡判定全部由整数推导；适用条件：纯 JVM 调度层，
 * 不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 版心与格边长规格（不可变，外部只读）。
 *
 * @property width 版心宽（整数单位），≤ 0 视为非法版心。
 * @property height 版心高（整数单位），≤ 0 视为非法版心。
 * @property side 格边长（整数单位），≤ 0 触发除零守卫，落 Failed。
 */
data class CellSpec(
    val width: Int,
    val height: Int,
    val side: Int
)

/**
 * 分格结果快照（不可变，外部只读）。
 *
 * @property cols 横格数 = width / side（整除向下取整，除零已在 Host 守卫）。
 * @property rows 纵格数 = height / side。
 * @property left 左侧余边 = 横向余料 / 2。
 * @property right 右侧余边 = 横向余料 - left。
 * @property top 上侧余边 = 纵向余料 / 2。
 * @property bottom 下侧余边 = 纵向余料 - top。
 * @property balanced 两侧差与轴差均 ≤ [GridcellHost.BALANCE_MAX_DIFF] 时为真。
 * @property imbalance 三项差值中的最大值，供壳层标注偏斜程度。
 */
data class CellSnapshot(
    val cols: Int,
    val rows: Int,
    val left: Int,
    val right: Int,
    val top: Int,
    val bottom: Int,
    val balanced: Boolean,
    val imbalance: Int
)

/** 事件封闭集合：版心侧发动作，分格与均衡判定规则收口在 [GridcellHost]。 */
sealed interface GridcellEvent {

    /** 设版心宽高；宽或高 ≤ 0 落 Failed（判据①）。 */
    data class SetPage(val width: Int, val height: Int) : GridcellEvent

    /** 设格边长；≤ 0 落 Failed，除法前先判零（判据⑤）。 */
    data class SetSide(val side: Int) : GridcellEvent

    /** 复位到未设规格态；累计统计不清零。 */
    data object Reset : GridcellEvent
}

/** 本包内收口标记：常规接受 / 余边不均衡 / 非法输入被挡回。 */
enum class GridcellMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 余边不均衡，进入 Degraded。 */
    IMBALANCED,

    /** 非法输入或 Failed 下被挡回的动作。 */
    REJECTED
}

/** 宿主四态：Ready / Degraded（余边不均衡）/ Empty（未设规格）/ Failed。 */
enum class GridcellStage {
    Ready,
    Degraded,
    Empty,
    Failed
}
