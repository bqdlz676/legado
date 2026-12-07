package io.legado.app.core.host.inkcinnabar5

/**
 * 朱砂（cinnabar）纯数据模型（为什么这样做：把研磨度、朱比与折算出的正红调 /
 * 是否晦暗收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 朱砂规格（不可变，外部只读）。
 *
 * @property grind 研磨度，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property vermilionRatio 朱比（朱红掺入比例），钳到 [0, 1]；NaN / ±Inf 落 Failed（判据②）。
 */
data class Cinnabar5Spec(
    val grind: Int,
    val vermilionRatio: Float,
)

/**
 * 朱砂状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property cinnabarRed 正红调 = 研磨/20×0.5 + 朱比×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property dull 是否晦暗；朱比严格小于 0.3 时 dull=true，计 dull（判据④）。
 */
data class Cinnabar5State(
    val spec: Cinnabar5Spec,
    val cinnabarRed: Float,
    val dull: Boolean,
)

/** 事件封闭集合：朱砂侧发动作，钳制、晦暗与幂等校验规则收口在 [Inkcinnabar5Host]。 */
sealed interface Inkcinnabar5Event {

    /** 设研磨度；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetGrind(val n: Int) : Inkcinnabar5Event

    /** 设朱比；钳到 [0, 1]，非有限浮点值落 Failed（判据②）。 */
    data class SetVermilion(val v: Float) : Inkcinnabar5Event

    /** 复位到未设研磨态；累计统计不清零。 */
    data object Reset : Inkcinnabar5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 晦暗 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkcinnabar5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 研磨度或朱比越界被钳回区间。 */
    CLAMPED,

    /** 朱比严格小于 0.3，朱砂发暗无光彩。 */
    DULL,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设研磨 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dull）/ Empty（未设研磨）/ Failed。 */
enum class Inkcinnabar5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
