package io.legado.app.core.host.inkfold

/**
 * 墨褶纯数据模型（为什么这样做：把折痕序号、到装订口距离与积深均值收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 一道折痕（不可变，外部只读）。
 *
 * @property foldIndex 折痕序号；重复序号保留先到者（判据①）。
 * @property distanceMm 折痕到装订口距离 mm，钳到 [0, 60]（判据②）。
 */
data class Fold(
    val foldIndex: Int,
    val distanceMm: Float,
)

/**
 * 墨褶状态快照（不可变，外部只读）。
 *
 * @property folds 去重钳距之后的折痕序列。
 * @property inkDepth 积深：各折痕暗度均值，钳到 [0, 0.6]；无折痕时恒 0（判据③④）。
 */
data class InkfoldState(
    val folds: List<Fold>,
    val inkDepth: Float,
)

/** 事件封闭集合：书页侧发动作，去重与积深规则收口在 [InkfoldHost]。 */
sealed interface InkfoldEvent {

    /** 载入折痕序列；序号去重、距离钳制、重算积深（判据①②③④）。 */
    data class DataReady(val folds: List<Fold>) : InkfoldEvent

    /** 显式设定积深；越界钳到 [0, 0.6]（判据⑤）。 */
    data class SetInkDepth(val value: Float) : InkfoldEvent

    /** 复位到无折痕态；累计统计不清零。 */
    data object Reset : InkfoldEvent
}

/** 本包内收口标记：常规接受 / 序号去重 / 距离或积深越界钳制 / 无折痕 / 非有限拒入 / 空态拒入。 */
enum class InkfoldMark {
    PLAIN,

    /** 相同 foldIndex 折叠，保留先到者。 */
    DEDUPED,

    /** distanceMm 或积深越界被钳回。 */
    CLAMPED,

    /** 折痕序列为空，inkDepth 恒 0。 */
    EMPTY,

    /** 浮点值为非有限，落 Failed。 */
    INVALID,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 deduped / clamped）/ Empty（无折痕）/ Failed。 */
enum class InkfoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
