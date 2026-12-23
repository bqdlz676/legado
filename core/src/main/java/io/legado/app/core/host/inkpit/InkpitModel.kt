package io.legado.app.core.host.inkpit

/**
 * 墨池坑纯数据模型（为什么这样做：把砚池凹坑的坑深与水量折算的储墨余量、溢出状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 砚池规格（不可变，外部只读）。
 *
 * @property depthMm 坑深（mm），钳到 [1, 12]，越界计 clamped（判据①）。
 * @property waterMl 水量（ml），钳到 [0, 40]，越界计 clamped（判据②）。
 */
data class PitSpec(
    val depthMm: Float,
    val waterMl: Float,
)

/**
 * 砚池状态快照（不可变，外部只读）。
 *
 * @property spec 当前砚池规格。
 * @property reserve 储墨余量 = min(1, waterMl / (depthMm × 3))，钳到 [0, 1]（判据③）。
 * @property overflow 水量 > 坑深 × 3 时为 true，计 overflow（判据④）。
 */
data class PitState(
    val spec: PitSpec,
    val reserve: Float,
    val overflow: Boolean,
)

/** 事件封闭集合：书案侧发动作，坑深 / 水量钳制与溢出判定规则收口在 [InkpitHost]。 */
sealed interface InkpitEvent {

    /** 设坑深（mm）；钳到 [1, 12]，越界计 clamped（判据①⑤）。 */
    data class SetDepth(val mm: Float) : InkpitEvent

    /** 设水量（ml）；钳到 [0, 40]，越界计 clamped（判据②⑤）。 */
    data class SetWater(val ml: Float) : InkpitEvent

    /** 复位到未设坑深态；累计统计不清零。 */
    data object Reset : InkpitEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 墨池溢出 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkpitMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 坑深或水量越界被钳回区间。 */
    CLAMPED,

    /** 水量超过坑深容量，墨池溢出。 */
    OVERFLOW,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / overflow）/ Empty（未设坑深）/ Failed。 */
enum class InkpitStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
