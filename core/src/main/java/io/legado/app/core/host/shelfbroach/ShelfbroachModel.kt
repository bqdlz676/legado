package io.legado.app.core.host.shelfbroach

/**
 * 书架尖锥顶饰纯数据模型（为什么这样做：把锥角与出挑长折算成锐利感与是否易折的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 尖锥顶饰规格（不可变，外部只读）。
 *
 * @property coneAngleDeg 锥角（度），钳到 [30, 120]（判据①）。
 * @property overhangMm 出挑长（mm），钳到 [0, 80]（判据②）。
 */
data class BroachSpec(
    val coneAngleDeg: Float,
    val overhangMm: Float,
)

/**
 * 尖锥顶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前尖锥规格；未设锥角时锥角恒下限 30、出挑恒 0（判据⑥ Empty 口径）。
 * @property sharpness 锐利感，按判据③折算并钳到 [0, 1]。
 * @property fragile 出挑 > 60mm 且锥角 < 45° 判为易折（判据④）。
 */
data class BroachState(
    val spec: BroachSpec,
    val sharpness: Float,
    val fragile: Boolean,
)

/** 事件封闭集合：顶饰发动作，锥角 / 出挑规则收口在 [ShelfbroachHost]。 */
sealed interface ShelfbroachEvent {

    /** 设锥角（度）；越界钳到 [30, 120]，连续同角同挑幂等（判据①⑤）。 */
    data class SetAngle(val a: Float) : ShelfbroachEvent

    /** 设出挑长（mm）；越界钳到 [0, 80]，连续同挑同角幂等（判据②⑤）。 */
    data class SetOverhang(val o: Float) : ShelfbroachEvent

    /** 复位到未设锥角态；累计统计不清零。 */
    data object Reset : ShelfbroachEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 易折 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfbroachMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锥角或出挑越界被钳回区间。 */
    CLAMPED,

    /** 出挑 > 60mm 且锥角 < 45°，判为易折。 */
    FRAGILE,

    /** 连续同角同挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / fragile）/ Empty（未设锥角）/ Failed。 */
enum class ShelfbroachStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
