package io.legado.app.core.host.inknutgall

/**
 * 五倍子墨纯数据模型（为什么这样做：把单宁比例与铁盐比例折算成墨黑坚度与是否沉淀的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 *
 * 命名说明：本包为 W549 新写，与 W488 遗留的 `inkgallnut` 旧契约不兼容、互不 import；
 * 旧包字段为 gallNutG/blackness/reddish，本包字段为 tanninRatio/inkBlack/sediment，
 * 同名冲突以本包独立命名 `inknutgall` 规避，接线时不得两包类型混用。
 */

/**
 * 五倍子墨规格（不可变，外部只读）。
 *
 * @property tanninRatio 单宁比例，钳到 [0, 1]（判据①）。
 * @property ironSaltRatio 铁盐比例，钳到 [0, 1]（判据②）。
 */
data class GallnutSpec(
    val tanninRatio: Float,
    val ironSaltRatio: Float,
)

/**
 * 五倍子墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前五倍子墨规格；未设单宁时单宁比例恒 0、铁盐比例恒 0（判据⑥ Empty 口径）。
 * @property inkBlack 墨黑坚度，按判据③折算并钳到 [0, 1]。
 * @property sediment 铁盐比 > 0.75 判为沉淀（判据④）。
 */
data class GallnutState(
    val spec: GallnutSpec,
    val inkBlack: Float,
    val sediment: Boolean,
)

/** 事件封闭集合：五倍子墨发动作，单宁 / 铁盐规则收口在 [InknutgallHost]。 */
sealed interface InknutgallEvent {

    /** 设单宁比例；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetTannin(val v: Float) : InknutgallEvent

    /** 设铁盐比例；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetIron(val v: Float) : InknutgallEvent

    /** 复位到未设单宁态；累计统计不清零。 */
    data object Reset : InknutgallEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 沉淀 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InknutgallMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 单宁比例或铁盐比例越界被钳回区间。 */
    CLAMPED,

    /** 铁盐比 > 0.75，判为沉淀。 */
    SEDIMENT,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sediment）/ Empty（未设单宁）/ Failed。 */
enum class InknutgallStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
