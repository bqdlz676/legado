package io.legado.app.core.host.inkcochineal2

/**
 * 胭脂虫红（cochineal）纯数据模型（为什么这样做：把虫红份与锡媒量折算成洋红鲜度与是否偏橙的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 *
 * 命名备注：同族旧包 inkcochineal 为 W519 旧契约（虫胶 / 明矾），同包符号不可重名，
 * 本包退到 inkcochineal2 目录并加 2 后缀以示区分；旧件未改未删。
 */

/**
 * 虫红规格（不可变，外部只读）。
 *
 * @property scaleParts 虫红份（整数份），钳到 [0, 20]（判据①）。
 * @property tinMordant 锡媒量（比值），钳到 [0, 1]（判据②）。
 */
data class Cochineal2Spec(
    val scaleParts: Int,
    val tinMordant: Float,
)

/**
 * 虫红状态快照（不可变，外部只读）。
 *
 * @property spec 当前虫红规格；未设虫红份时份数 / 锡媒均取区间下限哨兵，不做 null 兜底。
 * @property brilliance 洋红鲜度归一值，按判据③折算并钳到 [0, 1]。
 * @property orangey 锡媒量严格大于 0.65 时判为偏橙（判据④）。
 */
data class Cochineal2State(
    val spec: Cochineal2Spec,
    val brilliance: Float,
    val orangey: Boolean,
)

/** 事件封闭集合：虫红侧发动作，虫红份 / 锡媒规则收口在 [Inkcochineal2Host]。 */
sealed interface Inkcochineal2Event {

    /** 设虫红份（整数份）；越界钳到 [0, 20]，连续同份同锡媒幂等（判据①⑤）。 */
    data class SetScales(val n: Int) : Inkcochineal2Event

    /** 设锡媒量（比值）；越界钳到 [0, 1]，连续同锡媒同份幂等（判据②⑤）。 */
    data class SetTin(val v: Float) : Inkcochineal2Event

    /** 复位到未设虫红态；累计统计不清零。 */
    data object Reset : Inkcochineal2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 偏橙 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Inkcochineal2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 虫红份或锡媒量越界被钳回区间。 */
    CLAMPED,

    /** 锡媒量 > 0.65，判为偏橙。 */
    ORANGEY,

    /** 连续同份同锡媒，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或偏橙；
 * [Empty] 未设虫红；[Failed] 输入非法。
 */
enum class Inkcochineal2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
