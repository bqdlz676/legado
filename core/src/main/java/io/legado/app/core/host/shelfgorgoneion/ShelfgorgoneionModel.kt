package io.legado.app.core.host.shelfgorgoneion

/**
 * 兽面饰（gorgoneion）纯数据模型（为什么这样做：把目距与獠牙长度折算成威吓张力度与是否失序的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 兽面饰规格（不可变，外部只读）。
 *
 * @property eyeSpanMm 目距（mm），钳到 [10, 200]（判据①）。
 * @property fangLengthMm 獠牙长度（mm），钳到 [0, 120]（判据②）。
 */
data class GorgoneionSpec(
    val eyeSpanMm: Float,
    val fangLengthMm: Float,
)

/**
 * 兽面饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前兽面饰规格；未设目距时目距恒 0、獠牙 0（判据⑥ Empty 口径）。
 * @property ferocity 威吓张力度归一值，钳到 [0, 1]（判据③）。
 * @property disordered 獠牙严格小于 12mm 时失序（判据④）。
 */
data class GorgoneionState(
    val spec: GorgoneionSpec,
    val ferocity: Float,
    val disordered: Boolean,
)

/** 事件封闭集合：兽面饰发动作，威吓规则收口在 [ShelfgorgoneionHost]。 */
sealed interface ShelfgorgoneionEvent {

    /** 设目距；越界钳到 [10, 200]，连续同目距同獠牙幂等（判据①⑤）。 */
    data class SetEyeSpan(val v: Float) : ShelfgorgoneionEvent

    /** 设獠牙长度；越界钳到 [0, 120]，连续同獠牙同目距幂等（判据②⑤）。 */
    data class SetFang(val v: Float) : ShelfgorgoneionEvent

    /** 复位到未设目距态；累计统计不清零。 */
    data object Reset : ShelfgorgoneionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失序 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfgorgoneionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 目距或獠牙长度越界被钳回。 */
    CLAMPED,

    /** 獠牙落失序闸门以内，兽面饰判失序。 */
    DISORDERED,

    /** 连续同目距同獠牙，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / disordered）/ Empty（未设目距）/ Failed。 */
enum class ShelfgorgoneionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
