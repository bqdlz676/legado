package io.legado.app.core.host.inkreed

/**
 * 墨苇纯数据模型（为什么这样做：把苇秆数与墨润折算的萧疏度、是否杂乱收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 苇丛规格（不可变，外部只读）。
 *
 * @property stalkCount 苇秆数，钳到 [3, 20]，越界计 clamped（判据①）。
 * @property inkWetness 墨润度 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class ReedSpec(
    val stalkCount: Int,
    val inkWetness: Float,
)

/**
 * 苇丛状态快照（不可变，外部只读）。
 *
 * @property spec 当前苇丛规格；未设苇秆时两维取下限（判据⑥ Empty）。
 * @property sparse 萧疏度归一值，钳到 [0, 1]（判据③）。
 * @property messy 萧疏度 > 0.85 时为 true，计 messy（判据④）。
 */
data class ReedState(
    val spec: ReedSpec,
    val sparse: Float,
    val messy: Boolean,
)

/** 事件封闭集合：排版侧发动作，苇秆 / 墨润钳制与杂乱判定规则收口在 [InkreedHost]。 */
sealed interface InkreedEvent {

    /** 设苇秆数；钳到 [3, 20]，同秆同润幂等（判据①⑤）。 */
    data class SetStalks(val n: Int) : InkreedEvent

    /** 设墨润度 [0, 1]；钳到 [0, 1]，同秆同润幂等（判据②⑤）。 */
    data class SetWetness(val w: Float) : InkreedEvent

    /** 复位到未设苇秆态；累计统计不清零。 */
    data object Reset : InkreedEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 杂乱 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkreedMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 苇秆或墨润越界被钳回。 */
    CLAMPED,

    /** 萧疏度过高，画面杂乱。 */
    MESSY,

    /** 连续同秆同润，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / messy）/ Empty（未设苇秆）/ Failed。 */
enum class InkreedStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
