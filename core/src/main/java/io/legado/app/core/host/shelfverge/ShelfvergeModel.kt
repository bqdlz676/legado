package io.legado.app.core.host.shelfverge

/**
 * 檐口滴水线（verge）纯数据模型。
 * 为什么这样做：把出檐量与转角数收口成不可变快照，雨幕分离度与倒流判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 檐口规格（不可变，外部只读）。
 *
 * @property overhangMm 出檐量（毫米），钳到 [10, 300]，越界计 clamped（判据①）。
 * @property cornerCount 转角数，钳到 [0, 8]，越界计 clamped（判据②）。
 */
data class VergeSpec(
    val overhangMm: Float,
    val cornerCount: Int,
)

/**
 * 檐口状态快照（不可变，外部只读）。
 *
 * @property spec 当前出檐量与转角数；未设出檐时为 Empty（判据⑥）。
 * @property shedding 雨幕分离度 = min(1, 出檐/300×0.7 + 转角/8×0.3)，钳到 [0,1]（判据③）。
 * @property backflow 是否倒流；出檐量 < 40mm 时为 true（判据④）。
 */
data class VergeState(
    val spec: VergeSpec,
    val shedding: Float,
    val backflow: Boolean,
)

/** 事件封闭集合：设出檐量 / 设转角数 / 复位；钳制、倒流与幂等规则收口在 [ShelfvergeHost]。 */
sealed interface ShelfvergeEvent {

    /** 设出檐量（毫米）；越界钳到 [10, 300]，计 clamped（判据①）。 */
    data class SetOverhang(val v: Float) : ShelfvergeEvent

    /** 设转角数；越界钳到 [0, 8]，计 clamped（判据②）。 */
    data class SetCorners(val n: Int) : ShelfvergeEvent

    /** 复位到未设出檐态；累计统计不清零。 */
    data object Reset : ShelfvergeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 倒流触发 / 同参幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class ShelfvergeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 出檐量或转角数越界被钳回区间。 */
    CLAMPED,

    /** 出檐量 < 40mm，判为倒流。 */
    BACKFLOW,

    /** 连续相同 (出檐量, 转角数)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / backflow）/ Empty（未设出檐）/ Failed。 */
enum class ShelfvergeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
