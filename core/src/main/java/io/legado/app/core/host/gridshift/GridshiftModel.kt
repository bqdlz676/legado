package io.legado.app.core.host.gridshift

/**
 * 格线粗细纯数据模型（为什么这样做：把格线粗与格边长收口成不可变快照，
 * 有效内径、糊格判定与建议粗全部由整数推导；适用条件：纯 JVM 调度层，
 * 不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 格线规格（不可变，外部只读）。
 *
 * @property thickness 格线粗（整数单位），< 0 视为非法。
 * @property side 格边长（整数单位），≤ 0 触发除零守卫，落 Failed。
 */
data class ShiftSpec(
    val thickness: Int,
    val side: Int
)

/**
 * 格线判定快照（不可变，外部只读）。
 *
 * @property inner 有效内径 = side - 2 × thickness，即格内净边长。
 * @property quarter 边长的四分之一（整除向下取整），糊格阈值基线。
 * @property smudged 粗 > 边长 1/4 计糊格。
 * @property overlap 内径 ≤ 0，格线首尾相吞，计 Failed。
 * @property suggestedThickness 建议粗 = 边长 1/4，下限 1。
 */
data class ShiftSnapshot(
    val inner: Int,
    val quarter: Int,
    val smudged: Boolean,
    val overlap: Boolean,
    val suggestedThickness: Int
)

/** 事件封闭集合：粗细两侧发动作，糊格判定规则收口在 [GridshiftHost]。 */
sealed interface GridshiftEvent {

    /** 设格线粗；负值落 Failed（判据③）。 */
    data class SetThickness(val thickness: Int) : GridshiftEvent

    /** 设格边长；≤ 0 落 Failed，除法前先判零（判据⑤）。 */
    data class SetSide(val side: Int) : GridshiftEvent

    /** 复位到未设规格态；累计统计不清零。 */
    data object Reset : GridshiftEvent
}

/** 本包内收口标记：常规接受 / 糊格告警 / 非法输入被挡回。 */
enum class GridshiftMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粗过阈值，进入 Degraded 糊格告警。 */
    SMUDGED,

    /** 非法输入或 Failed 下被挡回的动作。 */
    REJECTED
}

/** 宿主四态：Ready / Degraded（糊格）/ Empty（未设规格）/ Failed。 */
enum class GridshiftStage {
    Ready,
    Degraded,
    Empty,
    Failed
}
