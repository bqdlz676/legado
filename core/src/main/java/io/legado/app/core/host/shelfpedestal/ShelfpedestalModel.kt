package io.legado.app.core.host.shelfpedestal

/**
 * 书架座纯数据模型（为什么这样做：把基座高与总重收口成不可变快照，稳定性折算与靠墙固定
 * 判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 书架座规格（不可变，外部只读）。
 *
 * @property baseHeightMm 基座高（毫米），钳到 [40,300]，越界计 clamped（判据①）。
 * @property totalWeightKg 总重（千克），钳到 [0,200]，越界计 clamped（判据②）。
 */
data class PedestalSpec(
    val baseHeightMm: Float,
    val totalWeightKg: Float,
)

/**
 * 书架座状态快照（不可变，外部只读）。
 *
 * @property spec 当前基座高与总重；未设基座时为 Empty（判据⑥）。
 * @property stability 稳定性 = min(1, 基座高/300 × 0.4 + (1 - 总重/200) × 0.6)，钳到 [0,1]（判据③）。
 * @property anchorWall 是否需靠墙固定；stability < 0.45 时为 true（判据④）。
 */
data class PedestalState(
    val spec: PedestalSpec,
    val stability: Float,
    val anchorWall: Boolean,
)

/** 事件封闭集合：设基座高 / 设总重 / 复位；钳制、靠墙固定与幂等规则收口在 [ShelfpedestalHost]。 */
sealed interface ShelfpedestalEvent {

    /** 设基座高（毫米）；越界钳到 [40,300]，计 clamped（判据①）。 */
    data class SetBase(val mm: Float) : ShelfpedestalEvent

    /** 设总重（千克）；越界钳到 [0,200]，计 clamped（判据②）。 */
    data class SetWeight(val kg: Float) : ShelfpedestalEvent

    /** 复位到未设基座态；累计统计不清零。 */
    data object Reset : ShelfpedestalEvent
}

/** 本包内收口标记：常规接受 / 基座或总重钳制 / 靠墙固定触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfpedestalMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 基座高或总重越界被钳回。 */
    CLAMPED,

    /** 触发靠墙固定判定（stability < 0.45）。 */
    ANCHOR_WALL,

    /** 连续相同 (baseHeightMm, totalWeightKg)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / anchorWall）/ Empty（未设基座）/ Failed。 */
enum class ShelfpedestalStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
