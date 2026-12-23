package io.legado.app.core.host.inkcinnabar4

/**
 * 朱砂（cinnabar）纯数据模型（为什么这样做：把品级、火候与折算出的朱红调 / 是否焦暗收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 朱砂规格（不可变，外部只读）。
 *
 * @property grade 品级，钳到 [0, 12]，越界计 clamped（判据①）。
 * @property temper 火候，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Cinnabar4Spec(
    val grade: Int,
    val temper: Float,
)

/**
 * 朱砂状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property vermilion 朱红调 = 品级/12×0.7 + 火候×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property burnt 是否焦暗；火候 > 0.9 时 burnt=true，计 burnt（判据④）。
 */
data class Cinnabar4State(
    val spec: Cinnabar4Spec,
    val vermilion: Float,
    val burnt: Boolean,
)

/** 事件封闭集合：朱砂侧发动作，钳制、焦暗与幂等校验规则收口在 [Inkcinnabar4Host]。 */
sealed interface Inkcinnabar4Event {

    /** 设品级；钳到 [0, 12]，越界计 clamped（判据①）。 */
    data class SetGrade(val n: Int) : Inkcinnabar4Event

    /** 设火候；钳到 [0, 1]，非有限浮点值落 Failed 计 invalid（判据②）。 */
    data class SetTemper(val v: Float) : Inkcinnabar4Event

    /** 复位到未设品级态；累计统计不清零。 */
    data object Reset : Inkcinnabar4Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 焦暗 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkcinnabar4Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 品级或火候越界被钳回区间。 */
    CLAMPED,

    /** 火候 > 0.9，朱砂焦暗。 */
    BURNT,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设品级 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / burnt）/ Empty（未设品级）/ Failed。 */
enum class Inkcinnabar4Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
