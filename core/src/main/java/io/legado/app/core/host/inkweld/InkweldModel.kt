package io.legado.app.core.host.inkweld

/**
 * 木犀草墨纯数据模型（为什么这样做：把木犀草量与明矾比折算的澄黄明亮、沉淀判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 木犀草墨规格（不可变，外部只读）。
 *
 * @property weldG 木犀草量（g），钳到 [0, 70]，越界计 clamped（判据①）。
 * @property alumRatio 明矾比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class WeldSpec(
    val weldG: Float,
    val alumRatio: Float,
)

/**
 * 木犀草墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前木犀草量与明矾比；未设草量时草量取下限、明矾比取下限（判据⑥ Empty）。
 * @property clarity 澄黄明亮归一值，钳到 [0, 1]（判据③）。
 * @property settled 是否沉淀；明矾比 > 0.8 为 true（判据④）。
 */
data class WeldState(
    val spec: WeldSpec,
    val clarity: Float,
    val settled: Boolean,
)

/** 事件封闭集合：排版侧发动作，草量 / 明矾比钳制与沉淀判定收口在 [InkweldHost]。 */
sealed interface InkweldEvent {

    /** 设木犀草量（g）；钳到 [0, 70]，同草量同明矾幂等（判据①⑤）。 */
    data class SetWeld(val g: Float) : InkweldEvent

    /** 设明矾比；钳到 [0, 1]，同草量同明矾幂等（判据②⑤）。 */
    data class SetAlum(val r: Float) : InkweldEvent

    /** 复位到未设草量态；累计统计不清零。 */
    data object Reset : InkweldEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 沉淀 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class InkweldMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 木犀草量或明矾比越界被钳回。 */
    CLAMPED,

    /** 明矾比越过沉淀闸门。 */
    SETTLED,

    /** 连续同草量同明矾，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / settled）/ Empty（未设草量）/ Failed。 */
enum class InkweldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
