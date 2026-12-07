package io.legado.app.core.host.shelfcrossette

/**
 * 卷草托（crossette）纯数据模型（为什么这样做：把卷曲圈数与出挑长度折算成卷草舒展度
 * 与是否折断的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 卷草托规格（不可变，外部只读）。
 *
 * @property curlTurns 卷曲圈数，钳到 [1, 8]（判据①）。
 * @property outriggerMm 出挑长度（毫米），钳到 [5, 180]（判据②）。
 */
data class CrossetteSpec(
    val curlTurns: Int,
    val outriggerMm: Float,
)

/**
 * 卷草托状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设卷曲时圈数恒 1、出挑恒 5（判据⑥ Empty 口径）。
 * @property spread 舒展度归一值，按判据③折算并钳到 [0, 1]。
 * @property snapped 出挑严格大于 150mm 时判为折断（判据④）。
 */
data class CrossetteState(
    val spec: CrossetteSpec,
    val spread: Float,
    val snapped: Boolean,
)

/** 事件封闭集合：卷草托发动作，圈数 / 出挑规则收口在 [ShelfcrossetteHost]。 */
sealed interface ShelfcrossetteEvent {

    /** 设卷曲圈数；越界钳到 [1, 8]，连续同圈数同出挑幂等（判据①⑤）。 */
    data class SetCurls(val n: Int) : ShelfcrossetteEvent

    /** 设出挑长度（毫米）；越界钳到 [5, 180]，连续同出挑同圈数幂等（判据②⑤）。 */
    data class SetOutrigger(val v: Float) : ShelfcrossetteEvent

    /** 复位到未设卷曲态；累计统计不清零。 */
    data object Reset : ShelfcrossetteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 折断 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcrossetteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或出挑越界被钳回区间。 */
    CLAMPED,

    /** 出挑 > 150mm，判为折断。 */
    SNAPPED,

    /** 连续同圈数同出挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / snapped）/ Empty（未设卷曲）/ Failed。 */
enum class ShelfcrossetteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
