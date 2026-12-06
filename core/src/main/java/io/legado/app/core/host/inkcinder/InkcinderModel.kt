package io.legado.app.core.host.inkcinder

/**
 * 墨烬纯数据模型（为什么这样做：把烬粒数与墨灰比折算成余温与是否散尽的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨烬规格（不可变，外部只读）。
 *
 * @property emberCount 烬粒数，钳到 [0, 40]（判据①）。
 * @property inkAshRatio 墨灰比，钳到 [0, 1]（判据②）。
 */
data class CinderSpec(
    val emberCount: Int,
    val inkAshRatio: Float,
)

/**
 * 墨烬状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨烬规格；未设烬粒时烬粒数恒 0、墨灰比恒 0（判据⑥ Empty 口径）。
 * @property warmth 余温，按判据③折算并钳到 [0, 1]。
 * @property exhausted 余温 < 0.15 判为散尽（判据④）。
 */
data class CinderState(
    val spec: CinderSpec,
    val warmth: Float,
    val exhausted: Boolean,
)

/** 事件封闭集合：墨烬发动作，烬粒数 / 墨灰比规则收口在 [InkcinderHost]。 */
sealed interface InkcinderEvent {

    /** 设烬粒数；越界钳到 [0, 40]，连续同粒数同灰比幂等（判据①⑤）。 */
    data class SetEmbers(val n: Int) : InkcinderEvent

    /** 设墨灰比；越界钳到 [0, 1]，连续同灰比同粒数幂等（判据②⑤）。 */
    data class SetAshRatio(val a: Float) : InkcinderEvent

    /** 复位到未设烬粒态；累计统计不清零。 */
    data object Reset : InkcinderEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 散尽 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcinderMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 烬粒数或墨灰比越界被钳回区间。 */
    CLAMPED,

    /** 余温 < 0.15，判为散尽。 */
    EXHAUSTED,

    /** 连续同粒数同灰比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / exhausted）/ Empty（未设烬粒）/ Failed。 */
enum class InkcinderStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
