package io.legado.app.core.host.shelfphiale

/**
 * 浅盘托（phiale）纯数据模型。
 * 为什么这样做：把盘径与盘深收口成不可变快照，展卷承托稳度（grip）与易滑判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 浅盘规格（不可变，外部只读）。
 *
 * @property dishDiaMm 盘径（mm），钳到 [60, 400]，越界计 clamped（判据①）。
 * @property dishDepthMm 盘深（mm），钳到 [5, 120]，越界计 clamped（判据②）。
 */
data class PhialeSpec(
    val dishDiaMm: Int,
    val dishDepthMm: Int,
)

/**
 * 浅盘状态快照（不可变，外部只读）。
 *
 * @property spec 当前盘径与盘深；未设盘径时为 Empty（判据⑥）。
 * @property grip 承托稳度 = min(1, 盘深/盘径×3)，钳到 [0,1]（判据③）。
 * @property slipping 是否易滑；盘深/盘径 < 0.08 时为 true（判据④）。
 */
data class PhialeState(
    val spec: PhialeSpec,
    val grip: Float,
    val slipping: Boolean,
)

/** 事件封闭集合：设盘径 / 设盘深 / 复位；钳制、易滑与幂等规则收口在 [ShelfphialeHost]。 */
sealed interface ShelfphialeEvent {

    /** 设盘径（mm）；越界钳到 [60, 400]，计 clamped（判据①）。 */
    data class SetDia(val mm: Int) : ShelfphialeEvent

    /** 设盘深（mm）；越界钳到 [5, 120]，计 clamped（判据②）。 */
    data class SetDepth(val mm: Int) : ShelfphialeEvent

    /** 复位到未设盘径态；累计统计不清零。 */
    data object Reset : ShelfphialeEvent
}

/** 本包内收口标记：常规接受 / 盘径或盘深钳制 / 易滑触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfphialeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 盘径或盘深越界被钳回。 */
    CLAMPED,

    /** 触发易滑判定（盘深/盘径 < 0.08）。 */
    SLIPPING,

    /** 连续相同 (盘径, 盘深)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slipping）/ Empty（未设盘径）/ Failed。 */
enum class ShelfphialeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
