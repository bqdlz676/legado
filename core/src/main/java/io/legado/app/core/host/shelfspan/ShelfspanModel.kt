package io.legado.app.core.host.shelfspan

/**
 * 书架层板跨距纯数据模型（为什么这样做：把跨距与载重折算成挠度与是否需中撑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 跨距规格（不可变，外部只读）。
 *
 * @property spanMm 层板跨距（mm），钳到 [200, 1200]（判据①）。
 * @property loadKg 载重（kg），钳到 [0, 60]（判据②）。
 */
data class SpanSpec(
    val spanMm: Float,
    val loadKg: Float,
)

/**
 * 跨距状态快照（不可变，外部只读）。
 *
 * @property spec 当前跨距规格；未设跨距时跨距恒 0、载重 0（判据⑥ Empty 口径）。
 * @property deflection 挠度归一值，钳到 [0, 1]（判据③）。
 * @property needProp 挠度 > 0.6 判为需中撑（判据④）。
 */
data class SpanState(
    val spec: SpanSpec,
    val deflection: Float,
    val needProp: Boolean,
)

/** 事件封闭集合：书架层板发动作，跨距规则收口在 [ShelfspanHost]。 */
sealed interface ShelfspanEvent {

    /** 设跨距；越界钳到 [200, 1200]，连续同跨距同载重幂等（判据①⑤）。 */
    data class SetSpan(val mm: Float) : ShelfspanEvent

    /** 上报载重；越界钳到 [0, 60]，连续同载重同跨距幂等（判据②⑤）。 */
    data class SetLoad(val kg: Float) : ShelfspanEvent

    /** 复位到未设跨距态；累计统计不清零。 */
    data object Reset : ShelfspanEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需中撑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfspanMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 跨距或载重越界被钳回。 */
    CLAMPED,

    /** 挠度超限，需加中撑。 */
    NEED_PROP,

    /** 连续同跨距同载重，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needProp）/ Empty（未设跨距）/ Failed。 */
enum class ShelfspanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
