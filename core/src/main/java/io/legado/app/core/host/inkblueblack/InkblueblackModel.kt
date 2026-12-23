package io.legado.app.core.host.inkblueblack

/**
 * 蓝黑（blue black）纯数据模型（为什么这样做：把五倍子铁盐与蓝靛配比折算成墨色冷调
 * 与是否锈蚀的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 蓝黑规格（不可变，外部只读）。
 *
 * @property gallRatio 五倍子铁盐占比，钳到 [0, 1]（判据①）。
 * @property indigoMix 蓝靛配比，钳到 [0, 1]（判据②）。
 */
data class BlueblackSpec(
    val gallRatio: Float,
    val indigoMix: Float,
)

/**
 * 蓝黑状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设五倍子时占比恒 0、蓝靛恒 0（判据⑥ Empty 口径）。
 * @property coolness 冷调归一值，按判据③折算并钳到 [0, 1]。
 * @property rusty 五倍子占比严格大于 0.8 时判为锈蚀（判据④）。
 */
data class BlueblackState(
    val spec: BlueblackSpec,
    val coolness: Float,
    val rusty: Boolean,
)

/** 事件封闭集合：蓝黑发动作，五倍子 / 蓝靛配比规则收口在 [InkblueblackHost]。 */
sealed interface InkblueblackEvent {

    /** 设五倍子占比；越界钳到 [0, 1]，连续同五倍子同蓝靛幂等（判据①⑤）。 */
    data class SetGall(val v: Float) : InkblueblackEvent

    /** 设蓝靛配比；越界钳到 [0, 1]，连续同蓝靛同五倍子幂等（判据②⑤）。 */
    data class SetIndigo(val v: Float) : InkblueblackEvent

    /** 复位到未设五倍子态；累计统计不清零。 */
    data object Reset : InkblueblackEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 锈蚀 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkblueblackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 五倍子或蓝靛越界被钳回区间。 */
    CLAMPED,

    /** 五倍子 > 0.8，判为锈蚀。 */
    RUSTY,

    /** 连续同五倍子同蓝靛，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / rusty）/ Empty（未设五倍子）/ Failed。 */
enum class InkblueblackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
