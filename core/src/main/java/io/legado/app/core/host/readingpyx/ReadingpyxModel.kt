package io.legado.app.core.host.readingpyx

/**
 * 阅读圣饼匣柜纯数据模型（为什么这样做：把匣格数与锁舌数归一后的启闭庄重、卡涩判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圣饼匣柜规格（不可变，外部只读）。
 *
 * @property compartmentCount 匣格数，钳到 [1, 12]（判据①）。
 * @property latchCount 锁舌数，钳到 [1, 6]（判据②）。
 */
data class PyxSpec(
    val compartmentCount: Int,
    val latchCount: Int,
)

/**
 * 圣饼匣柜状态快照（不可变，外部只读）。
 *
 * @property spec 当前匣柜规格；未设匣格时格数取下限、锁舌取下限（判据⑥ Empty）。
 * @property solemnity 启闭庄重归一值，钳到 [0, 1]（判据③）。
 * @property sticking 是否卡涩；锁舌 ≥5 且匣格 > 8 为 true（判据④）。
 */
data class PyxState(
    val spec: PyxSpec,
    val solemnity: Float,
    val sticking: Boolean,
)

/** 事件封闭集合：排版侧发动作，匣柜规则收口在 [ReadingpyxHost]。 */
sealed interface ReadingpyxEvent {

    /** 设匣格数；越界钳到 [1, 12]，同格同舌幂等（判据①⑤）。 */
    data class SetCompartments(val n: Int) : ReadingpyxEvent

    /** 设锁舌数；越界钳到 [1, 6]，同格同舌幂等（判据②⑤）。 */
    data class SetLatches(val l: Int) : ReadingpyxEvent

    /** 复位到无匣格态；累计统计不清零。 */
    data object Reset : ReadingpyxEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 卡涩 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ReadingpyxMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 匣格数或锁舌数越界被钳回。 */
    CLAMPED,

    /** 锁舌与匣格组合触发卡涩。 */
    STICKING,

    /** 连续同格同舌，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sticking）/ Empty（未设匣格）/ Failed。 */
enum class ReadingpyxStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
