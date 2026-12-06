package io.legado.app.core.host.booktassel

/**
 * 书签穗丝穗纯数据模型（为什么这样做：把穗长钳制、穗股派生与摆动相位收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书签穗规格（不可变，外部只读）。
 *
 * @property strandCount 穗股数，由 ceil(lengthCm) 派生并钳到 [2, 12]（判据②）。
 * @property lengthCm 穗长厘米，钳到 [2, 12]（判据①）；未设穗长时为 0。
 */
data class TasselSpec(
    val strandCount: Int,
    val lengthCm: Float,
)

/**
 * 书签穗状态快照（不可变，外部只读）。
 *
 * @property spec 当前钳制与派生之后的规格。
 * @property phase 摆动相位，回绕到 [0, 1)（判据③）。
 * @property tangled 丝股 > 8 且穗长 > 10 时纠缠为 true（判据④）。
 */
data class TasselState(
    val spec: TasselSpec,
    val phase: Float,
    val tangled: Boolean,
)

/** 事件封闭集合：书签侧发动作，钳制 / 派生 / 相位规则收口在 [BooktasselHost]。 */
sealed interface BooktasselEvent {

    /** 设穗长 cm；钳到 [2, 12]，股数随长派生（判据①②⑤）。 */
    data class SetLength(val v: Float) : BooktasselEvent

    /** 摆动相位增量；累加后回绕 [0, 1)，delta ≤ 0 被拒（判据③）。 */
    data class Swing(val delta: Float) : BooktasselEvent

    /** 复位到未设穗长态；累计统计不清零。 */
    data object Reset : BooktasselEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 纠缠 / 幂等重复 / 空态拒入 / 非有限输入进 Failed。 */
enum class BooktasselMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 穗长越界被钳回。 */
    CLAMPED,

    /** 丝股与穗长同时超阈，穗纠缠。 */
    TANGLED,

    /** 与上一次完全相同的穗长，幂等未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tangled）/ Empty（未设穗长）/ Failed。 */
enum class BooktasselStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
