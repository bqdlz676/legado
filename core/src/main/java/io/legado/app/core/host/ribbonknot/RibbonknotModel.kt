package io.legado.app.core.host.ribbonknot

/**
 * 丝带结扣纯几何数据模型（为什么这样做：把结扣位置、丝带宽与结扣占位、两侧丝带长、阴影标记
 * 收口成不可变整数快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 结扣几何快照（不可变，外部只读）。
 *
 * @property totalLength 丝带总长度，整数像素。
 * @property knotRatio 结扣位置归一比例，0–1000，0 为左端，1000 为右端。
 * @property width 丝带宽，整数像素。
 * @property placeholderW 结扣占位宽，等于带宽。
 * @property placeholderH 结扣占位高，带宽的三分之四倍取整。
 * @property leftLength 结扣左侧丝带长，整数像素。
 * @property rightLength 结扣右侧丝带长，整数像素。
 * @property shadowNeeded 是否需要为结扣加投影。
 */
data class KnotSnapshot(
    val totalLength: Int,
    val knotRatio: Int,
    val width: Int,
    val placeholderW: Int,
    val placeholderH: Int,
    val leftLength: Int,
    val rightLength: Int,
    val shadowNeeded: Boolean,
)

/** 事件封闭集合：评估一次结扣几何 / 复位；回落与幂等规则收口在 [RibbonknotHost]。 */
sealed interface RibbonknotEvent {

    /** 评估当前结扣：totalLength 为丝带总长，knotRatio 为位置比例 0–1000，width 为带宽，nowMs 为注入时间戳。 */
    data class Assess(val totalLength: Int, val knotRatio: Int, val width: Int, val nowMs: Long) : RibbonknotEvent

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : RibbonknotEvent
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbonknotMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 评估输入触发了回落分支（比例越界已夹紧或带宽过窄）。 */
    INVALID,

    /** 归一后几何结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 总长或带宽为负等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（比例越界或带宽过窄）/ Empty（总长为零）/ Failed。 */
enum class RibbonknotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
