package io.legado.app.core.host.inkviridian

/**
 * 铬绿墨纯数据模型（为什么这样做：把氧化铬比例与研磨时长折算成冷翠沉着度与是否发黑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有颜料 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铬绿墨规格（不可变，外部只读）。
 *
 * @property chromeOxideRatio 氧化铬比例，钳到 [0, 1]（判据①）。
 * @property grindMinutes 研磨时长（分钟），钳到 [0, 150]（判据②）。
 */
data class ViridianSpec(
    val chromeOxideRatio: Float,
    val grindMinutes: Int,
)

/**
 * 铬绿墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前铬绿墨规格；未设氧化铬时比例恒 0、时长恒下限 0（判据⑥ Empty 口径）。
 * @property depth 冷翠沉着度，按判据③折算并钳到 [0, 1]。
 * @property blackened 研磨时长 > 120 判为发黑（判据④）。
 */
data class ViridianState(
    val spec: ViridianSpec,
    val depth: Float,
    val blackened: Boolean,
)

/** 事件封闭集合：铬绿墨发动作，比例 / 时长规则收口在 [InkviridianHost]。 */
sealed interface InkviridianEvent {

    /** 设氧化铬比例；越界钳到 [0, 1]，连续同比例同时长幂等（判据①⑤）。 */
    data class SetOxide(val v: Float) : InkviridianEvent

    /** 设研磨时长（分钟）；越界钳到 [0, 150]，连续同时长同比例幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkviridianEvent

    /** 复位到未设氧化铬态；累计统计不清零。 */
    data object Reset : InkviridianEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发黑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkviridianMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 氧化铬比例或研磨时长越界被钳回区间。 */
    CLAMPED,

    /** 研磨时长 > 120，判为发黑。 */
    BLACKENED,

    /** 连续同比例同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blackened）/ Empty（未设氧化铬）/ Failed。 */
enum class InkviridianStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
