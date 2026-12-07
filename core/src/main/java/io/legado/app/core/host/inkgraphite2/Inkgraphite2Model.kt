package io.legado.app.core.host.inkgraphite2

/**
 * 石墨灰墨纯数据模型。
 * 为什么这样做：把粉份份数与黏土比例收口成不可变快照，墨面光泽与粗糙判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 2 以避让已占用的 inkgraphite。
 */

/**
 * 石墨灰规格（不可变，外部只读）。
 *
 * @property powderParts 粉份份数，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property clayRatio 黏土比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Graphite2Spec(
    val powderParts: Int,
    val clayRatio: Float,
)

/**
 * 石墨灰状态快照（不可变，外部只读）。
 *
 * @property spec 当前粉份与黏土；未设粉份时为 Empty（判据⑥）。
 * @property sheen 墨面光泽 = min(1, 粉份/18×0.7 + (1−黏土)×0.3)，钳到 [0,1]（判据③）。
 * @property gritty 是否粗糙；粉份严格小于 2 份时为 true（判据④）。
 */
data class Graphite2State(
    val spec: Graphite2Spec,
    val sheen: Float,
    val gritty: Boolean,
)

/** 事件封闭集合：设粉份 / 设黏土比例 / 复位；钳制、粗糙与幂等规则收口在 [Inkgraphite2Host]。 */
sealed interface Inkgraphite2Event {

    /** 设粉份份数；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetPowder(val n: Int) : Inkgraphite2Event

    /** 设黏土比例；钳到 [0, 1]，非有限浮点进 Failed（判据②）。 */
    data class SetClay(val v: Float) : Inkgraphite2Event

    /** 复位到未设粉份态；累计统计不清零。 */
    data object Reset : Inkgraphite2Event
}

/** 本包内收口标记：常规接受 / 粉份或黏土钳制 / 粗糙触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkgraphite2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粉份或黏土比例越界被钳回区间。 */
    CLAMPED,

    /** 粉份严格小于 2 份，墨面粗糙。 */
    GRITTY,

    /** 连续相同 (powderParts, clayRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 黏土比例含非有限浮点，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gritty）/ Empty（未设粉份）/ Failed。 */
enum class Inkgraphite2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
