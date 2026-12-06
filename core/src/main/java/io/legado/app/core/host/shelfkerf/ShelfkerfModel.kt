package io.legado.app.core.host.shelfkerf

/**
 * 书架锯缝纯数据模型（为什么这样做：把锯缝宽与书厚差折算的贴合度、夹书状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 锯缝规格（不可变，外部只读）。
 *
 * @property gapWidthMm 锯缝宽（mm），钳到 [0, 20]，越界计 clamped（判据①）。
 * @property bookThicknessDeltaMm 书厚差（mm），钳到 [-10, 30]，越界计 clamped（判据②）。
 */
data class KerfSpec(
    val gapWidthMm: Float,
    val bookThicknessDeltaMm: Float,
)

/**
 * 锯缝状态快照（不可变，外部只读）。
 *
 * @property spec 当前锯缝规格。
 * @property fit 贴合度 = min(1, 1 − |gapWidthMm − bookThicknessDeltaMm| / 30)，钳到 [0, 1]（判据③）。
 * @property pinching 贴合度 < 0.2 时为 true，计 pinching（判据④）。
 */
data class KerfState(
    val spec: KerfSpec,
    val fit: Float,
    val pinching: Boolean,
)

/** 事件封闭集合：书架侧发动作，锯缝宽 / 书厚差钳制与夹书判定规则收口在 [ShelfkerfHost]。 */
sealed interface ShelfkerfEvent {

    /** 设锯缝宽（mm）；钳到 [0, 20]，越界计 clamped（判据①⑤）。 */
    data class SetGap(val g: Float) : ShelfkerfEvent

    /** 设书厚差（mm）；钳到 [-10, 30]，越界计 clamped（判据②⑤）。 */
    data class SetDelta(val d: Float) : ShelfkerfEvent

    /** 复位到未设锯缝态；累计统计不清零。 */
    data object Reset : ShelfkerfEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 夹书 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ShelfkerfMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锯缝宽或书厚差越界被钳回区间。 */
    CLAMPED,

    /** 贴合度低于阈值，书被夹住。 */
    PINCHING,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinching）/ Empty（未设锯缝）/ Failed。 */
enum class ShelfkerfStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
