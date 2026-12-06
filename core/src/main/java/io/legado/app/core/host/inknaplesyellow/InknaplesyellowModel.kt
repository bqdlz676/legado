package io.legado.app.core.host.inknaplesyellow

/**
 * 拿浦黄墨纯数据模型（为什么这样做：把铅黄纯度与含锡量折算成暖黄明度与是否发黑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 拿浦黄墨规格（不可变，外部只读）。
 *
 * @property purity 铅黄纯度，钳到 [0, 1]（判据①）。
 * @property tinRatio 含锡比，钳到 [0, 0.4]（判据②）。
 */
data class NaplesyellowSpec(
    val purity: Float,
    val tinRatio: Float,
)

/**
 * 拿浦黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设纯度时纯度恒下限 0、含锡比恒下限 0（判据⑥ Empty 口径）。
 * @property brightness 暖黄明度归一值，按判据③折算并钳到 [0, 1]。
 * @property blackened 含锡比 > 0.25 时判为发黑（判据④）。
 */
data class NaplesyellowState(
    val spec: NaplesyellowSpec,
    val brightness: Float,
    val blackened: Boolean,
)

/** 事件封闭集合：拿浦黄墨发动作，纯度 / 含锡规则收口在 [InknaplesyellowHost]。 */
sealed interface InknaplesyellowEvent {

    /** 设铅黄纯度；越界钳到 [0, 1]，连续同纯同锡幂等（判据①⑤）。 */
    data class SetPurity(val v: Float) : InknaplesyellowEvent

    /** 设含锡比；越界钳到 [0, 0.4]，连续同锡同纯幂等（判据②⑤）。 */
    data class SetTin(val v: Float) : InknaplesyellowEvent

    /** 复位到未设纯度态；累计统计不清零。 */
    data object Reset : InknaplesyellowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发黑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InknaplesyellowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或含锡比越界被钳回区间。 */
    CLAMPED,

    /** 含锡比 > 0.25，判为发黑。 */
    BLACKENED,

    /** 连续同纯同锡，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blackened）/ Empty（未设纯度）/ Failed。 */
enum class InknaplesyellowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
