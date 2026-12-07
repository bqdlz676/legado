package io.legado.app.core.host.inkvandyke2

/**
 * 凡戴克褐（vandyke brown）纯数据模型（为什么这样做：把土份与油量折算成暖褐透明感与是否发浊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有颜料 / 平台类型，本包与其他 host 子包互不 import）。
 *
 * 备注：旧 W522 契约占用同名目录 `inkvandyke/`，本包为避让同包符号重名，目录落 `inkvandyke2/`、
 * 类型名统一加 2 后缀；旧件未改未删，两包参数语义不同，不可盲目合并。
 */

/**
 * 褐墨规格（不可变，外部只读）。
 *
 * @property earthParts 土份，钳到 [0, 16]（判据①）。
 * @property oilRatio 油量比，钳到 [0, 1]（判据②）。
 */
data class Inkvandyke2Spec(
    val earthParts: Int,
    val oilRatio: Float,
)

/**
 * 褐墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前褐墨规格；未设土份时两分量取区间下限哨兵，不做 null 兜底。
 * @property translucency 暖褐透明感归一值，按判据③折算并钳到 [0, 1]。
 * @property muddy 油量比严格大于 0.8 时判为发浊（判据④）。
 */
data class Inkvandyke2State(
    val spec: Inkvandyke2Spec,
    val translucency: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：调色侧发动作，土份 / 油量规则收口在 [Inkvandyke2Host]。 */
sealed interface Inkvandyke2Event {

    /** 设土份；越界钳到 [0, 16]，连续同土份同油量幂等（判据①⑤）。 */
    data class SetEarth(val n: Int) : Inkvandyke2Event

    /** 设油量比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetOil(val v: Float) : Inkvandyke2Event

    /** 复位到未设土份态；累计统计不清零。 */
    data object Reset : Inkvandyke2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发浊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Inkvandyke2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 土份 / 油量比越界被钳回区间。 */
    CLAMPED,

    /** 油量比 > 0.8，判为发浊。 */
    MUDDY,

    /** 连续同土份同油量，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或发浊；
 * [Empty] 未设土份；[Failed] 输入非法。
 */
enum class Inkvandyke2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
