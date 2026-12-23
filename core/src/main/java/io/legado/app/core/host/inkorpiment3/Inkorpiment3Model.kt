package io.legado.app.core.host.inkorpiment3

/**
 * 雌黄（orpiment）纯数据模型。
 * 为什么这样做：把粒份与硫比收口成不可变快照，金黄调与发秽判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 雌黄规格（不可变，外部只读）。
 *
 * @property grain 粒份，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property sulfurRatio 硫比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Orpiment3Spec(
    val grain: Int,
    val sulfurRatio: Float,
)

/**
 * 雌黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前粒份与硫比；未设粒份时为 Empty（判据⑥）。
 * @property gold 金黄调 = min(1, 粒份/20×0.6 + 硫比×0.4)，钳到 [0,1]（判据③）。
 * @property grimy 是否发秽；硫比严格大于 0.75 时为 true（判据④）。
 */
data class Orpiment3State(
    val spec: Orpiment3Spec,
    val gold: Float,
    val grimy: Boolean,
)

/** 事件封闭集合：设粒份 / 设硫比 / 复位；钳制、发秽与幂等规则收口在 [Inkorpiment3Host]。 */
sealed interface Inkorpiment3Event {

    /** 设粒份；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetGrain(val n: Int) : Inkorpiment3Event

    /** 设硫比；钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetSulfur(val v: Float) : Inkorpiment3Event

    /** 复位到未设粒份态；累计统计不清零。 */
    data object Reset : Inkorpiment3Event
}

/** 本包内收口标记：常规接受 / 粒份或硫比钳制 / 发秽触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkorpiment3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粒份或硫比越界被钳回区间。 */
    CLAMPED,

    /** 硫比严格大于 0.75，雌黄发秽。 */
    GRIMY,

    /** 连续相同 (grain, sulfurRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / grimy）/ Empty（未设粒份）/ Failed。 */
enum class Inkorpiment3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
