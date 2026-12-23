package io.legado.app.core.host.readingcubicularium

/**
 * 居室读格纯数据模型（为什么这样做：把格数、案宽与折算出的幽静度 / 是否闷塞收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 居室读格规格（不可变，外部只读）。
 *
 * @property cells 格数，钳到 [1, 12]，越界计 clamped（判据①）。
 * @property deskMm 案宽毫米，钳到 [500, 1800]，越界计 clamped（判据②）。
 */
data class CubiculariumSpec(
    val cells: Int,
    val deskMm: Int,
)

/**
 * 居室读格状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property seclusion 幽静度 = (12−格数)/11×0.55 + 案宽/1800×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property stifling 是否闷塞；案宽 > 1500 时 stifling=true，计 stifling（判据④）。
 */
data class CubiculariumState(
    val spec: CubiculariumSpec,
    val seclusion: Float,
    val stifling: Boolean,
)

/** 事件封闭集合：居室侧发动作，钳制、闷塞与幂等校验规则收口在 [ReadingcubiculariumHost]。 */
sealed interface ReadingcubiculariumEvent {

    /** 设格数；钳到 [1, 12]，越界计 clamped（判据①）。 */
    data class SetCells(val n: Int) : ReadingcubiculariumEvent

    /** 设案宽毫米；钳到 [500, 1800]，越界计 clamped（判据②）。 */
    data class SetDesk(val mm: Int) : ReadingcubiculariumEvent

    /** 复位到未设格数态；累计统计不清零。 */
    data object Reset : ReadingcubiculariumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 闷塞 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingcubiculariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格数或案宽越界被钳回区间。 */
    CLAMPED,

    /** 案宽 > 1500，空间逼仄闷塞。 */
    STIFLING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设格数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，该分支不可达，枚举保留对齐契约）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stifling）/ Empty（未设格数）/ Failed。 */
enum class ReadingcubiculariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
