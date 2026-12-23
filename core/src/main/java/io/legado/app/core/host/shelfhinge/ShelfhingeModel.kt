package io.legado.app.core.host.shelfhinge

/**
 * 书铰纯数据模型（为什么这样做：把书箱盖的开合角度与书重收口成不可变快照，
 * 铰链负荷与双铰判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 /
 * 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 书铰规格（不可变，外部只读）。
 *
 * @property openDeg 箱盖开合角度（度），钳到 [0,180]，越界计 clamped（判据①）。
 * @property bookWeightKg 书重（千克），钳到 [0.05,8]，越界计 clamped（判据②）。
 */
data class HingeSpec(
    val openDeg: Float,
    val bookWeightKg: Float,
)

/**
 * 书铰状态快照（不可变，外部只读）。
 *
 * @property spec 当前开合角度与书重；未设角度时为 Empty（判据⑥）。
 * @property loadRatio 铰链负荷比 = min(1, 书重/6 × (1 + 角度/180 × 0.6))（判据③）。
 * @property doubleHinge 是否需要双铰；角度 >150 且书重 >4.5 时为 true（判据④）。
 */
data class HingeState(
    val spec: HingeSpec,
    val loadRatio: Float,
    val doubleHinge: Boolean,
)

/** 事件封闭集合：设开合角 / 设书重 / 复位；钳制、双铰与幂等规则收口在 [ShelfhingeHost]。 */
sealed interface ShelfhingeEvent {

    /** 设开合角度（度）；越界钳到 [0,180]，计 clamped（判据①）。 */
    data class SetOpen(val deg: Float) : ShelfhingeEvent

    /** 设书重（千克）；越界钳到 [0.05,8]，计 clamped（判据②）。 */
    data class SetWeight(val kg: Float) : ShelfhingeEvent

    /** 复位到未设角度态；累计统计不清零。 */
    data object Reset : ShelfhingeEvent
}

/** 本包内收口标记：常规接受 / 角度或重量钳制 / 双铰触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfhingeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 角度或书重越界被钳回。 */
    CLAMPED,

    /** 触发双铰判定（角度 >150 且书重 >4.5）。 */
    DOUBLE_HINGE,

    /** 连续相同 (openDeg, bookWeightKg)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / doubleHinge）/ Empty（未设角度）/ Failed。 */
enum class ShelfhingeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
